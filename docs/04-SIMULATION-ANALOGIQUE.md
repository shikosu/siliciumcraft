# 04 — Éditeur électronique et solveur MNA

L'éditeur électronique est un mini-LTspice en jeu : on place des composants sur une grille de schéma, on câble, et le solveur calcule toutes les tensions et tous les courants. La méthode est l'**analyse nodale modifiée (MNA)**, celle de SPICE.

## 1. Principe

On numérote les nœuds (la masse est le nœud 0, exclu des inconnues). Le circuit devient un système linéaire :

```
G · x = b
```

- `x` = [tensions des n nœuds | courants des m sources de tension]
- `G` = matrice (n+m)×(n+m)
- `b` = sources de courant connues et tensions des sources

Chaque composant ajoute son **tampon** (*stamp*) dans G et b, sans se soucier du reste du circuit. C'est ce qui rend la méthode modulaire.

## 2. Les tampons de base

### Résistance R entre les nœuds i et j (g = 1/R)

```
        i      j
  i  [ +g     -g ]
  j  [ -g     +g ]
```

Si un des nœuds est la masse, on n'écrit que la ligne et la colonne de l'autre.

### Source de courant I de i vers j

```
b[i] -= I ;  b[j] += I
```

### Source de tension V entre + (i) et − (j), courant inconnu k

On ajoute une ligne et une colonne k :

```
        i    j    k
  i  [            +1 ]
  j  [            -1 ]
  k  [ +1   -1     0 ]      b[k] = V
```

## 3. Exemple chiffré : diviseur de tension

```
   (1)───/\/\/\───(2)
    │    R1=1kΩ    │
   (+)            /\/\  R2 = 2 kΩ
  V=5V            │
   (−)             │
    └──────(0)─────┘
```

Inconnues : x = [V1, V2, i_V].

```
 [  1/R1    -1/R1         1 ] [ V1  ]   [ 0 ]
 [ -1/R1   1/R1+1/R2      0 ] [ V2  ] = [ 0 ]
 [   1        0           0 ] [ i_V ]   [ 5 ]
```

Solution : V1 = 5 V, **V2 = 5 × 2k / 3k ≈ 3,333 V**, i_V = −1,667 mA. Le signe négatif vient de la convention : i_V est compté comme entrant par la borne + de la source. C'est le **premier test JUnit** de la phase 0.

## 4. Régime transitoire : modèles compagnons

En **Euler implicite** (stable, simple) de pas Δt :

### Condensateur C

```
i_C = C·dv/dt  ≈  C·(v(t) − v(t−Δt)) / Δt

⇒  G_eq = C / Δt   en parallèle avec   I_eq = (C / Δt) · v(t−Δt)
```

### Bobine L

```
v_L = L·di/dt  ⇒  G_eq = Δt / L   en parallèle avec   I_eq = i_L(t−Δt)
```

À chaque pas, on met à jour I_eq avec la solution précédente, puis on résout à nouveau. Le banc d'invention utilise cette méthode, à pas fixe (`TransientSolver`).

### Cartes dans le monde et aperçu : SDIRK2 à pas adaptatif

Euler implicite est du premier ordre : il amortit tout ce qui oscille. Les cartes posées et l'aperçu de l'éditeur utilisent donc une méthode de Runge-Kutta implicite en deux étapes (`AdaptiveSolver`, décision D41). Avec x l'état (v_C ou i_L), k sa dérivée, h le pas et d = 1 − 1/√2 ≈ 0,293 :

```
étape 1 :  x₁    = x_n + d·h·k₁                       à t + d·h
étape 2 :  x_n+1 = x_n + (1 − d)·h·k₁ + d·h·k₂        à t + h
```

Chaque étape est un pas d'Euler implicite de durée d·h, qui part d'un état connu : **les modèles compagnons ci-dessus servent tels quels**. Comparaison des trois méthodes sur un circuit LC de pulsation ω :

| Méthode | Ordre | Amplitude perdue par pas | Après un front |
| --- | --- | --- | --- |
| Euler implicite | 1 | (ω·h)² / 2 | s'éteint |
| Trapèzes (LTspice, par défaut) | 2 | 0 | peut osciller sans fin |
| SDIRK2 | 2 | (d·ω·h)⁴ / 2 | s'éteint |

**Choix du pas.** d·h·|k₂ − k₁| est l'écart avec une méthode du premier ordre. S'il dépasse 0,2 % de l'état (plus 50 µV ou 1 µA), le pas est refait plus court ; sinon le suivant s'allonge, au plus 4 fois. L'écart varie comme h², d'où h_idéal = h / √(écart / tolérance).

**Résistance série r** (ESR du condensateur, fil de la bobine, 10 mΩ). Quand h tend vers 0, C/h explose et la matrice perd toute précision ; avec r, la conductance reste bornée :

```
G_eq = 1 / (Δt/C + r)   ≤ 1/r
```

**Fronts des sources.** L'erreur estimée ne connaît que les instants calculés : au repos, le pas s'allonge, et il enjambait une impulsion courte sans la voir. Chaque forme d'onde annonce donc son prochain changement de pente (`Waveform.nextCornerS`), et un pas ne le dépasse jamais : quatre arrêts par période d'une source à impulsions, aucun pour une source continue ou sinusoïdale (D160).

## 5. Composants non linéaires : Newton-Raphson

### Diode (Shockley)

```
I_D = I_S · (exp(V_D / (n·V_T)) − 1)          V_T ≈ 25,85 mV à 300 K
```

Linéarisation autour du point courant V_k :

```
G_d  = (I_S / (n·V_T)) · exp(V_k / (n·V_T))
I_eq = I_D(V_k) − G_d · V_k
```

La diode devient une conductance G_d en parallèle avec une source I_eq. On résout, on obtient un nouveau V_k, et on recommence.

### Algorithme

```
pour chaque pas de temps :
    x ← solution du pas précédent (point de départ)
    répéter (max 50 fois) :
        construire G, b (linéaires + compagnons + non linéaires linéarisés en x)
        x_new ← résoudre G · x_new = b
        limiter la variation des tensions de jonction (évite exp() → ∞)
        si max |écart des tensions de jonction| < 1 µV : convergé, sortir   (D17)
        x ← x_new
    si non convergé : réduire Δt et réessayer, ou signaler « non convergé »
```

### MOSFET niveau 1 (Shichman-Hodges)

| Régime | Condition | I_D |
| --- | --- | --- |
| Bloqué | V_GS < V_th | 0 |
| Linéaire | V_DS < V_GS − V_th | K·[(V_GS − V_th)·V_DS − V_DS²/2]·(1 + λ·V_DS) |
| Saturé | V_DS ≥ V_GS − V_th | (K/2)·(V_GS − V_th)²·(1 + λ·V_DS) |

On le linéarise avec g_m = ∂I_D/∂V_GS et g_ds = ∂I_D/∂V_DS, ce qui donne une source de courant commandée et une conductance.

### JFET : la même loi, seuil négatif

`Jfet` et `JfetModel` reprennent la loi ci-dessus avec V_th = −V_P et K = 2·β, la notation de SPICE :

```
saturé   I_D = β · (V_GS + V_P)² · (1 + λ·V_DS)          V_DS ≥ V_GS + V_P
```

Le canal conduit donc à V_GS = 0 et se bloque à V_GS = −V_P. La grille n'est pas isolée : deux jonctions la relient au drain et à la source (I_S = 10⁻¹⁴ A). Poussée dans le sens passant, elle conduit vers 0,6 V. Newton limite ces jonctions comme une diode. Valeurs et sources dans `15-AUDIO.md` §4.

### BJT : Ebers-Moll simplifié

Deux diodes (base-émetteur, base-collecteur) et deux sources de courant commandées, avec β_F et β_R. Assez pour les portes RTL et TTL, et pour un amplificateur à émetteur commun.

### Relais

Bobine : la résistance r du fil en série avec l'inductance L, elle-même en parallèle avec R_p (pertes dans le fer). L'état est i_L.

```
r = U_n² / 0,15 W      L = 1,7 ms · r      R_p = 10 · r
v = r·i + e            i = i_L + e / R_p   L · di_L/dt = e
```

L'**armature** a une position p, de 0 (repos) à 1 (collée), qu'elle parcourt en 0,9 ms. Elle part quand i_L atteint 0,62·U_n/r et revient quand i_L retombe à 0,30·U_n/r : cet écart (hystérésis) évite les battements. Chaque contact rebondit une fois en se fermant. Fermé, il vaut 0,1 Ω ; ouvert, 1 GΩ. Référence : Omron [G5V-1](https://files.tapr.org/product_docs/TUC52/g5v-1.pdf) (2,5 ms au collage, 0,9 ms au relâchement).

Au repos, le solveur fait des pas de 50 ms : l'armature pourrait partir et arriver dans le même pas. Chaque composant de ce genre (`EvolvingComponent`) annonce donc son prochain **évènement**. Le pas s'y arrête, et il est refait une fois plus court si l'évènement n'apparaît qu'après coup. À la coupure, L impose une surtension de 10·U_n : il faut une diode de roue libre pour protéger le transistor qui commande la bobine.

### Tubes

La **triode** (ECC83) suit le modèle de [Koren](https://www.normankoren.com/Audio/Tubemodspice_article.html) :

```
E1  = (V_ak / 600) · ln(1 + exp(600 · (1/100 + V_gk / √(300 + V_ak²))))
I_a = 2 · E1^1,4 / 1060                                      (0 si V_ak ≤ 0)
```

La **diode à vide** ([6X4](https://frank.pocnet.net/sheets/093/6/6X4.pdf)) suit la loi de Child-Langmuir, I = 6,8·10⁻⁴ · V^1,5 (22 V à 70 mA, p. 2).

Le **filament** met plusieurs secondes à chauffer. Son échauffement x tend vers (V_h / 6,3)² avec τ = 10 s ; la température varie comme x^¼ (rayonnement), et la cathode ne peut fournir plus que le courant d'émission de Richardson. Un tube froid donne 12 % de son courant à 2 s, 54 % à 3 s, 96 % à 5 s. Le filament n'est pas câblé sur le schéma : la carte le chauffe. Dans l'aperçu, les tubes sont déjà chauds.

### Transformateur

Un seul état, le courant magnétisant i_m ; les fuites sont négligées. Avec n = U_2/U_1 :

```
v_1 = r_1·i_1 + e        v_2 = r_2·i_2 + n·e        (i_1 et i_2 entrants)
i_1 + n·i_2 = i_m + e/R_fer                         L_m · di_m/dt = e
```

Puissance 5 VA, calculé pour 50 Hz. En continu, e s'annule et seul r_1 limite le courant : le transformateur grille, comme un vrai.

### Zener et LED

La zener ajoute à la diode un courant inverse 5 mA · exp((−v − V_z) / V_K). V_K, la raideur du coude, dépend de V_z : mou sous 6 V, raide vers 7,5 V ([BZX55](https://www.vishay.com/docs/85604/bzx55.pdf), tableau p. 2). La LED rouge est une diode de Shockley (I_S = 1,33·10⁻²⁴ A, n = 1,344) avec 10 Ω en série : 1,85 V à 10 mA ([TLUR5400](https://www.vishay.com/docs/83055/tlur540.pdf), fig. 5).

### Circuits intégrés analogiques : des macromodèles

Simuler les 20 transistors d'un 7805 coûterait cher pour rien. On écrit directement le comportement de la fiche.

**Régulateur** `LinearRegulator` ([µA7805](https://www.ti.com/lit/ds/symlink/ua78.pdf), TI SLVS056P) : 5 V derrière 17 mΩ, chute minimale 1,7 V + 0,3 Ω·I, courant limité à 2,2 A puis replié (0,75 A en court-circuit). La puce chauffe de 19 °C/W avec τ = 10 s et réduit son courant à 150 °C : une surcharge ne la détruit pas. Plus de 35 V à l'entrée, si.

**AOP** `OpAmp` ([LM358](https://www.ti.com/lit/ds/symlink/lm358.pdf), TI SLOS068AB, §5.5 ; un seul amplificateur par boîtier, comme le LM321) :

```
étage d'entrée :  I = gm · (V+ − V−), saturé        → pente maximale 0,5 V/µs
compensation   :  C en parallèle avec R, nœud caché → gain 140 000, produit gain-bande 1,2 MHz
sortie         :  suiveur limité à +30 / −20 mA, de V− à V+ − 1,35 V
```

La sortie ne monte donc pas jusqu'à V+ : sous 5 V, un comparateur donne 3,65 V.

### Composants de l'audio (phase 9, en cours)

Équations complètes, valeurs et sources dans `15-AUDIO.md` §3 et §4.

| Composant | Modèle |
| --- | --- |
| Rail ±12 V `RailSource` | I = I_max · s(e / (r·I_max)), avec e = consigne − v et s(x) = x/√(1 + x²). Non linéaire, sans inconnue de courant |
| Condensateur polarisé | C avec ESR = tan δ / (2π·120 Hz·C), résistance de fuite 1/(0,01·C), diode du − vers le + |
| AOP TL072 | Le macromodèle ci-dessus avec d'autres valeurs (`OpAmpModel`) ; entrées et sortie s'arrêtent avant les deux alimentations |
| OTA LM13700 `Ota` | I_s = I_ABC · tanh((v₊ − v₋) / (2·V_T)), I_ABC lu dans deux jonctions au-dessus de V−. Six branches de courant, dérivées exactes par rapport aux cinq tensions prises depuis V−. 5 pF à la sortie, dans un condensateur à part |
| JFET 2N5457 et 2N5460 `Jfet` | Loi du MOSFET à seuil négatif et deux jonctions de grille (ci-dessus) |
| Haut-parleur | Résistance de 8 Ω, 1 W |
| Jack | 1 kΩ et générateur d'essai (entrée), ou 100 kΩ (sortie) |

### Capteurs (phase 10)

Pour le solveur, un capteur est une résistance ordinaire (`SensorParts`), que la carte remplace quand l'ambiance change.

```
Photorésistance :  R = min(100·R10, R10 · (E / 10 lx)^(−γ))        γ = 0,6
Thermistance CTN : R = R25 · exp(B · (1/T − 1/298,15 K))           B = 3950 K, T en kelvins
```

| Pièce | Valeurs par défaut et limites | Source |
| --- | --- | --- |
| LDR GL5528 | R10 = 10 kΩ (fiche : 10 à 20 kΩ), 1 MΩ dans le noir, 100 mW, 150 V | Senba, « GL55 Series CdS Photoresistor Manual », p. 1 et 2 |
| CTN MF52-103 | R25 = 10 kΩ, B = 3950 K, 50 mW, −40 à +125 °C | Fiche générique de la série MF52 |

| Grandeur (R10 = R25 = 10 kΩ) | R |
| --- | --- |
| Noir, 1 lx, 100 lx, 10 000 lx | 1 MΩ, 40 kΩ, 2,5 kΩ, 158 Ω |
| 0 °C, 25 °C, 100 °C | 33,6 kΩ, 10 kΩ, 698 Ω |

Non modélisés : l'auto-échauffement de la CTN (2 mW/°C), le temps de réponse de la LDR (20 à 30 ms, plus court qu'un tick), sa dépendance à la couleur.

Les réglages « lumière » et « température » d'un capteur ne servent qu'à l'aperçu. Une carte posée reçoit une `Ambient(lux, °C)` du jeu, comme elle reçoit VCC. Elle ne remplace un capteur que si sa résistance a varié de plus de 1 % (moins d'un code du CAN) : sinon elle reste endormie. Sans capteur, rien n'est lu ni recalculé.

### Sortie numérisée (CAN 8 bits)

Une sortie réglée sur « CAN 8 bits » occupe 8 conducteurs. Une fois par tick (20 échantillons/s), à la fin du calcul :

```
code = ⌊256 · V / Vref + 0,01⌋, borné de 0 à 255
```

Vref est la tension d'un « 1 » de la carte : VCC (5 V) sur une carte logique, la tension du réseau (12 V nominaux) sur une carte à relais, 5 V sur une carte à tubes ou audio, comme pour les autres broches. L'infobulle du réglage l'affiche. La conversion est donc **ratiométrique** : un pont alimenté par VCC donne le même code si VCC baisse. Les conversions sont parfaites : ni bruit, ni erreur d'un LSB. La marge de 0,01 LSB compense l'isolement de 1 GΩ des nœuds : deux résistances égales donnent bien 128.

Le réglage ne se coche pas d'un double-clic, et décoché il ne laisse rien dans le plan. Une sortie élargie se replace sans pousser les broches voisines ; si une broche change de face, l'éditeur le dit.

## 6. Coût de calcul : la contrainte principale

Une constante de temps RC de 1 kΩ × 1 µF vaut 1 ms : il faut Δt ≤ 100 µs, soit environ **500 pas par tick** de 50 ms. Pour n = 100 nœuds, une LU dense coûte ~n³/3 ≈ 3·10⁵ opérations. Avec 3 itérations de Newton par pas, cela fait de l'ordre de **5·10⁸ opérations par tick et par carte**. C'est beaucoup trop.

Les parades, à combiner :

1. **Circuit linéaire + pas fixe** : G est constante, donc on factorise une fois et chaque pas ne coûte qu'une substitution, en O(n²).
2. **Matrice creuse** : un circuit réel a peu de connexions par nœud, et une LU creuse est bien moins chère.
3. **Pas adaptatif** : grand Δt quand rien ne bouge, petit Δt sur les fronts.
4. **Séparation des rôles** : la simulation fine tourne dans l'éditeur (oscilloscope). Dans le monde, une carte analogique reste petite (alimentation, ampli, oscillateur lent), et le gros du calcul passe par le moteur logique (`06-SIMULATION-LOGIQUE.md`).
5. **Fil séparé** : la simulation d'aperçu côté client tourne hors du fil de rendu.

### Mesures (2026-12-22, un cœur du PC de développement, JDK 21)

LU dense, matrice refactorisée à chaque itération, sans aucune des parades ci-dessus.

| Nœuds | Réseau RC linéaire | Chaîne d'inverseurs CMOS |
| --- | --- | --- |
| 10 | 1,2 µs/pas | 2,2 µs/pas |
| 50 | 15 µs/pas | 38 µs/pas |
| 100 | 65 µs/pas | 308 µs/pas |

Un tick dure 50 ms, et tout le serveur le partage. Avec un budget de 1 ms par carte, on peut donc calculer environ 450 pas pour un circuit CMOS de 10 nœuds, mais 3 seulement à 100 nœuds. Les parades 1 et 2 restent nécessaires avant d'autoriser de grosses cartes analogiques dans le monde.

Relais et tubes, mesurés en 2026-12 sur le même PC : au repos, une carte coûte un pas par tick puis s'endort. Un vibreur (relais qui se coupe lui-même, 295 Hz) avec son buzzer coûte 1,0 à 1,7 ms par tick. Une carte porte 16 relais au plus, et les cartes les moins gourmandes sont servies d'abord.

## 7. Composants par ère

| Ère | Composants |
| --- | --- |
| 0 · Électricité | Sources, interrupteur, résistance, voltmètre, ampèremètre (dynamo, câble et lampe sont des blocs du monde) |
| 1 · Relais | Bobine, relais inverseur (COM, NC, NO), condensateur, buzzer |
| 2 · Tubes | Diode et triode à vide, transformateur, condensateur haute tension |
| 3 · Transistors | Diode Si, Zener, LED, BJT NPN/PNP, MOSFET N/P, potentiomètre, photorésistance, thermistance CTN |
| 4 · CI | Régulateur 5 V et AOP. Le quartz et les puces sont dans l'éditeur **logique** |
| Audio | Ère 3 : condensateur polarisé, rail VEE. Ère 4 : AOP audio, OTA. Jacks, haut-parleur et JFET : ère à préciser |

## 8. Outils de l'éditeur

- **Sondes** : tension d'un nœud, courant d'une branche.
- **Oscilloscope** : 2 à 4 voies, base de temps réglable, déclenchement, mesures, curseurs, XY et FFT (§8.1).
- **Réglages en direct** : interrupteurs, potentiomètres et valeurs agissent sur la simulation en cours (§8.2).
- **Bode et courbes** : gain et phase selon la fréquence, ou réseau de caractéristiques, à la place de l'oscilloscope (§8.3).
- **ERC** (contrôle des règles électriques) : nœud flottant, source de tension en court-circuit, broche non connectée. Sur une carte audio : rail ±12 V en court-circuit ; ailleurs : VEE refusé.
- **Mise en garde** : composant hors de ses limites (puissance, V_max) → il grille en simulation, et donc aussi dans le monde.

### 8.1 Oscilloscope

Les calculs sont des classes pures de `sim.scope` ; l'écran ne fait que dessiner. La mémoire garde un point par pas de la base de temps (200 par division) et ceux que le solveur ajoute sur les fronts, à au moins un quart de pas l'un de l'autre. **Les points ne sont donc pas réguliers** : toutes les intégrales se font par trapèzes sur les vraies dates.

**Déclenchement** (`Acquisition`). Un front compte quand le signal, passé sous `niveau − hystérésis`, remonte au niveau (l'inverse pour un front descendant) ; sa date est interpolée. Le niveau automatique est le milieu du signal sur les deux derniers écrans, l'hystérésis 5 % du crête à crête (réglable : 2, 5, 10, 25 %). Le front est placé au cinquième de l'écran. Modes : **Auto** (l'écran défile si aucun front depuis deux écrans), **Norm** (la dernière trace déclenchée reste), **Mono** (le premier front après l'armement fige l'écran).

**Mesures** (`Measurements`), sur l'écran, et sur un nombre entier de périodes quand il y en a une (fronts montants au milieu du signal) :

```
moyenne = (1/T)·∫ v dt        efficace = √((1/T)·∫ v² dt)
f = nombre de périodes / durée        rapport cyclique = temps au-dessus du milieu / durée
```

**Spectre** (`Spectrum`). L'écran est rééchantillonné sur N = 4096 points réguliers (interpolation linéaire), la moyenne retirée, puis fenêtre de Hann `w_n = 0,5 − 0,5·cos(2πn/N)` et FFT (`sim.dsp.Fft`, commune avec l'audio). L'amplitude crête de la raie k vaut `2·|X_k| / Σw_n` ; Δf = 1/durée et la plus haute fréquence montrée 1000·Δf : la mémoire ne garantit que 2000 points par écran. L'interpolation linéaire abaisse le haut de cette plage (−12 % à 400·Δf, −1,8 dB à 500·Δf). Un sinus qui tombe entre deux raies s'y lit jusqu'à 1,4 dB trop bas (et s'étale sur les voisines).

### 8.2 Réglages en direct

Si seuls des réglages changent (valeurs, interrupteur, niveau d'une entrée, sondes, base de temps), la simulation continue : les composants modifiés sont remplacés (`AdaptiveSolver.replace`) avec la tension du condensateur, le courant de la bobine, la position du relais ou la chaleur du filament d'avant. Changer C garde sa **tension** (et non sa charge, contrairement à un vrai condensateur variable). Ajouter, retirer ou déplacer un composant ou un fil relance à t = 0, comme le bouton ↻. Une source sinusoïdale dont on change la fréquence garde son angle : sa phase est reportée, il n'y a pas de saut.

### 8.3 Bode et courbes

Trois onglets, posés sur le bas de la feuille, choisissent l'instrument : **Oscillo**, **Bode**, **Courbes** (décision D181). Rien n'est calculé pour un onglet fermé. Les choix et les calculs sont dans `sim.curves`, les analyses au §10 et au §11 ; l'écran ne fait que dessiner.

Chaque bouton de choix passe au suivant, mais **le composant sélectionné sur la feuille passe devant** : avec trente résistances, on sélectionne la bonne, puis on clique sur le bouton.

| Choix | D'office |
| --- | --- |
| Entrée (Bode) | Ce qui porte un signal : un sinus ou un jack d'amplitude non nulle, puis un créneau. Sinon un sinus ou un jack à 0 V, une entrée, une source continue, l'alimentation, une boucle |
| Sortie (Bode), Y (Courbes) | La première sonde qui n'est pas posée sur la source elle-même. Sans sonde, Courbes montre le courant de ce qui varie, sauf si c'est déjà un courant |
| Fréquences | 10 Hz à 1 MHz. La fin vaut au moins 1,1 fois le début |
| Ce qui varie | La première source de tension, de 0 à sa valeur, ou d'une crête à l'autre ; réglée à 0 V, de 0 à l'alimentation, ou de −12 à +12 V en technologie audio ; une résistance, de R/10 à 10·R, en logarithmique ; un potentiomètre, d'un bout à l'autre |
| Famille | Aucune, puis la source de courant d'abord ; 2, 3, 5 ou 8 courbes |
| Aller et retour | Oui : une hystérésis se voit sans la chercher. Le retour est plus sombre |

- **Courant d'un composant** : l'extracteur ajoute un ampèremètre de 0 V, invisible, au collecteur ou au drain d'un transistor, à la sortie d'un circuit intégré, à la première broche ailleurs. Positif, il entre dans le composant ; pour une source ou un jack d'entrée, positif veut dire débité. Son nœud est le dernier du circuit : les autres gardent leur numéro, et le montage l'état affiché.
- **Gain de boucle** : un ampèremètre posé dans le retour est proposé comme entrée « Boucle ». La sortie n'a alors rien à choisir. Son « + » va vers la sortie de l'ampli ; à l'envers, la courbe est retournée et l'infobulle le dit (§10).
- **Coupures** : comptées depuis le plateau, même s'il est au-delà de la plage. Si le gain monte encore au bord et qu'aucune coupure ne tombe dedans, le bandeau écrit « plateau hors plage », et l'infobulle dit d'élargir de ce côté.
- **Bas du cadre** : une courbe qui descend plus bas s'arrête au bord. Elle ne le longe pas, ce qui ressemblerait à un plateau.
- **Unité du gain** : dB pour un rapport de deux tensions ; dB(Ω) ou dB(S) entre une tension et un courant. La fréquence de gain unité n'y a pas de sens : elle n'est pas montrée.

**Point de départ** (décision D182) : l'analyse part de l'état affiché par la simulation. Une bascule est donc analysée du côté où elle est, et « 2 états » le rappelle. L'alimentation est prise établie, à sa valeur nominale : la haute tension d'une carte à tubes met 2 ms à monter. Un sinus est pris à sa moyenne.

**Calcul** : sur son propre fil. Une autre demande, une modification du dessin, un autre onglet ou la fermeture de l'écran l'interrompent avant la résolution suivante. Au-delà de 250 ms, l'avancement s'affiche et ↻ devient ✕, qui abandonne. La courbe suit le dessin toute seule ; après une bascule venue de la simulation, c'est ↻ qui la refait.

**Refus**, dits à la place de la courbe avec quoi faire : circuit qui oscille (et sa fréquence, si elle est connue), équilibre qui ne tient pas, circuit sans solution, entrée qui n'arrive en sortie à aucune fréquence, sonde dans le vide.

Le bouton **?** de Bode n'apparaît que si le schéma contient un transistor ou un AOP : il dit ce que leur modèle ne montre pas (§10).

### Quand un composant grille

La chaleur suit la même équation qu'un circuit RC (`Ratings`, `StressMonitor`) :

```
charge = max(P / P_max, (I / I_max)²)        dx/dt = (charge − x) / τ
```

x = 1 est la limite permanente, x = 2 la destruction. Sous une charge constante c > 2, la mort arrive à t = τ·ln(c / (c − 2)) : 3,1 s pour une résistance de 1/4 W qui dissipe 2,5 W (c = 10, τ = 14 s). Une tension trop élevée claque le composant immédiatement.

Quand la simulation ne suit pas le temps réel :

- **dans l'aperçu**, la chaleur garde le temps réel : la charge moyenne mesurée est prolongée pendant le temps qui n'a pas été calculé. Sans cela, à 1 µs/div, rien ne chaufferait jamais ;
- **sur une carte posée**, la chaleur ralentit avec le circuit. Une carte 100 fois trop lente met donc 100 fois plus de temps à griller un composant surchargé. Prolonger la charge détruirait des composants sains : l'appel de courant d'un condensateur dure 1 ms, mais plusieurs secondes réelles sur une telle carte (D82).

## 9. Plan de validation (phase 0)

| Test | Circuit | Grandeur vérifiée | Tolérance |
| --- | --- | --- | --- |
| DC-1 | Diviseur 5 V, 1 kΩ / 2 kΩ | V2 = 3,333 V | 0,1 % |
| DC-2 | Pont de Wheatstone | Tension différentielle | 0,1 % |
| TR-1 | RC 1 kΩ / 1 µF, échelon 5 V | v_C(τ) = 63,2 % | 1 % |
| NL-1 | 5 V, 1 kΩ, diode 1N4148 | V_D et I_D | 1 % vs LTspice |
| NL-2 | Inverseur CMOS 5 V | Caractéristique V_out(V_in), seuil | 1 % vs LTspice |
| TR-2 | Inverseur CMOS chargé | t_pd | 5 % vs LTspice |
| TR-3 | Multivibrateur astable, 47 kΩ et 10 µF (`tr3-astable.asc`) | Période : 0,6796 s | 1 % vs LTspice |
| TR-4 | LC 0,1 H et 1 mF sans perte | Amplitude après 100 périodes | 1 % vs calcul exact |
| CH-1 | Astable à deux NPN de 1 kHz (`ch1-astable-1khz.asc`), par le banc de défis (`17-DEFIS.md`) | Fréquence à 4,5 V : 984,25 Hz ; puissance à 5,5 V : 17,12 mW | 0,05 % et 1 % vs LTspice |

Les fichiers `.asc` LTspice de référence vont dans `src/test/resources/ltspice/`. L'analyse en petits signaux et le balayage continu ont leurs propres tableaux, §10 et §11.

## 10. Analyse en petits signaux (phase 10)

L'équivalent du « .ac » de SPICE : le diagramme de Bode d'un montage (`SmallSignalAnalysis`, décision D169). L'écran est décrit au §8.3.

### Équation

Autour du point de repos x₀, chaque composant est remplacé par sa tangente. On ajoute une source d'essai de 1 V ou 1 A à une source du circuit, on éteint toutes les autres, et on résout à chaque fréquence, en complexes :

```
(G + Y(ω)) · x = b          ω = 2π·f
```

- **G** est réelle. Ce sont les tampons de Newton (§5) au point de repos, sans leurs ordonnées à l'origine. Elle ne dépend pas de la fréquence.
- **Y(ω)** vient des seuls composants à mémoire. Les modèles compagnons (§4) n'y servent pas : l'admittance est exacte.
- **b** ne contient que la source d'essai.

LU dense complexe à pivot partiel (`ComplexLu`), avec les seuils de D26 et D28. L'essai vaut 1, mais le circuit est devenu linéaire : la réponse est celle d'un signal infiniment petit.

### Tampons complexes

Une admittance y entre i et j se place comme une conductance : +y sur la diagonale, −y ailleurs.

| Composant | Tampon |
| --- | --- |
| Condensateur, r en série | y = jωC / (1 + jωrC) |
| Bobine, r en série | y = 1 / (r + jωL) |
| Bobine du relais | y = 1 / (r + (R_p ∥ jωL)) ; contacts : leur résistance, armature immobile |
| Transformateur, n = U_2/U_1 | y_m = 1/R_fer + 1/(jωL_m) et D = y_m + 1/r_1 + n²/r_2 |
| | y_11 = (y_m + n²/r_2) / (r_1·D), y_22 = (y_m + 1/r_1) / (r_2·D), y_12 = y_21 = −n / (r_1·r_2·D) |

### Point de repos

C'est la partie délicate : résoudre directement le régime continu donne à un multivibrateur un équilibre où il ne s'arrête jamais, donc une belle courbe fausse. `OperatingPoint` procède en trois temps (D170) :

1. **Se poser** (`Settling`). Depuis son état présent, sources figées à t = 0, le circuit avance en Euler implicite jusqu'à ce que plus rien ne bouge. Le pas quadruple au calme. Une bascule garde ainsi l'état dans lequel on l'analyse.
2. **Résoudre exactement** le régime continu à cet endroit (`SteadyCircuit`). Condensateur : ouvert, avec 1 TΩ de fuite, comme le G_min de SPICE. Bobine : sa résistance, au moins 1 µΩ. Relais : bobine, contacts, et armature là où le courant l'envoie.
3. **Vérifier que l'équilibre tient** (`NaturalModes`). Un pas d'Euler implicite h multiplie l'état du circuit par M = (I − h·A)⁻¹, mesurée colonne par colonne. Ses valeurs propres μ donnent les pôles, λ = (1 − 1/μ)/h, avec h de 0,1 ps à 1 000 s.

| Pôles à partie réelle positive | Conclusion |
| --- | --- |
| Aucun | Point de repos accepté |
| Un nombre impair, tous réels | Milieu d'une bascule : on la pousse un peu, elle se pose d'un côté. `severalStates` est vrai |
| Une paire complexe | Oscillateur : `RestPointException`, avec la fréquence de départ quand elle est connue |
| Un nombre pair de réels, ou un circuit qui ne se pose jamais | Oscillateur à relaxation : `RestPointException` |

`severalStates` est aussi vrai quand un second calcul, parti des tensions retournées, trouve un autre équilibre. Un « non » n'est donc pas une preuve.

### Courbe et mesures

- **Grille** : de 1 mHz à 1 GHz, 200 points par décade au plus. Chaque résonance (pôles de Q > 2) a son propre point. Entre deux points où la phase tourne de plus de 20°, le balayage en ajoute (1 000 au plus).
- **Phase dépliée** : chaque point prend l'angle le plus proche du précédent. Un montage inverseur part de +180°.
- **Plancher** : une sortie 10¹⁴ fois plus petite que la plus grande tension du circuit n'est que de l'arrondi. Elle est comptée nulle, −400 dB et sans phase (NaN). Quatre cellules RC en cascade y arrivent trois décades et demie au-dessus de leur fréquence ; le reste de la courbe est bon.
- **Mesures** (`BodeMeasures`) : gain maximal, coupures à −3 dB sous ce maximum (avec leur sens), pentes au début et à la fin, fréquence de gain unité et marge de phase. Chaque fréquence est recalculée par le solveur, pas interpolée.
- **Plateau** : une coupure se compte depuis un plateau. Si le maximum est à un bord de la plage et que la courbe y penche de plus de 0,02 dB par décade, le vrai maximum est au-delà. On l'y cherche, par quarts de décade, jusqu'à ce que le gain ne monte plus ou redescende. La coupure ne dépend donc pas de la plage : celle d'un premier ordre est juste à 0,1 % près. Si le gain monte sans fin (un intégrateur parfait), aucune coupure n'est donnée.
- **Gain unité** : la descente sous 0 dB ne compte que si le gain est d'abord monté à plus de 0,1 dB. Un gain de 1 arrondi ne franchit rien.
- **Gain de boucle, sans ouvrir la boucle** : une source de 0 V en série dans le retour sert d'essai, et on compare la tension de ses deux côtés. Ouvrir la boucle ferait saturer l'AOP. La mesure est juste si le côté qui attaque a une impédance bien plus faible que le côté attaqué, comme à la sortie d'un AOP. Le rapport de ces deux tensions est −T, T étant le gain de boucle. La marge, 180° + arg T, est donc l'angle de ce rapport au gain unité, dans ]−180°, 180°]. Elle ne dépend pas de la plage.
- **Sens de l'ampèremètre** : à l'envers, le rapport serait −1/T. Le circuit réduit à ses tangentes ne sature pas : on peut donc y ouvrir la boucle, et l'attaquer d'un côté puis de l'autre, de 1 mHz à 1 GHz. Si elle n'amplifie que de « + » vers « − », l'ampèremètre est à l'envers et le rapport est retourné. Si elle n'amplifie dans aucun sens, ou dans les deux, rien n'est prouvé : le branchement est gardé.

### Ce que la courbe ne montre pas

La réponse est celle des **modèles** du mod. Elle est approchée pour :

| Composant | Limite |
| --- | --- |
| Diode, Zener, LED | Aucune capacité de jonction ni de diffusion : trop rapides |
| BJT, MOSFET | Seulement les 5 pF de la grille ou de la base à la masse. Pas de capacité grille-drain, donc **pas d'effet Miller** : la bande d'un étage à transistor est très optimiste |
| JFET | Aucune capacité (celles d'un 2N5457 réel sont de quelques picofarads) |
| Triode | Les trois capacités entre électrodes y sont, donc l'effet Miller aussi. La cathode garde sa température, qui ne dépend que du filament |
| Diode à vide | Aucune capacité |
| AOP | Un seul pôle, produit gain-bande exact. Pas de second pôle : la marge de phase d'un AOP réel est plus faible. **Pente maximale et écrêtage invisibles** : un petit signal ne les atteint jamais |
| OTA | Un seul pôle, dû à ses 5 pF de sortie |
| 7805 | Statique : réjection de 78 dB et 17 mΩ à toute fréquence. En réalité, les deux se dégradent en montant. Température de la puce figée |
| Transformateur | Pas de fuites : aucune chute en haute fréquence |
| Relais | Armature immobile : elle ne bouge que pour un grand signal |
| Condensateur polarisé | ESR constante, pas d'inductance |
| Haut-parleur, buzzer | Résistances pures : pas de résonance mécanique |
| Sources variables | Figées : un sinus à sa moyenne, un créneau à son niveau de départ. L'éditeur prend l'alimentation à sa valeur nominale |

### Validation

| Référence | Circuit | Écart admis |
| --- | --- | --- |
| Théorie | RC : 1/√(1 + (ωRC)²) et −arctan(ωRC), sur neuf décades | 10⁻¹² |
| LTspice `ac1` à `ac7` | RC, RLC, émetteur commun, AOP (boucles fermée et ouverte), triode, transformateur et relais, JFET et CMOS, filtre OTA-C | 0,01 dB et 0,1° |
| Régime continu | Chaque composant du catalogue : gain à 1 nHz contre pente mesurée | 10⁻⁴ |
| Transitoire | Chaque composant du catalogue : sinusoïde de 2 mV à 1 kHz (sauf les générateurs de signaux) | 5·10⁻³ |
| Transitoire | Filtre à OTA d'exemple entier, 28 nœuds, à 200 Hz, 1 et 3 kHz | 10⁻³ |

Un composant ajouté au catalogue passe d'office dans `CatalogueSmallSignalTest`.

## 11. Balayage en régime continu (phase 10)

L'équivalent du « .dc » de SPICE et du traceur de caractéristiques (`DcSweep`, décision D171). Une grandeur varie : une source, une résistance, ou toute fonction qui remplace des sources et des résistances (la position d'un potentiomètre en change deux). Une deuxième donne une famille de courbes, par exemple I_C(V_CE) pour plusieurs I_B. Les condensateurs et les bobines sont remplacés comme au §10.

**Continuation.** Chaque point part de la solution du précédent, à l'aller puis au retour. Un trigger de Schmitt garde donc son état tant que cet état existe, et le tracé montre l'hystérésis. Newton seul peut toutefois sauter trop tôt sur l'autre branche, ou se poser sur l'équilibre instable du milieu. Deux contrôles :

- **Saut** : un nœud qui bouge de plus de 0,1 V, plus 4 fois son mouvement au point précédent, fait refaire le point par glissement depuis la dernière solution (`solveByPowerUp`).
- **Tenue** : avec une capacité parasite imaginaire sur chaque nœud, le nombre de modes réels qui s'éloignent est impair quand

```
signe(det G) ≠ signe(det(G + g·I)),   g très grand
```

  Le point est alors refait par glissement ; s'il ne tient toujours pas, il est manquant. Ce contrôle ne voit pas un nombre pair de modes : un oscillateur a donc une courbe continue, celle de son équilibre. C'est aussi ce que fait SPICE.

**Un point manquant vaut NaN**, jamais une valeur inventée, et le suivant repart du dernier bon. Un ronfleur à relais, par exemple, n'a aucun point au-dessus de sa tension de collage.

| Référence | Circuit | Écart admis |
| --- | --- | --- |
| LTspice `dc1` | I_C(V_CE) d'un NPN pour I_B = 10, 30 et 50 µA | 0,1 % |
| LTspice `dc2` | Zener 5,1 V, de −10 à +15 V | 0,1 % |
| LTspice `nl2` | Inverseur CMOS, aller et retour | 0,1 % (ou 10 µV) |
| LTspice `dc3` | Trigger de Schmitt à TL072, aller et retour | 0,1 % ; bascule au même pas de 20 mV |
| Calcul | Relais : colle à 0,62·U_n, décolle à 0,30·U_n | un pas |

### Budgets et mesures

| Plafond | Valeur |
| --- | --- |
| Point de repos | 3 000 pas, deux essais au plus |
| Bode | 2 401 points de grille + 1 000 ajoutés + les résonances |
| Balayage continu | 1 000 points par courbe, 16 courbes, 8 sondes, 200 000 itérations de Newton en tout. Au-delà, la suite est manquante et `truncated` est vrai |

Les deux analyses acceptent un `Runnable`, appelé avant chaque résolution, qui les interrompt en levant une exception.

Mesures du 2026-12-26, un cœur du PC de développement, JDK 21, code déjà chaud :

| Circuit | Point de repos | Bode, 6 décades à 50 points | Balayage continu |
| --- | --- | --- | --- |
| Filtre à OTA, 28 nœuds | 9 ms | 1,6 ms | 17 ms (402 points) |
| 10 étages à BJT, 33 nœuds | 9 à 18 ms | 2 à 16 ms | 12 à 25 ms (201 points) |
| 20 étages, 63 nœuds | 13 à 20 ms | 7 à 9 ms | 28 à 35 ms (201 points) |
| 40 étages, 123 nœuds | 49 à 57 ms | 25 à 28 ms | 116 ms (201 points) |
| VCO, 22 nœuds : refusé | 143 ms | — | — |

Un balayage qui épuise ses 200 000 itérations prendrait environ 40 s à 123 nœuds (extrapolé). L'écran calcule donc hors du fil de rendu, montre l'avancement et sait abandonner (§8.3).

## Références

- **Falstad CircuitJS** ([github.com/pfalstad/circuitjs1](https://github.com/pfalstad/circuitjs1)) : simulateur MNA temps réel en Java (GWT). Référence de lecture pour les modèles compagnons et le pas adaptatif. **Licence GPL** : s'en inspirer, ne pas copier.
- **EJML** ([ejml.org](https://ejml.org)) : algèbre linéaire Java (LU dense et creuse).
- **LTspice** : référence de validation pour tous les tests.
