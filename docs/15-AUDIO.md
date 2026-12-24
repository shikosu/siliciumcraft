# 15 — Audio analogique

La phase 9 ajoute une branche audio : un **synthé modulaire** que le joueur fabrique module par module. C'est à la fois un instrument qu'on joue et un labo d'électronique. La branche est **facultative** : rien d'autre dans le mod n'en dépend (D120).

> **État au 2026-12-24** : l'étape 1 est en cours. Les modèles des §3 et §4 sont en cours d'écriture dans le code. L'écoute (§5) aussi. Les étapes 2 à 6 (§6) ne sont pas codées.

## 1. Vision

- Des modules à construire : on dessine le circuit dans l'éditeur électronique, comme le reste du mod.
- Le mod ne traite **pas** de son venu de l'extérieur : tout le son naît dans les circuits du joueur.
- **Inventer puis accélérer** (D120) : le banc mesure le vrai circuit avec le solveur MNA, puis un modèle rapide le joue en direct. Les défauts sont gardés : justesse, distorsion, plage.
- Le **client calcule le son**. Le serveur garde les plans, les boutons, les cordons et les notes (D121). C'est une exception à « le serveur fait autorité », limitée au son.

## 2. Normes des signaux

Ces valeurs sont des **propositions retenues** : elles restent modifiables (D125, D128).

| Signal | Norme |
| --- | --- |
| Hauteur d'une note (CV) | 1 V par octave : f = f₀ · 2^V, avec f₀ = 261,63 Hz, le do du milieu du piano, à 0 V (D129) |
| Commande | 0 à 5 V |
| Porte (*gate*) | 0 V ou 5 V ; lue à 1 au-dessus de 2,5 V (D129) |
| Audio | ±5 V, soit 10 V crête à crête |
| Alimentation | ±12 V, 500 mA par rail |
| Rack | 8 emplacements |

## 3. L'alimentation ±12 V

La technologie **Audio** de l'éditeur monte sur la carte un convertisseur à deux sorties : VCC = +12 V et **VEE** = −12 V (D122). C'est le même principe que les 250 V des tubes. Le réseau du monde ne change pas.

```
réseau (6 à 24 V) ──►[ convertisseur ]──► VCC = +12 V   (500 mA, limités à 550 mA)
                                     └──► VEE = −12 V   (500 mA, limités à 550 mA)
```

Référence : Traco Power **TEN 12-2422** (fiche « TEN 12WI », p. 1 et 2) : entrée de 9 à 36 V, ±500 mA nominaux, limitation de courant au-delà de 110 %, 40 mA à vide sous 24 V, rendement de 84 %.

| Grandeur | Loi dans le jeu |
| --- | --- |
| Tension des rails, V_in ≥ 9 V | ±12 V |
| Tension des rails, V_in < 9 V | ±12 V · V_in / 9 V : ils baissent avec le réseau |
| Puissance prise au réseau, V_in ≥ 9 V | P_entrée = 0,96 W + P_sortie / 0,9 |
| Coupure | au-delà de 26 V, comme les autres cartes (choix de jeu ; la fiche accepte 36 V) |

Les 0,96 W sont les pertes à vide (24 V × 40 mA). Sous 9 V, ce terme suit V_in². À 12 W de sortie, le rendement vaut 12 / (0,96 + 12 / 0,9) = 84 %. Le convertisseur ne rend rien au réseau quand le circuit lui renvoie du courant.

### Loi d'un rail (`RailSource`)

Un rail est une source de tension qui ne dépasse pas un courant limite. Avec V_c la consigne (+12 ou −12 V), v la tension du nœud et e = V_c − v :

```
I = I_max · s(e / (r · I_max))        s(x) = x / √(1 + x²)        I_max = 0,55 A      r = 0,1 Ω
```

- Loin de la limite, I ≈ e / r : une source de résistance interne 0,1 Ω (28 mV de chute à 250 mA). Aux 500 mA nominaux, la chute n'est encore que de 0,12 V.
- En court-circuit, I tend vers 0,55 A et la tension s'effondre.
- Le rail absorbe aussi du courant. Un vrai ne le ferait pas, mais sa tension monterait alors sans fin.

**Stamp**, linéarisé en v_k :

```
g   = s'(e_k / (r · I_max)) / r                 s'(x) = (1 + x²)^(−3/2)
G[n][n] += g + G_min
b[n]    += I(v_k) + g · v_k
```

Le rail n'ajoute **aucune inconnue** au système, contrairement à une source de tension. Newton limite la variation de l'écart e d'une itération à l'autre.

Un court-circuit entre rails, ou entre un rail et la masse, se calculerait sans erreur. L'ERC le cherche donc sur le dessin. Il refuse aussi VEE sur un schéma qui n'est pas « Audio ».

## 4. Les composants

### Condensateur polarisé

Référence : électrolytique aluminium **Nichicon UVR** (CAT.8100M, p. 1). Le modèle a trois éléments :

```
  (+) o──┬───[ C ]───[ ESR ]───┬──o (−)
         ├────[ R_fuite ]──────┤
         └──────◄|─────────────┘      diode de conduction inverse, du − vers le +
```

| Élément | Loi |
| --- | --- |
| Capacité C | 0,1 µF à 0,1 F |
| Tension nominale U_N | 6,3 à 450 V ; la dépasser détruit le composant |
| Résistance série | ESR = tan δ / (2π · 120 Hz · C) |
| Fuite | I = 0,01 · C · V, soit R_fuite = 1 / (0,01 · C). La fiche ne donne cette loi que jusqu'à 100 V ; au-dessus, un vrai fuit davantage |
| Conduction inverse | I = I_S · (exp(V / (n·V_T)) − 1), I_S = 10⁻⁷ A, n = 4,2 |

tan δ à 120 Hz dépend de U_N. On ajoute 0,02 par tranche de 1 000 µF au-delà des 1 000 premiers. Entre deux tensions, on prend la série du dessus.

| U_N (V) | 6,3 | 10 | 16 | 25 | 35 | 50 | 63 | 100 | 315 | 450 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| tan δ | 0,28 | 0,24 | 0,20 | 0,16 | 0,14 | 0,12 | 0,10 | 0,08 | 0,20 | 0,25 |

Exemple : 10 µF sous 25 V donne ESR = 0,16 / (2π · 120 · 10⁻⁵) ≈ 21 Ω.

À l'envers, la diode laisse passer 1 mA à 1,0 V et environ 100 mA à 1,5 V. Au-delà de 0,25 W, le composant chauffe ; au-delà de 0,5 W soutenus, il grille (échauffement de 2, D38 ; constante de temps 5 s). **La courbe inverse, les 0,25 W et les 5 s sont des choix de jeu** : la fiche ne les donne pas. L'échauffement par le courant d'ondulation n'est pas modélisé.

**Limite de 10 µF** (D123) : au-delà, un condensateur est polarisé en pratique. L'éditeur ne laisse plus saisir davantage sur les deux condensateurs non polarisés. Les plans déjà dessinés gardent leur valeur.

### AOP audio, type TL072

Référence : TI **SLOS080W** (rév. juillet 2025), §5.1, §5.5, §5.7 à §5.9. Le composant est **un** amplificateur du boîtier. C'est le même macromodèle que le LM358 (`04` §5), avec d'autres valeurs (`OpAmpModel`, D124).

Tensions par rapport à V− : p et n les entrées, s l'alimentation, c le nœud de compensation, o la sortie. H est un échelon adouci et s(x) la fonction du §3.

```
étage d'entrée   I = I_1 · s(g_m·(p − n)/I_1) · H(s + 0,5 V − min(p, n)) · H(max(p, n) − 3 V)     V− → c
compensation     C_c = 30 pF en parallèle avec R_c = A₀ / g_m                                     c → V−
butées           c reste entre 1,33 V et s − 1,33 V
sortie           125 Ω, courant fourni ou absorbé limité à 26 mA
repos            1,4 mA entre V+ et V−

I_1 = SR · C_c = 600 µA          g_m = 2π · GBW · C_c ≈ 990 µS
```

| Valeur | TL072 | LM358, pour comparer |
| --- | --- | --- |
| Produit gain-bande | 5,25 MHz | 1,2 MHz |
| Vitesse de balayage | 20 V/µs | 0,5 V/µs |
| Gain continu A₀ | 200 000 | 140 000 |
| Entrées | l'une au moins à 3 V au-dessus de V−, jusqu'à V+ + 0,5 V | de V− à V+ − 1,2 V |
| Courant d'entrée | 65 pA | 10 nA |
| Limites | 42 V d'alimentation et sur les entrées, 1,5 W | 40 V et 32 V, 1,5 W |

**Non modélisés** : inversion de phase (quand les deux entrées sont trop près de V−, l'étage d'entrée s'éteint et la sortie descend en butée ; un vieux TL072 peut au contraire remonter), bruit, tension de décalage d'entrée.

### OTA, type LM13700

Référence : TI **SNOSBW2F** (rév. F), §6.1, §6.4, figures 3 à 16. Le composant est **un** des deux amplificateurs du boîtier. Sa sortie est un **courant**, et un autre courant règle son gain :

```
I_s = I_ABC · tanh((v₊ − v₋) / (2·V_T))          g_m = I_ABC / (2·V_T)          V_T = 25,85 mV
```

C'est la brique de l'ampli commandé (I_s dans une résistance), du filtre (I_s dans un condensateur, coupure g_m / 2πC) et de l'oscillateur (I_s charge un condensateur).

**La commande** I_ABC entre dans deux jonctions placées au-dessus de V−. Le joueur la fixe par une résistance : I_ABC ≈ (V_commande − V− − 1,4 V) / R. Sous ±12 V, 22 kΩ vers la masse donnent 0,48 mA. **Sans résistance, la puce grille.**

Tensions par rapport à V− : p et n les entrées, b la commande, o la sortie, s l'alimentation, h la plus haute des entrées. H est un échelon adouci.

```
commande          I_ABC = 2,2 fA · (exp(b / 55,4 mV) − 1)                            b → V−
paire d'entrée    I = I_ABC · H(h − 1,65 V) · H(s − 1 V − h)
                  I_p = I · a      I_n = I · (1 − a)      a = 1 / (1 + exp(−(p − n)/V_T))
miroir du haut    I_p · tanh((s − o − 0,8 V) / 0,1 V) · (1 + (s/2 − o) / 1,6 kV)     V+ → o
miroir du bas     I_n · tanh((o − 0,6 V) / 0,1 V) · (1 + (o − s/2) / 1,6 kV)         o → V−
bases             I_p / 125 et I_n / 125                                             p → V−, n → V−
alimentation      I + I_n + 0,3 mA                                                   V+ → V−
```

| Grandeur | Modèle | Fiche |
| --- | --- | --- |
| g_m à I_ABC = 500 µA | 9,67 mS | 9,6 mS |
| Tension de commande à 0,1 µA, 10 µA, 1 mA | 0,98 V, 1,23 V, 1,49 V | figure 10 |
| Sortie à vide sous ±15 V | −14,4 V à +14,2 V | les mêmes |
| Résistance entre les entrées à 500 µA | 26 kΩ | 26 kΩ |
| Résistance de sortie à 1 mA | 1,6 MΩ | figure 12 |
| Consommation à 500 µA | 1,3 mA | 2,6 mA pour les deux |
| Capacité de sortie | 5 pF | figure 11 |
| Limites | I_ABC 2 mA, ±5 V entre les entrées, 36 V, 0,57 W | §6.1 |

**Ni diodes de linéarisation ni suiveurs Darlington.** Le boîtier en contient, mais un pont diviseur et un AOP en suiveur les remplacent : les trois modules se font sans eux, avec trois broches de moins à câbler. En contrepartie, l'entrée doit rester petite. À 20 mV entre les entrées, la tangente hyperbolique s'écarte de 5 % de la droite ; à 50 mV, de 23 %. C'est la saturation douce des vieux synthés.

Les 0,3 mA fixes et les 0,1 V de l'arrêt en sortie sont des **choix de jeu**. **Non modélisés** : décalage d'entrée, bruit, inversion de phase quand une entrée approche trop V+.

### JFET, types 2N5457 et 2N5460

Références : onsemi **2N5457/D** (rév. 6, canal N) et **2N5460/D** (rév. 5, canal P). Tous deux sont en TO-92. Le JFET conduit grille à 0 V et se bloque quand on la pousse à l'inverse du canal : en dessous de la source pour un N, au-dessus pour un P. Il sert d'interrupteur (échantillonneur, remise à zéro d'un oscillateur), de source de courant et de résistance variable. La loi est dans `04` §5.

| Valeur | 2N5457 (N) | 2N5460 (P) |
| --- | --- | --- |
| Pincement V_P | 2 V | 2 V |
| I_DSS sous 15 V | 3 mA | 2,2 mA |
| Admittance de sortie | 10 µS | 10 µS (choix de jeu : la fiche ne donne qu'un maximum, 75 µS) |
| β, λ qui en découlent | 0,7125 mA/V², 0,0035 V⁻¹ | 0,5125 mA/V², 0,0049 V⁻¹ |
| Résistance passante, 1/(2·β·V_P) | 351 Ω | 488 Ω |
| Limites | 25 V, 10 mA dans la grille, 0,31 W | 40 V, 10 mA dans la grille, 0,35 W |

La fiche du 2N5457 laisse V_P entre 0,5 et 6 V. On prend 2 V, la seule valeur qui accorde I_DSS et |Yfs| typiques (|Yfs| = 2·I_DSS / V_P). **Tous les JFET du jeu sont identiques** : la dispersion, bien réelle, n'est pas modélisée. Le courant de saturation de la grille (10⁻¹⁴ A) est un choix de jeu. **Non modélisés** : capacités de grille, bruit, claquage progressif.

Le banc des portes refuse l'OTA et les JFET, comme les AOP (D77).

### Haut-parleur

Une résistance de **8 Ω** purs : ni bobine mobile ni membrane. Il supporte **1 W** en permanence (choix de jeu), soit 4 V de crête en sinus. Au-delà il chauffe, et au-delà de 2 W soutenus il grille (D38). Branché en continu sur un rail, il reçoit 8 × 0,55² = 2,4 W et grille en 9 s environ. Dans le monde, il reste **muet jusqu'à l'étape 4**.

### Jack

Le jack relie la carte à un module voisin. Il se règle en entrée ou en sortie.

```
entrée :  pointe ──[ 1 kΩ ]──●──( générateur d'essai )── corps
sortie :  pointe ──[ 100 kΩ ]── corps
```

- 1 kΩ est la résistance de la source voisine, 100 kΩ la charge de l'entrée voisine (D125).
- Son réglage **Signal** dit ce qu'il transporte : audio, hauteur, commande ou porte (§2). Le banc audio s'en sert pour savoir quoi envoyer (§6).
- Le **générateur d'essai** (décalage, amplitude, fréquence d'un sinus) n'existe que dans l'aperçu. Au banc et sur une carte, l'entrée vaut 0 V derrière 1 kΩ, comme un jack sans cordon.

## 5. Écouter dans l'éditeur

Le bouton « Écouter » calcule environ **3 s** de son, puis les joue (D126). Ce n'est pas du temps réel. Le calcul tourne sur un fil à part, côté client.

```
solveur MNA ─► courbe linéaire par morceaux ─► moyennes exactes à 192 kHz
            ─► filtre RIF et décimation par 4 ─► 48 kHz ─► passe-haut 20 Hz ─► son
```

- La moyenne sur chaque intervalle de 1/192 000 s et le filtre à réponse impulsionnelle finie (RIF) retirent ce qui se **replierait** dans la bande audible.
- Le passe-haut de 20 Hz retire la composante continue. Il part chargé à la moyenne du début, pour ne pas ajouter un « poc ».
- Le solveur règle son pas sur les condensateurs. Pour un générateur seul, c'est l'écoute qui y veille : au moins 8 pas par période d'un sinus, et un pas arrêté sur chaque front d'un signal d'impulsions. Un front placé au hasard dans un pas ajouterait des notes parasites, à −30 dB.

**Quel signal ?** La somme des haut-parleurs ; sinon le premier jack de sortie ; sinon la voie choisie à l'oscilloscope.

| Signal | Pleine échelle (crête) |
| --- | --- |
| Haut-parleur | 4 V, soit 1 W dans 8 Ω |
| Jack ou sonde de tension | 5 V |
| Ampèremètre | 5 mA, soit 5 V dans 1 kΩ (choix de jeu) |

Un signal faible n'est **jamais amplifié** : il s'entend faible. Un signal trop fort est réduit, sans écrêtage, et le jeu le signale. Sous −60 dB, le jeu annonce un silence.

Le calcul s'arrête après 20 s réelles : on entend ce qui est prêt. Un composant qui grille l'arrête aussi.

### Coût mesuré

Sur un i5-14400F, un cœur, en secondes de calcul par seconde de son :

| Circuit | Calcul pour 1 s de son |
| --- | --- |
| Oscillateur à 2 AOP | 1,9 s |
| Le même avec un filtre Sallen-Key | 2,8 s |
| Source sinusoïdale et filtre Sallen-Key | 0,36 s |

Le solveur est donc trop lent pour jouer en direct. C'est **la raison du modèle rapide** de l'étape 3. Le serveur ne pourrait pas le faire non plus : toutes ses cartes analogiques se partagent 25 ms par tick (D40), soit 0,5 s de calcul par seconde.

Un oscillateur audio **posé dans le monde** tourne donc au ralenti et prend tout ce budget. Il ne sert à rien avant l'étape 4 : d'ici là, l'audio s'essaie dans l'éditeur.

## 6. Le banc audio (étape 2)

Le banc de test existant mesure les plans de technologie Audio comme il mesure les portes (D130). Il monte le circuit sur les vrais rails ±12 V, avec 1 kΩ derrière chaque entrée et 100 kΩ sur la sortie, et le calcule avec le solveur MNA.

**Ce qu'il attend** : un seul jack de sortie, et au plus un jack d'entrée par sorte de signal. Le convertisseur est le seul à prendre un bus : 8 ou 16 étiquettes d'entrée logiques, la première étant le bit de poids faible. Les potentiomètres restent à la position dessinée.

| Module | Entrées | Sortie | La fonction est remplie si |
| --- | --- | --- | --- |
| Oscillateur | rien, ou une hauteur | audio | il oscille de lui-même, à plus de 100 mV crête ; avec une hauteur, la note monte avec la tension, sur une octave au moins |
| Filtre | audio, et une hauteur ou une commande si la coupure se règle | audio | il atténue d'au moins 12 dB une partie de la bande de 20 Hz à 20 kHz ; avec une commande, sa coupure se déplace d'une octave au moins |
| Ampli commandé | audio et commande | audio | la commande change le gain d'au moins 20 dB, à toutes les fréquences |
| Enveloppe | porte | commande | la sortie monte d'au moins 1 V quand la porte s'ouvre, puis revient au repos |
| Convertisseur | bus de 8 ou 16 bits | hauteur ou commande | chaque bit fait monter la sortie, et chacun plus que le précédent |

Filtre et ampli commandé ont les mêmes jacks : c'est la **mesure** qui les départage. Un filtre garde son gain dans la bande passante et déplace sa coupure ; un ampli commandé change tout le gain.

**Ce qu'il mesure**, sans jamais refuser pour cela :

| Module | Mesures |
| --- | --- |
| Oscillateur | fréquence à 0 V, plage en octaves, justesse (écart au 1 V/octave en centièmes de demi-ton, les *cents*), forme d'une période, amplitude, composante continue |
| Filtre | réponse en fréquence pour plusieurs commandes, coupure à −3 dB, pente, résonance, distorsion |
| Ampli commandé | gain selon la commande, loi linéaire ou exponentielle, distorsion, fuite quand il est fermé |
| Enveloppe | attaque, déclin, maintien, relâchement, forme des courbes |
| Convertisseur | tension à 0, pas (LSB), pleine échelle, erreurs INL et DNL, temps d'établissement |

Tous donnent aussi la puissance prise aux rails. La **réponse en fréquence** vient d'un seul calcul : on applique un petit échelon à l'entrée, et H(jω) est la transformée de Fourier de la dérivée de la sortie, rapportée à la hauteur de l'échelon.

```
H(jω) = (1/ΔV) · ∫ (dv_s/dt) · e^(−jωt) dt
```

## 7. La suite

Seules les grandes lignes sont décidées. La feuille de route est dans `12-ROADMAP.md`.

| Étape | Contenu | À préciser |
| --- | --- | --- |
| 2 · OTA, JFET, banc audio | OTA de type LM13700 et JFET. Le banc mesure le circuit. Il accepte un module imparfait, et ne le refuse que si la fonction n'est pas remplie (D127, §6) | Plusieurs sorties par module, mesure à plusieurs positions des potentiomètres (étape 3) |
| 3 · Moteur rapide | Paquetage `sim.audio`, 48 kHz, sans repliement audible, avec les défauts mesurés | La forme des modèles rapides |
| 4 · Rack et haut-parleur | Modules dans un rack, cordons tirés à la souris, bloc haut-parleur (D128) | La portée du son, le partage entre joueurs |
| 5 · Clavier et séquenceur | Bloc clavier. Séquenceur construit par le joueur, avec un module à inventer qui convertit un bus 8 ou 16 bits en tension (réseau R-2R et AOP). Ni redstone ni MIDI réel | La façon dont les notes arrivent au rack |
| 6 · Survie | Fabrication des composants (des recettes provisoires existent depuis l'étape 1), JEI, tutoriels, quêtes, progrès | Les recettes et leur coût |

Les questions ouvertes (nombre de voix, modules en plus, ère du JFET, des jacks et du haut-parleur) sont dans `13-DECISIONS.md`, Q12 à Q14.
