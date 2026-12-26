# 15 — Audio analogique

La phase 9 ajoute une branche audio : un **synthé modulaire** que le joueur fabrique module par module. C'est à la fois un instrument qu'on joue et un labo d'électronique. La branche est **facultative** : rien d'autre dans le mod n'en dépend (D120).

> **État au 2026-12-24** : les six étapes sont terminées : ±12 V (§3), composants (§4), écoute (§5), banc audio (§6), moteur rapide (§7), rack et haut-parleur (§8), clavier et séquenceur (§9), survie (§10). Des montages complets à OTA et JFET sont dans `16-MODULES-AUDIO.md`.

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
| Courant de chaque entrée à 500 µA | 2 µA | 0,4 µA typique, 5 µA au plus |
| Résistance de sortie à 1 mA | 1,6 MΩ | figure 12 |
| Consommation à 500 µA | 1,3 mA | 2,6 mA pour les deux |
| Capacité de sortie | 5 pF | figure 11 |
| Limites | I_ABC 2 mA, ±5 V entre les entrées, 36 V, 0,57 W | §6.1 |

**Le courant d'entrée est cinq fois celui d'une puce typique.** Dans le modèle, une paire simple relie les deux grandeurs : R_entrée = 4·β·V_T / I_ABC et I_entrée = I_ABC / 2β. Avec β = 125, la résistance est celle de la fiche et le courant reste sous son maximum ; la vraie puce a un étage d'entrée plus fin. On a gardé la résistance, car c'est elle qui charge les ponts diviseurs. Conséquence pour le joueur : 2 µA dans un pont de 220 Ω font 0,4 mV de décalage, sans gravité ; dans 100 kΩ, 0,2 V, et l'étage sature.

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

### Montages d'exemple

Sur une feuille **vide**, en technologie Audio, le bouton « Montages d'exemple… » ouvre une liste de neuf modules : leur schéma, une explication et leurs composants (D155). « Dessiner sur la feuille » pose le montage, avec une sonde sur sa sortie ; Ctrl+Z vide la feuille. C'est ensuite un plan ordinaire : le joueur peut le modifier, et il doit toujours réunir les composants, passer le banc et fabriquer la carte.

Les dessins sont dans `sim.audio.example`. Leurs équations et leurs mesures sont dans `16-MODULES-AUDIO.md`.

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

Le banc de test existant mesure les plans de technologie Audio comme il mesure les portes (D130). Le moteur est dans le paquetage `sim.audio.bench` (point d'entrée `AudioBench.test`).

### Dans le jeu

Un plan Audio passé au banc suit le chemin des portes : validation, composants dans l'inventaire (non consommés), calcul sur le fil du banc. Un module accepté donne une **fiche d'invention** (data component `audio_invention`) et ouvre ses mesures avec leurs courbes ; un refus dit quoi corriger. La fiche porte aussi le schéma et se suffit : aucun module n'est « appris », elle servira à le fabriquer à l'étape 4. En main, son infobulle résume le module, et un clic droit rouvre l'écran.

### Le montage d'essai

Le banc monte la vraie carte du joueur sur les rails ±12 V, telle que le monde la calculerait :

```
générateur ──[ 1 kΩ ]──► jack ──► circuit du joueur ──► jack ──[ 100 kΩ ]──► masse
bus 0 / 5 V ──[ 50 Ω ]──► étiquettes d'entrée (convertisseur seulement)
```

Les bits passent par **50 Ω** et non 1 kΩ : c'est la sortie de tous les appareils logiques du mod.

Il faut un seul jack de sortie, et au plus un jack d'entrée par sorte de signal. Le convertisseur est le seul à prendre un bus : 8 ou 16 étiquettes d'entrée, triées par leur nom (D2 avant D10), la première étant le bit de poids faible. Les étiquettes de sortie ne comptent pas. Les potentiomètres restent à la position dessinée.

### Ce que le banc exige

| Module | Entrées | Sortie | La fonction est remplie si |
| --- | --- | --- | --- |
| Oscillateur | rien, ou une hauteur | audio | il oscille de lui-même, à plus de 100 mV crête ; avec une hauteur, la note monte avec la tension, sur une octave au moins, quelque part entre −5 et +5 V |
| Filtre | audio, et une hauteur ou une commande si la coupure se règle | audio | il atténue d'au moins 12 dB une partie de la bande de 20 Hz à 20 kHz ; avec une commande, sa coupure se déplace d'une octave au moins |
| Ampli commandé | audio et commande | audio | la commande change le gain d'au moins 20 dB, à toutes les fréquences |
| Enveloppe | porte | commande | la sortie monte d'au moins 1 V quand la porte s'ouvre, puis revient au repos : il reste moins de 10 % de la montée, 60 s au plus après la fermeture |
| Convertisseur | bus de 8 ou 16 bits | hauteur ou commande | chaque bit fait monter la sortie d'au moins 1 µV, et chacun plus que le précédent |
| Percussion (D157) | porte ; une commande (l'**accent**) et une hauteur au choix | audio | elle se tait porte fermée ; quand la porte s'ouvre, le coup dépasse 100 mV crête, puis s'éteint **pendant que la porte reste ouverte** |

**Filtre ou ampli ?** Ils ont les mêmes jacks, donc la mesure tranche. Le banc cherche deux réglages de même gain dans leur bande passante (à 6 dB près) dont les coupures sont éloignées d'une octave : s'il en trouve, c'est un filtre. Sinon, si le gain change de 20 dB à toutes les fréquences, c'est un ampli commandé. La règle des 20 dB ne suffit pas seule : un filtre qu'on ferme jusque sous 20 Hz perd lui aussi 20 dB partout. Reste le filtre dont le gain suit la coupure, par exemple un MOSFET en parallèle du condensateur : aucun réglage n'y a le même gain qu'un autre. En dernier, donc, si la coupure des réglages audibles se déplace d'une octave, c'est un filtre.

Un défaut est mesuré, jamais refusé (D127). Le banc ne refuse que dans ces cas :

| Refus | Raisons (`AudioReport.Reason`) |
| --- | --- |
| Schéma | `NOT_AUDIO`, `NO_GROUND`, `SHORT_CIRCUIT`, `TOO_LARGE`, `TUBE` |
| Jacks | `NO_OUTPUT`, `SEVERAL_OUTPUTS`, `DUPLICATE_INPUT`, `BUS_WIDTH`, `UNKNOWN_JACKS` |
| Calcul | `FLOATING_PART`, `BAD_SCALE`, `NOT_CONVERGED`, `TRIAL_TOO_LONG`, `COMPONENT_BURNT`, `OSCILLATES` |
| Oscillateur | `NO_OSCILLATION`, `TOO_QUIET`, `TOO_SLOW`, `PITCH_RANGE`, `PITCH_FALLS` |
| Filtre, ampli | `SILENT` (jamais plus de −60 dB), `NOT_A_FILTER`, `COMMAND_WITHOUT_EFFECT`, `COMMAND_TOO_WEAK` |
| Enveloppe | `NO_RISE`, `NEVER_RETURNS` |
| Convertisseur | `BIT_WITHOUT_EFFECT` (moins de 1 µV), `BIT_FALLS` (il fait descendre la sortie), `BIT_ORDER` |
| Percussion | `HIT_TOO_QUIET`, `NEVER_FADES` (après 1 s, le son baisse de moins de 3 dB par seconde) |

`FLOATING_PART` est prévu mais n'arrive pas : sur une carte, 1 GΩ d'isolement relie chaque nœud à la masse. Un oscillateur muet à 0 V est essayé à d'autres hauteurs (+2, −2, +4, −4 V) avant d'être refusé.

Chaque refus porte les valeurs utiles au joueur : la mesure et le seuil, ou le repère du composant. Un composant grille selon les règles du monde (D38) : tout de suite s'il dépasse sa tension, à la longue s'il chauffe trop. L'essai est plus court qu'un échauffement : le banc prolonge donc sa charge de 100 s.

### Ce que le banc mesure

| Module | Mesures (`AudioModule`) |
| --- | --- |
| Oscillateur | une note par volt de −5 à +5 V : fréquence, amplitude, composante continue ; plage en octaves ; justesse (écart au 1 V/octave en centièmes de demi-ton, les *cents*) ; une période en 256 échantillons |
| Filtre | genre (passe-bas, passe-haut, passe-bande, coupe-bande) ; pour chaque commande, gain à 31 fréquences, coupure à −3 dB, pente, résonance ; 8 harmoniques, niveau et phase |
| Ampli commandé | gain à 1 kHz et tension de repos pour chaque commande, loi linéaire ou exponentielle, réponse en fréquence, fuite quand il est fermé, 8 harmoniques, niveau et phase |
| Enveloppe | repos, sommet, maintien ; attaque, déclin, relâchement ; trois courbes en 32 points au plus : porte ouverte, porte fermée au maintien, porte fermée au sommet |
| Convertisseur | tension à 0, poids de chaque bit, pleine échelle, erreurs INL et DNL, temps d'établissement |
| Percussion | repos ; jusqu'à 16 coups, chacun à un accent et une hauteur, en 1 024 points au plus, avec la fréquence et l'amortissement de sa fin. La fiche en tire la note de départ, la note finale, la durée (−20 dB), l'amplitude et l'effet des deux entrées |

Tous donnent aussi la puissance prise aux rails. Quelques définitions :

- **Commandes essayées** : 11, de 0 à 5 V par demi-volt, ou de −5 à +5 V par volt pour une hauteur. Celles où le filtre siffle tout seul sont sautées. Après trois sifflements de suite sans un réglage audible, le banc essaie tout de suite l'autre bout de la commande et le milieu du reste : s'ils sifflent aussi, il refuse (`OSCILLATES`) ; sinon il mesure toutes les commandes.
- **Durées d'une enveloppe** : temps de réponse à 5 %, soit 3·R·C pour une charge RC.
- **Coupure** : cherchée de 5 Hz à 80 kHz. Une valeur au bord veut dire « au-delà ».
- **Bande passante d'un passe-bas** : le premier palier de sa réponse en montant depuis 20 Hz, c'est-à-dire au moins 1,33 octave à 0,5 dB près. Sans palier, la coupure est très grave : on prend alors le gain en continu, car à 20 Hz on lirait la bosse de la résonance. Si le continu est bloqué par un condensateur de liaison, on prend le bas de la bande.
- **Distorsion** : sinus de ±5 V, dans la bande passante, à la commande qui ouvre le plus le module. Il monte en huit périodes : appliqué d'un coup, il réveillerait la résonance, qui passerait pour de la distorsion.
- **Phase d'un harmonique** : au rang 1, celle de la sortie par rapport au sinus d'entrée (180° si le module inverse) ; au rang k, ψ_k = arg(Y_k) − k·arg(Y_1), qui ne dépend pas de l'instant de départ.
- **Loi d'un ampli** : les réglages sous −60 dB ne comptent pas. Un ampli à seuil, fermé sur le premier volt, reste linéaire.
- **Moyenne d'un oscillateur** : celle du son établi, une fois les condensateurs de liaison chargés.
- **Porte fermée au sommet** : une seconde note, coupée au sommet de l'attaque. Avec un maintien faible ou nul, la fin d'une longue note ne montre pas le relâchement. Sans déclin (sommet et maintien à 1 mV près), la courbe du maintien est reprise sans autre essai.
- **INL et DNL** : un bus de 16 bits a 65 536 codes. Le banc mesure chaque bit seul et 16 codes répartis, puis calcule le pire cas en additionnant les bits.

### Comment il mesure

**Réponse en fréquence.** Un seul calcul suffit : on applique un petit échelon à l'entrée, et H(jω) est la transformée de Fourier de la dérivée de la sortie, rapportée à la hauteur de l'échelon. La courbe du solveur est faite de segments de droite, dont la transformée est exacte :

```
H(jω) = (1/ΔV) · ∫ (dv_s/dt) · e^(−jωt) dt
      = Σ (Δv_k / ΔV) · sinc(ω·Δt_k / 2) · e^(−jω·t_k)          t_k = milieu du segment k
```

L'échelon vaut **10 mV**, 1/500 du niveau normal : un étage prévu pour ±5 V reste linéaire. Le solveur est réglé mille fois plus fin que celui des cartes, car un condensateur chargé à 12 V n'est sinon suivi qu'à 24 mV près.

**Résonance.** À Q = 300, un filtre sonne pendant 900 périodes : les calculer toutes coûterait trop cher, et le banc le prendrait pour un siffleur. Dès qu'il ne reste qu'un sinus amorti, mesuré dans trois fenêtres de suite, le banc s'arrête à l'instant T et ajoute la fin de la transformée, connue exactement :

```
dv/dt = Re( S·e^(p·(t − T)) )        p = −α + jβ        Q = β / 2α

∫ de T à l'infini de (dv/dt)·e^(−jω(t−T)) dt = ½·[ S/(jω − p) + S̄/(jω − p̄) ]
```

Les trois fenêtres doivent donner le même amortissement à 1 % près, et le sinus tout expliquer à 10 µV près (un millième de l'échelon). À la limite des 20 000 pas, le banc compare l'amplitude à mi-parcours et à la fin : `OSCILLATES` seulement si elle ne baisse pas.

**Oscillateur.** Le condensateur d'une carte neuve porte 1 mV, ce qui suffit d'ordinaire au démarrage. Si tout se fige, le banc secoue les condensateurs de 50 mV, une seule fois, puis attend de nouveau. En dessous, la méthode de calcul amortirait l'oscillation naissante. La fréquence est la moyenne d'au moins quatre périodes, entre passages interpolés à mi-hauteur. À la fin de l'attente (240 s simulées, 100 000 pas), une amplitude qui grandit encore donne `TOO_SLOW`, une amplitude qui baisse `NO_OSCILLATION`. La note la plus grave est à 0,033 Hz environ.

**Période.** Des montées régulières ne suffisent pas : deux impulsions de largeurs différentes en donnent aussi, deux fois par période. Le banc compare donc la courbe à elle-même, une période plus tôt. Au-delà de 1/1000 de la hauteur (−60 dB) d'écart moyen, il essaie deux, trois, puis quatre montées par période. Le bruit du calcul est 50 fois plus petit. Deux oscillateurs désaccordés ne se répètent jamais : le son est gardé tel quel après un cinquième de l'attente.

**Percussion.** La carte se pose, porte fermée. La porte passe alors à 5 V **et y reste** : le front descendant n'est pas essayé. Un son qui dure autant que la porte est donc refusé ; un condensateur en série avec l'entrée (un dérivateur) le transforme en coup. Une **tension continue** qui reste en sortie n'est pas un son : si elle dépasse 2 % de la crête, un passe-haut de 10 Hz la retire de la courbe, comme un condensateur de liaison. Un simple fil donne donc un choc bref, ce qu'on entend en branchant une porte sur un haut-parleur. L'écoute s'arrête à −40 dB, ou dès qu'il ne reste qu'un sinus amorti, ou au bout de 1 s. La suite est calculée : le dernier cycle, de période P, se répète en s'affaiblissant, ce qui garde le timbre d'un étage qui déforme.

```
v(t + n·P) = ρⁿ · v(t)          ρ = e^(−α·P)          α mesuré sur la fin de l'écoute
```

Le banc commence par l'accent de 5 V, celui de 0 V, puis les hauteurs +5 et −5 V. Il ajoute ensuite des réglages un par un, là où l'écart entre deux coups voisins est le plus grand (en octaves), jusqu'à 16 coups, 12 288 points ou le plafond de travail. Une entrée sans effet est acceptée : elle ne garde qu'une valeur. Un réglage où le module siffle ou ne s'éteint pas est laissé de côté. La fiche garde un point sur cinq environ, à 0,2 % près si la place suffit ; une courbe du troisième degré relie les points.

**Condensateur de liaison.** Avec 10 µF vers les 100 kΩ du jack, la moyenne met plusieurs secondes à s'annuler, des milliers de périodes. Le banc retire cette dérive exponentielle de la courbe avant de lire la note, la crête et la forme. Il amène ensuite le condensateur à sa tension finale par quelques sauts (méthode de la sécante), et c'est le circuit qui vérifie : la moyenne ne doit plus bouger. Si les sauts échouent, le son est pris tel quel, sans la dérive déjà mesurée.

### Précision et coût mesurés

| Mesure | Comparée à | Écart |
| --- | --- | --- |
| Réponse d'un RC, 20 Hz à 20 kHz | formule | moins de 0,005 dB |
| Réponse d'un Sallen-Key, jusqu'à −44 dB | formule, AOP parfait | moins de 0,03 dB, dont 0,014 dû au calcul |
| Prolongement d'une résonance, Q = 300 | formule, courbe exacte | moins de 0,01 dB |
| R-L-C à 1 kHz, Q = 50 à 1000 | formule, 0,021 Ω de sortie d'AOP compris | moins de 0,01 dB |
| Distorsion d'un R-L-C (linéaire), Q = 20 et 1000 | zéro | 0,0015 % et 0,008 % |
| VCF à quatre étages d'OTA, crête jusqu'à 220 | gain de boucle calculé | 0,1 % |
| Moyenne derrière 10 µF, signal décentré de 8,6 V | zéro | 0,01 V |
| Fréquence d'un oscillateur | même calcul, 10 à 100 fois plus fin | 0,03 cent au plus |
| Oscillateur 1 V/octave, de −5 à +3 V | LTspice (`ab1-exponential-oscillator.asc`) | 0,5 % au plus |
| Le même à +5 V, 7,8 kHz | LTspice | 1,2 % |
| Percussion, circuit bouchon R-L-C à 159 Hz | formule | 1 % de la crête, fin calculée comprise |
| Note finale de la grosse caisse (`16` §9), trois accords | formule | 0,6 % au plus |

L'écart à +5 V vient du comparateur : dans LTspice, l'AOP met environ 2 µs de plus à sortir de saturation, sur une période de 128 µs. En dessous, c'est la tension de butée qui diffère. Dans ce circuit, le G_min de 1 nS du MOSFET, en parallèle du condensateur, fait baisser de 70 cents la note la plus grave ; LTspice donne la même chose avec 1 GΩ à cet endroit.

| Module | Nœuds | Pas | Durée |
| --- | --- | --- | --- |
| Oscillateur à un AOP | 8 | 2 800 | 0,04 s |
| Oscillateur 1 V/octave | 19 | 36 000 | 1,2 s |
| Le même, derrière 10 µF | 20 | 45 000 | 1,6 s |
| Le même, avec quatre étages de filtre | 35 | 102 000 | 6,2 s |
| Filtre commandé par un MOSFET | 13 | 14 000 | 0,3 s |
| Filtre R-L-C, Q = 300 | 12 | 19 000 | 0,3 s |
| VCF à quatre étages d'OTA, sans résonance | 36 | 17 000 | 1,0 s |
| Le même, presque à l'oscillation (k = 4) | 36 | 87 000 | 6,2 s |
| Ampli à paire différentielle | 22 | 7 700 | 0,24 s |
| Enveloppe sans déclin | 10 | 1 600 | 0,02 s |
| Enveloppe avec déclin, dont la note coupée au sommet | 13 | 4 800 | 0,07 s |
| Convertisseur 16 bits | 38 | 5 000 | 0,13 s |
| Percussion à un AOP, sans accent ni hauteur : 1 coup | 9 | 1 100 | 0,02 s |
| Grosse caisse, l'accent agit seul : 8 coups | 45 | 34 000 | 4,2 s |
| La même, l'accent et la hauteur agissent : 12 coups | 45 | 62 000 | 7,9 s |

**Plafond de travail.** Compter les pas ne suffit pas : un pas coûte de 10 à 400 µs selon le circuit. Le banc compte donc chaque itération de Newton à son prix, et s'arrête à **8,5·10⁹** (`TRIAL_TOO_LONG`) :

```
itération = 700 + 110·n + 0,06·n³ + Σ composants          n : lignes de la matrice
composants : 20 pour une résistance, 130 pour un transistor, 250 pour un régulateur, 450 pour un OTA, 500 pour un AOP
```

L'unité est la nanoseconde de la machine de développement (Core i5-14400F). Ce n'est pas une horloge : le même schéma donne le même verdict partout. Sur cette machine, un essai seul dure **9,5 s au pire**, mesuré sur 8 000 circuits tirés au hasard et sur des schémas faits pour être lents. Le pire du relecteur, un siffleur complété à 256 composants, passe de 88 s à 3 s. Une machine chargée ou plus lente met plus longtemps, pour le même résultat. L'essai s'arrête aussi en moins d'une milliseconde quand son fil est interrompu.

Le premier coup d'une percussion à une entrée réglable se mesure à 3 fois la tolérance normale du solveur, à 6 fois avec deux. Son prix donne celui des autres. Si 8 coups (une entrée) ou 12 (deux) tiennent dans la moitié du budget à une tolérance plus fine, le banc le refait et la garde. À 6 fois la normale, une note se décale de 2 à 9 cents.

**Limites connues.** Un oscillateur suivi de six étages de filtre (43 nœuds), ou un VCF de 42 nœuds réglé à la limite de l'oscillation, atteint le plafond. Deux résonances très pointues de même durée sont prolongées comme une seule. Deux oscillateurs désaccordés derrière un gros condensateur de liaison gardent une moyenne qui dérive.

## 7. Le moteur rapide (étape 3)

Paquetage `sim.audio.engine`, en Java pur. Il rejoue en direct ce que le banc a mesuré (§6), à **48 kHz**, sans simuler le circuit. Il ne tourne que sur le client (D121).

### Découpage

```
AudioModule (mesures) ──► VoiceFactory ──► ModuleVoice ──► AudioPatch (modules + cordons) ──► blocs de 48 kHz
```

- `ModuleVoice` : un module qui joue. `process(double[][] inputs, double[] output, int count)` calcule un bloc. Un jack débranché vaut 0 V. Rien n'est alloué pendant le calcul.
- `AudioPatch` : les modules et les cordons, rangés pour qu'un module passe après ceux qui l'alimentent. Un cordon qui ferme une boucle porte le signal en retard.
- **Bloc de 32 échantillons** au plus, soit 0,67 ms. Le cordon retardé l'est d'exactement 32 échantillons, quelle que soit la taille des blocs demandés.
- `setInput` fait sauter une entrée sans cordon : porte, clavier. `glideInput` la fait rejoindre sa cible en premier ordre, de constante 5 ms : c'est pour un bouton qu'on tourne pendant que le son joue.
- Construire une voix (tables, ajustement des filtres) coûte quelques millisecondes et peut se faire sur un autre fil. Une voix construite ne change plus que par ses entrées.
- Toute sortie est finie et bornée à ±12 V. Une entrée non finie compte pour 0 V.

**Boutons, mesuré** : une commande tournée de bout en bout en 1 s, à 60 réglages par seconde ; crête de ce qui s'ajoute au-dessus de 2 kHz à un son de 220 Hz.

| Module | `setInput` | `glideInput` |
| --- | --- | --- |
| VCA à OTA | 37 mV | 1,1 mV |
| VCF à OTA | 12 mV | 0,7 mV |
| VCF à OTA résonant | 2,7 mV | 0,3 mV |

### Oscillateur

**Hauteur.** Le banc donne une note par volt. On interpole log₂(f) entre les notes par une cubique monotone, ce qui garde les défauts de justesse. En dehors des notes mesurées, la fréquence reste à la dernière. La hauteur est lue à chaque échantillon : un autre oscillateur peut la moduler. Amplitude et composante continue suivent la même interpolation. Dans une fiche modifiée à la main, une note à moins de 1 mV de la précédente est ignorée.

**Forme d'onde sans repliement.** Un créneau contient des harmoniques sans fin ; ceux au-delà de 24 kHz se replieraient en sifflements. Ils sont donc retirés avant, par des tables :

1. Les 256 moyennes d'une période donnent les harmoniques 1 à 127, corrigés du lissage de la moyenne : c_k / sinc(π·k/256).
2. Pour les notes graves, 127 harmoniques ne suffisent pas (65 Hz × 127 = 8,3 kHz). Les **sauts** de la forme (créneau, dent de scie) sont donc repérés, avec leur place exacte dans leur case, et retirés avant la transformée. Leurs harmoniques sont connus par la formule, jusqu'au rang voulu :

   ```
   saut de hauteur h à la phase φ_j :   c_k = h · e^(−j2πkφ_j) / (j·2π·k)
   ```

3. Deux tables par octave. Celle qui sert jusqu'à la fréquence f_max contient les harmoniques tels que k·f_max < 28 kHz : ce qui dépasse 24 kHz se replie entre 20 et 24 kHz, où l'oreille n'entend rien, et la bande audible reste complète. Le dernier quart de chaque demi-octave est un fondu vers la table suivante.
4. **Lecture** par interpolation de Lagrange à 4 points, sur des tables de 16 points par période de leur dernier harmonique.
5. **Aux deux bouts.** Sous 20 Hz (LFO), pas de table : les sauts sont écrits par leur formule et lissés sur 4 échantillons (polyBLEP cubique), avec un fondu entre les deux méthodes de 16 à 20 Hz. Au-delà de 20 kHz, la note s'éteint en fondu jusqu'à 23 kHz.

**Mesuré** : 0,0004 cent aux notes du banc, 2,2 cents au pire entre deux notes (à −4,5 V), harmoniques à 0,01 dB (0,32 dB pour une impulsion à 10 % à 30 Hz). Le repliement d'une dent de scie reste sous −100 dB de 27,7 Hz à 19,9 kHz, et à −87 dB à 15,9 Hz. Une impulsion est rendue à toutes les phases à partir de 0,8 % de la période. Un oscillateur coûte 0,10 à 0,15 % d'un cœur ; ses tables d'onde prennent 266 ko et 5 ms à construire.

**Limites** : les cassures (la pointe d'un triangle) n'ont pas d'harmoniques au-delà du rang 127 ; un saut de moins de 8 % de la crête à crête, ou étalé sur plus de 1,2 case, n'est pas retiré.

### Filtre

Le banc a mesuré le gain à 31 fréquences, pour 11 commandes au plus. À la construction, on ajuste une fois pour toutes un petit filtre sur ces points :

```
H(s) = G · [liaison : s / (s + ω_h)]  ·  Π cellules du premier ou du second ordre (f_i, Q_i), selon le genre
```

- **Le plus simple qui suffit.** On essaie les ordres 1 à 4, avec ou sans liaison, et on s'arrête à 0,2 dB d'écart. Si aucun ne suffit, on ajoute des zéros : plateau, coupe-bande, passe-bas qui remonte.
- **Ce qui compte.** Un écart pèse dix fois moins tous les 10 dB sous −40 dB. Un gain de −120 dB est un plafond, pas une mesure : le modèle peut passer dessous. Le sommet d'une résonance étroite, qui tombe entre deux fréquences, vient de la résonance lue par le banc.
- **Temps borné.** L'ajustement s'arrête après 50 000 évaluations du modèle, toutes commandes comprises, et garde la meilleure solution trouvée. C'est un compte et non une durée : le résultat est le même sur toutes les machines. Les filtres réels en demandent 20 000 au plus ; la pire fiche forgée se construit en 83 ms au lieu de 157.
- **Sans saut.** L'ajustement part de la solution de la commande voisine. Un léger rappel tient les réglages qui ne se voient pas : une coupure sous 20 Hz ne se distingue pas d'un gain plus faible.
- **Entre deux commandes**, log Q_i et G en décibels suivent une droite. Pour f_i, la droite est en octaves (convertisseur exponentiel) ou en hertz (conductance d'un MOSFET). On devine chaque commande d'après ses deux voisines, des deux façons, et la plus proche de la mesure gagne.
- **En temps discret** : cellules à variables d'état et intégrateurs trapézoïdaux (TPT), à 96 kHz. Sans entrée, leur énergie ne peut que baisser, même si la commande change à chaque échantillon : elles sont toujours stables.
- **Bord de bande.** À 96 kHz, un intégrateur trapézoïdal enlève encore 1,4 dB à 20 kHz par pôle passe-bas grave. On le corrige en traduisant le modèle, sans calcul de plus pendant le jeu : avec x = π·f/F et Ω = tan x, x² ≈ Ω² / (1 + β·Ω²).

### Distorsion

Le banc donne le niveau et la phase des harmoniques h_1 à h_8 d'un sinus de ±5 V. Or T_k(cos θ) = cos kθ, où T_k est le polynôme de Tchebychev de rang k. Une courbe sans mémoire qui a ces harmoniques est donc :

```
f(x) = Σ c_k · T_k(x)          x = v / 5 V          (moins f(0) : le silence reste le silence)
```

L'étage est placé avant le filtre ou le gain, comme l'entrée d'un OTA. Le banc mesure après le filtre, d'où trois corrections, avec f_t la fréquence d'essai et φ_k la phase du modèle ajusté à k·f_t :

- **Le niveau** : |c_k| = |h_k| · |H(f_t)| / |H(k·f_t)|. Le filtre a un gain de 1 à f_t et à la commande d'essai, donc la courbe sort directement des volts.
- **Le signe** : un étage sans mémoire donne ψ_k = φ_k − k·φ_1, à 0 ou π près. D'où

  ```
  signe de c_1 = signe de cos(ψ_1 − φ_1) = s          (−1 si le module inverse)
  signe de c_k = signe de cos(ψ_k − φ_k + k·φ_1) · s^k
  ```

  Un module qui inverse retourne donc les rangs impairs, pas les rangs pairs. Un cosinus sous 0,3 trahit une distorsion née ailleurs, par exemple dans la boucle du filtre. Un rang impair prend alors le signe qui rapproche la pente en 0 du gain à petit niveau ; un rang pair garde celui du cosinus.
- **Le petit niveau** : la pente f'(0) doit être le gain mesuré avec l'échelon de 10 mV. Huit rangs n'y suffisent pas si la courbe a un coin ; le rang 9, que le banc ne mesure pas, reçoit la différence, jusqu'à −20 dB.

Si la courbe ainsi corrigée sortait des rails sous ±5 V, ou s'écartait trop du petit niveau, la distorsion naît après le filtre : la correction du filtre est alors réduite de moitié, puis abandonnée.

**Au-delà de ±5 V**, un polynôme s'envole. La courbe part du bord avec la même valeur et la même pente, puis suit une droite, de la pente moyenne entre 4 et 5 V, et s'arrondit entre 11 V et les rails. Un étage sans défaut reste ainsi droit jusqu'à la butée.

**Cadence.** L'étage passe à **192 kHz**. À 96 kHz, le rang 6 d'un sinus de 15 kHz (90 kHz) reviendrait à 6 kHz. Un étage sans défaut reste à 96 kHz.

### Changer de cadence

Filtre demi-bande elliptique à deux branches passe-tout (`HalfBand`), comparé à un filtre à réponse finie (FIR) sur un aller-retour 48 → 96 → 48 kHz :

| Filtre | Réjection | Ondulation à 20 kHz | Retard | Un bloc de 32 |
| --- | --- | --- | --- | --- |
| Passe-tout, 6 coefficients (retenu) | 96 dB | 10⁻⁹ dB | 0,06 ms | 0,38 µs |
| FIR, 79 coefficients | 100 dB | 10⁻⁴ dB | 0,81 ms | 0,63 µs |

Le retard décide : un son filtré se mélange souvent au son d'origine, et 0,81 ms y creuserait un peigne dès 600 Hz. Un module que le son traverse retarde donc de 0,06 ms, ou 0,07 ms s'il déforme.

### Ampli commandé, enveloppe, convertisseur

- **Ampli** : gain interpolé selon la commande, en volts si la loi est linéaire, en décibels si elle est exponentielle (plancher à −120 dB). La tension de repos suit aussi : une commande qui s'entend s'entendra.

  ```
  son ──► courbe de distorsion ──► × g(commande)/g_o ──► réponse en fréquence ──► + repos(commande) ──► sortie
  ```

  g_o est le gain à 1 kHz de la commande la plus ouverte, celle où le banc a relevé la réponse et la distorsion. La commande monte à 96 kHz par les mêmes filtres que le son (§ changer de cadence) : elle arrive au multiplieur à la même heure que lui, sans marches ni images. La loi et le repos sont lus ensuite. Lue à 48 kHz, une loi exponentielle modulée à 5 kHz se repliait à −32 dB ; elle est maintenant à −112 dB ou mieux.
- **Enveloppe** : elle suit les trois courbes mesurées. Si la porte s'ouvre pendant un relâchement, elle reprend la courbe d'attaque là où elle a la même tension. Si la porte se ferme au maintien (à 3 % près de l'écart entre sommet et maintien), elle suit la fermeture d'une longue note ; ailleurs, dans la montée ou le déclin, celle de la note coupée au sommet, là où elle a la même tension. C'est exact si toute la mémoire du circuit tient dans un condensateur, même derrière des diodes.
- **Percussion** : un front montant de la porte lit l'accent et la hauteur, puis joue le coup mesuré à ce réglage. Entre deux réglages mesurés, on mélange les coups voisins (quatre au plus) **cycle par cycle** : à la même date, deux notes différentes battraient. Le cycle n dure la moyenne géométrique des deux, et chaque coup y est lu à la même place.

  ```
  D = D_A^(1−w) · D_B^w          v = (1 − w)·v_A(x) + w·v_B(x)          x : place dans le cycle, de 0 à 1
  ```

  Un nouveau coup efface le précédent en 5 ms. Hors des réglages mesurés, le plus proche compte seul.
- **Convertisseur** : V = V_0 + Σ bits, puis un premier ordre qui respecte le temps d'établissement t_s : après un saut de pleine échelle sur n bits, il reste moins d'un demi-pas avec τ = t_s / ln(2·(2ⁿ − 1)).

**Mesuré** : les courbes d'enveloppe sont suivies à 10⁻¹² V près et les notes courtes à 0,14 % de la formule RC ; 2 enveloppes et 1 convertisseur coûtent moins de 0,1 % d'un cœur.

**Notes courtes, comparées au solveur** (porte de 5, 20 ou 190 ms, écart le plus grand après la fermeture) :

| Enveloppe | Écart |
| --- | --- |
| Attaque-relâchement | 5 mV |
| ADSR, maintien moyen, de 6 %, de 3 % ou nul | 10 mV |
| Attaque-déclin, le déclin ne dépend pas de la porte | 8 mV |
| Attaque-déclin, le déclin dépend de la porte | 31 mV |

**Grosse caisse de `16` §9, comparée au solveur** (niveau et note) :

| Réglage | Écart |
| --- | --- |
| Mesuré par le banc, première seconde | 0,1 dB et 1 Hz |
| Le même, fin calculée | trop forte de 2 dB au plus à 1,4 s et de 5 dB à 1,9 s si l'accent agit seul, de 3,3 et 7,7 dB si la hauteur agit aussi |
| Entre deux accents mesurés, l'accent agit seul | 0,1 dB et 4 Hz |
| Le même quand la hauteur agit aussi : 3 accents mesurés seulement | 1,5 dB ; jusqu'à 16 Hz pendant les 50 premières ms |
| Hauteur de 2 V, entre deux mesures | 0,1 dB et 2 Hz |
| Hauteur de 1 V, là où la note saute d'un coup | 0,6 dB ; 91 Hz au lieu de 104 |

Une voix de percussion coûte 0,3 % d'un cœur au plus et se construit en 0,3 ms.

**Ampli, mesuré** (paire différentielle et VCA à OTA, mêmes résultats sauf mention) :

| Vérification | Écart |
| --- | --- |
| Gain aux commandes mesurées | 0,000 dB |
| Gain entre deux commandes, comparé au solveur | 0,009 dB au plus |
| Réponse en fréquence, 20 Hz à 20 kHz | 0,001 dB |
| Harmoniques à ±5 V | 0,000 dB (distorsion de 1,6 et 1,1 %) |
| Fuite, commande fermée | −91,7 dB (fiche −91,3) et −75,2 dB (fiche −74,9) |
| Bandes latérales, commande jusqu'à 13 kHz | 0,000 dB de la théorie |
| Repliement, son de 19 kHz modulé à 13 kHz | −108 dB |
| Repliement, loi de 20 dB/V modulée à 5 kHz | −112 dB |
| Coût | 0,5 % d'un cœur avec distorsion, 0,4 % sans |

### Ce qui est perdu

Le modèle rapide ne garde pas tout : la distorsion est mesurée à une seule fréquence et un seul niveau, deux modules ne se chargent pas l'un l'autre, et une enveloppe oublie l'histoire de ses condensateurs. Pour un filtre ou un ampli :

- **La tension continue** de sortie d'un filtre n'est pas mesurée.
- **Une distorsion née dans la boucle du filtre** n'est pas bien placée. Le VCF résonant, poussé à son sommet, est trop fort de 0,9 dB à ±5 V et de 2,8 dB à ±10 V. Un VCF à variable d'état lu en passe-bande est juste à 0,7 dB près sur le fondamental à son sommet, mais le vrai se désaccorde quand on le pousse : 24° d'écart de phase à ±2,5 V, 61° à ±10 V, et jusqu'à −6,5 dB à côté du sommet. Avec une entrée de 33 kΩ, qui le met en butée à ±5 V, il est trop faible de 5 dB à petit niveau.
- **Une distorsion qui dépend de la commande** : elle n'est mesurée qu'à la plus ouverte. Un passe-haut à NMOS, à mi-course, est trop faible de 0,6 dB à ±2,5 V et de 4 dB à ±5 V, et son rang 2 manque de 20 dB ou plus.
- **Un étage poussé plus de cinq fois** au-delà de sa plage (un créneau) est trop faible à petit niveau : 1 dB à six fois, 5 dB à dix fois, 24 dB à cent fois. Huit harmoniques ne décrivent pas une marche.
- **Une sortie de forte impédance** se charge dans le module suivant, ce que le banc ne voit pas : un RC de 10 kΩ relié à une entrée de 10 kΩ est rejoué 5,9 dB trop fort.
- **Un saut brusque de commande** d'un ampli dépasse de 2 % pendant 0,7 ms au plus. Le filtre qui monte la commande à 96 kHz dépasserait de 11 %, ce qu'une loi exponentielle de 80 dB changerait en 12 dB : la commande est donc bornée par les extrêmes de ses 33 à 48 derniers échantillons d'entrée. Avec cette loi, il reste 2 dB.
- **Au-delà de ±5 V**, un écrêtage franc se replie : dans le filtre à NMOS, −43 dB pour un sinus de 15 kHz à ±10 V, −69 dB à 5 kHz.

Pour un oscillateur ou une enveloppe :

- **Une dent de scie à front lent** : la forme est mesurée à une seule hauteur, et son front s'étire avec la période. Quand la remise à zéro dure un temps fixe, les rangs 5 à 8 sont trop forts de 5,9 dB à 3,6 kHz.
- **Une enveloppe à deux condensateurs** a deux mémoires, la voix une seule. Pour des notes répétées, l'ADSR de `16-MODULES-AUDIO.md` monte jusqu'à 1,85 V trop haut 10 ms après la fermeture, et encore 0,75 V après 1 s : le condensateur du déclin ne s'est pas encore vidé, et la voix l'ignore. Une porte reliée par un condensateur seul, dont la sortie saute sous 0 V à la fermeture, reste fausse de 0,2 à 5 V pour une note de moins de 0,5 s.

Pour une percussion :

- **La porte ne sert qu'à déclencher** : la refermer ne coupe pas le son, et un circuit qui sonne aussi au front descendant n'y répond pas dans le rack.
- **L'accent et la hauteur sont lus au front** : les faire bouger pendant le coup ne change rien.
- **Chaque coup part du repos**, même si le précédent sonne encore. Dans le circuit, les deux s'ajoutent.
- **Un front dans les 5 ms** qui suivent un coup est perdu.
- **Une note qui saute** entre deux réglages mesurés est rejouée trop lentement (tableau plus haut). Sur la grosse caisse, le temps manque pour mesurer une hauteur négative : elle est jouée comme 0 V.
- **Un résonateur très peu amorti qui travaille à quelques millivolts** s'éteint trop vite, car le solveur ajoute son propre amortissement. Vérifié jusqu'à Q = 100 pour une crête interne de 6 mV : 1 % d'écart sur la durée. Une cloche de Q = 1 500 sonne 0,24 s au lieu de 0,73 s. Remède : donner plus de tension au résonateur.
- **Un long son métallique** (plusieurs notes aiguës sans rapport simple) ne tient pas dans 1 024 points : il est arrondi sans avertissement. Six carrés de 205 à 800 Hz qui durent 0,1 s gardent un écart à 9 dB seulement sous le son.
- **Un coup recentré** (sortie décalée porte ouverte) perd un peu d'attaque, surtout dans le grave : 1,2 dB à 100 Hz, 2,3 dB à 45 Hz, 3 dB à 30 Hz. Si le décalage est plus grand que l'oscillation, la fiche peut n'y voir qu'un choc, sans note. Remède : un condensateur de liaison avant la sortie.
- **Le repos dépend parfois du réglage précédent.** Dans la grosse caisse, C4 garde longtemps une part de sa charge derrière des jonctions bloquées, et le banc n'attend que l'immobilité de la sortie. Le coup le plus faible (accent 0 V, hauteur 1,25 V) est mesuré à 0,23 V de crête, contre 0,39 V en partant de la mise sous tension.

**Mémoire** : 431 ko par oscillateur (tables d'onde et de hauteur), 38 ko par filtre, 14 ko par ampli, 2 ko par enveloppe, soit environ 1 Mo pour un rack de 8 modules. Une percussion prend 413 ko pour les 12 coups de la grosse caisse.

L'écoute de l'éditeur (§5) reste le calcul exact.

### Critères

| Vérification | Limite |
| --- | --- |
| Fréquence d'une note, comparée au banc | 0,5 cent aux notes mesurées |
| Fréquence entre deux notes, comparée au solveur | 3 cents |
| Harmoniques d'un oscillateur sous 15 kHz, comparés à la mesure | 0,5 dB |
| Repliement d'une dent de scie, sous 20 kHz | −80 dB |
| Gain d'un filtre, là où il dépasse −40 dB | 1 dB |
| Harmoniques d'un ampli à ±5 V, comparés à la mesure | 0,5 dB |
| Fondamental derrière un filtre, à ±1, ±2,5 et ±10 V, comparé au solveur | 1 dB, et le bon sens |
| Note courte d'une enveloppe, comparée au solveur | 50 mV |
| Niveau d'une percussion entre deux accents, comparé au solveur | 1,5 dB |
| Coût d'une voix (2 oscillateurs, filtre, ampli, 2 enveloppes) | 1,1 % d'un cœur, mesuré |

**Filtre, mesuré** (écart le plus grand, jusqu'à 40 dB sous le maximum ; coût sur un cœur de i5-14400F) :

| Filtre | Modèle trouvé | Aux commandes mesurées | Entre deux commandes, comparé au solveur | Coût |
| --- | --- | --- | --- | --- |
| Sallen-Key fixe | passe-bas 2 | 0,03 dB | fixe | 0,17 % |
| NMOS et condensateur | passe-bas 1 | 0,03 dB | 0,08 dB | 0,35 % |
| VCF à OTA | passe-bas 2 | 0,03 dB | 0,04 dB | 0,23 % |
| VCF à OTA et JFET | second ordre avec zéros | 0,14 dB | 0,18 dB | 0,35 % |
| VCF à OTA résonant | passe-bas 2 | 0,06 dB | 0,11 dB | 0,24 % |
| Formules : passe-haut, passe-bande, coupe-bande, échelle, liaison | ordres 2 à 4 | 0,26 dB | non comparé | 0,35 à 0,42 % |

Les harmoniques à ±5 V sont redonnés à 0,01 dB près, et le repliement d'un sinus de 15 kHz à ±5 V reste sous −110 dB. Construire la voix prend 1 à 10 ms à chaud, 30 ms pour le VCF à JFET, et 200 ms au pire dans une JVM neuve.

**À d'autres niveaux que ±5 V, comparé au solveur** (fondamental, à ±1, ±2,5 et ±10 V) :

| Montage | Écart | Phase |
| --- | --- | --- |
| Écrêtage à diodes, puis passe-haut à 500 Hz, son de 1 kHz | −0,1, +0,1 et 0,0 dB | juste |
| VCF à variable d'état, sortie passe-bande, à son sommet | −0,1, 0,0 et −0,7 dB | 5°, 24° et 61° |
| Écrêtage d'un côté, puis passe-bas inverseur (à ±2,5, ±5 et ±10 V) | 0,0, 0,0 et +0,3 dB ; rang 2 à 0,2 dB | inversée, à 1° près |
| Le même devant le VCA à OTA (à ±2,5, ±5 et ±10 V) | 0,0, 0,0 et +0,7 dB ; rang 2 à 1 dB | inversée, à 1° près |

**Voix complète, mesurée** (convertisseur, 2 oscillateurs, VCF, VCA et 2 enveloppes, modules à OTA ; même cœur) : 1,1 % d'un cœur, rien d'alloué pendant le calcul, environ 10 ms pour construire les sept voix. Les notes sortent à 0,002 cent de l'oscillateur mesuré, et le silence entre deux notes est 75 dB ou plus sous la note. La sortie est la même d'une exécution à l'autre et quelle que soit la taille des blocs.

**Voix rapide contre calcul exact** : le même montage VCO → VCF → VCA en un seul circuit (60 nœuds, 0,25 s, environ 15 s de calcul), à 526 Hz. Le test automatique s'arrête à 0,065 s et trouve les mêmes écarts sur la fréquence et les rangs impairs.

| Grandeur | Écart |
| --- | --- |
| Fréquence | 0,05 cent |
| Harmoniques impairs, rangs 1 à 9 (de 0 à −54 dB) | 0,02 dB au plus |
| Harmoniques pairs (sous −84 dB) | 0,3 à 11 dB, inaudibles |
| Composante continue de la sortie | +1,6 mV au lieu de −9,4 mV |

Ce montage charge peu ses modules, qui ont tous un suiveur à AOP en sortie : un module à sortie de forte impédance s'écarterait davantage. La composante continue diffère car le banc ne mesure pas celle d'un filtre.

## 8. Le rack et le haut-parleur (étape 4)

### Du circuit au module

```
plan Audio ──► banc ──► fiche d'invention (mesures + schéma)
     └──► fabrication habituelle ──► carte assemblée (même schéma)

carte assemblée + fiche du même schéma + façade  ──►  module de rack   (la fiche est rendue)
```

Le module coûte donc ses vrais composants et son vrai circuit imprimé.

- **Même schéma** : la recette compare la technologie, les composants (repère, valeurs, position) et les fils. Le nom et les sondes ne comptent pas.
- **Façade** : un lingot du tag `siliciumcraft:rack_faceplates`. Il contient le fer et l'aluminium, celui du four à arc ou d'un autre mod.

### Le rack

Bloc de 8 emplacements, une charge du réseau d'énergie.

- **Poser un module** : clic droit sur un emplacement libre, module en main. **Le retirer** : accroupi, main principale vide.
- **Ouvrir la façade** : clic droit.
- **Alimentation** : un seul convertisseur ±12 V pour tout le rack (§3). Les modules se partagent 500 mA par rail, soit 12 W : au-delà, le rack se tait et ne prend pas plus que ses 12 W.
- Sans courant, ou sous 9 V d'entrée, le rack se tait. Les réglages sont gardés.

**La charge vue du réseau.** Entre 9 et 26 V, le convertisseur est à puissance constante : `P_entrée = 0,96 W + Σ P_modules / 0,9`. Au-delà de 26 V, il se coupe et le rack se tait (§3). Sous 9 V, ses rails baissent, et la puissance des modules avec le carré de leur tension :

```
P_modules(V) = (V_rail(V) / 12 V)² · min(Σ P_modules, 12 W)
```

Sans ce carré, une source trop faible donnait un cercle vicieux : moins de tension, donc plus de courant demandé, donc encore moins de tension. Le réseau était recalculé à chaque tick. Trois racks de 12 W sur une seule manivelle se posent maintenant à une tension basse, et y restent.

### La façade

```
┌ VCO ─────┐┌ VCF ─────┐┌ VCA ─────┐┌ ADSR ────┐ ...  ┌ SORTIE ┐
│  (accord)││ (coupure)││ (gain)   ││          │      │ volume │
│  ○ haut. ││ ○ audio  ││ ○ audio  ││ ○ porte  │      │ ○ son  │
│          ││ ○ haut.  ││ ○ cde    ││          │      │        │
│  ● audio ││ ● audio  ││ ● audio  ││ ● cde    │      │        │
└──────────┘└──────────┘└──────────┘└──────────┘      └────────┘
     ○ entrée      ● sortie      (   ) bouton
```

- **Cordon** : tiré à la souris d'une prise à l'autre, dans les deux sens. Clic droit pour le retirer. Une sortie alimente autant d'entrées qu'on veut, une entrée n'a qu'un cordon. Tous les signaux sont des tensions : on peut brancher de l'audio sur une hauteur, comme sur un vrai modulaire. Un convertisseur n'a pas d'entrée à cordon : il lit le bus (§9).
- **Entrée sans cordon** : un bouton y règle la tension, de −5 à +5 V pour une hauteur, de 0 à 5 V pour une commande. Un poussoir ouvre une porte tant qu'il est tenu, et au moins 3 ticks, de quoi garantir deux lectures : le son lit le rack une fois par tick, un clic plus bref ne s'entendrait pas.
- **Bouton** : glissé ou molette, plus fin avec Maj ; double-clic pour la valeur de départ. Une hauteur s'aimante au demi-ton et montre sa note (0 V = do du milieu, Do3 en français, C4 en anglais).
- **Potentiomètres du circuit** : ceux que le joueur a dessinés deviennent des boutons, 4 au plus par module. En tourner un change le circuit : le client **remesure** le module au banc, à cette position.
- **Clic sur le nom d'un module** : ouvre ses mesures et leurs courbes.
- **Trois entrées** au plus, celles d'une percussion : porte, hauteur et commande. Le nom de celle du milieu descend d'une ligne.
- Les 8 modules sont visibles à toutes les tailles d'écran, et tout se fait aussi au clavier. Les cordons et les boutons se voient sur le bloc lui-même jusqu'à 24 blocs.

### Le haut-parleur

Un bloc, relié au rack par un **câble audio** : clic droit sur l'un, puis sur l'autre, à 16 blocs au plus. Quatre haut-parleurs au plus par rack. Chacun des deux retient l'autre, et c'est le rack qui fait foi. Le son porte à 24 blocs et suit le volume « Blocs musicaux ». La redstone ne le commande pas.

### Qui fait quoi

| | Serveur | Client |
| --- | --- | --- |
| Modules, cordons, boutons, portes | garde, vérifie, enregistre, diffuse | affiche, demande un changement |
| Énergie | calcule | affiche |
| Son | rien | tout (D121) |

- **Les modules** partent avec les données du bloc, à tous les joueurs qui voient le tronçon, et seulement quand ils changent.
- **Un geste** (cordon, bouton, porte) est un petit paquet. Le serveur vérifie la distance, la plage et la cadence, puis l'annonce aux autres.
- **Cadence** : 40 gestes par tick et par joueur, avec une réserve de 400 pour rattraper un gel du serveur. Relâcher une porte n'est jamais refusé : sinon la note tiendrait toute seule.
- **Une porte tenue** n'est pas enregistrée. Elle se relâche si le joueur part, meurt, change de monde ou s'éloigne.

### Garder les joueurs d'accord (`RackSync`)

Celui qui tourne un bouton l'entend tout de suite, sans attendre le serveur. Deux joueurs sur le même bouton peuvent donc finir avec deux valeurs :

```
A règle 1 V ──►  serveur : 1 V, puis 2 V  ◄── B règle 2 V
A reçoit « 2 V » de B : 2 V, juste        B reçoit « 1 V » de A : 1 V, faux
```

1. Chaque geste porte un **numéro**, compté par le client.
2. Dix ticks après le premier geste, le serveur envoie à chacun **tous les réglages** (moins de 1 Ko) et le numéro du dernier geste reçu de lui.
3. Si ce numéro est celui de son dernier geste, le client prend ces réglages. Sinon, un de ses gestes est encore en route : il les ignore, et un autre envoi suivra.

Un geste refusé se corrige de la même façon. Si tout le rack arrive pendant qu'un geste est en route (un module posé par un autre), le client prend les modules et garde ses réglages jusqu'au point 3.

### Le son en direct

```
état du rack ──► RackPlayer ──► fil de calcul ──► tampon ──► flux OpenAL placé au haut-parleur le plus proche
```

- Un fil calcule tous les racks audibles, 4 au plus, les plus proches d'abord. Rien n'est calculé pour un rack que personne n'entend.
- **Un seul flux par rack**, placé au haut-parleur le plus proche : deux flux du même son ne resteraient pas synchrones à l'échantillon près, et se creuseraient l'un l'autre.
- **Retard** : le jeu ne garnit ses flux qu'une fois par tick, ce qui demanderait 143 ms d'avance. Une « pompe » (`RackPump`) fait donc regarnir ceux des racks toutes les 4 ms, sur le fil du son du jeu :

  ```
  avance = 4 tampons de 720 échantillons (15 ms) + 15 ms de marge = 75 ms
  ```

  Dans une simulation où tout le jeu s'arrête de 0 à 20 ms chaque seconde, aucun trou en 18 h. Un affichage figé ne coupe plus le son : 400 ms essayées en jeu. Si le flux se vide deux fois en une minute, les tampons du rack doublent, jusqu'à 32 ms ; ils raccourcissent à la première ouverture après une minute calme.
- **Tension réglée à la main** : elle rejoint sa valeur en premier ordre de 5 ms. Une porte saute.
- **Changement de cordon, de module ou de potentiomètre** : fondu de 10 ms entre l'ancien et le nouveau, `f(t) = (1 − cos(π·t / 10 ms)) / 2`. Les voix gardées continuent sans reprendre à zéro.
- **Potentiomètre tourné** : la mesure (0,02 à 9,5 s) se fait sur un autre fil. L'ancienne voix joue en attendant. La position est arrondie au millième de tour, et les 128 dernières mesures sont gardées jusqu'au changement de monde. Un module aux potentiomètres non tournés n'attend jamais derrière une mesure. Un filtre remesuré garde sa résonance en cours. Une position que le banc refuse rend le module muet, et la façade l'indique.
- **Sortie** : ±5 V donnent la moitié de la pleine échelle ; écrêtage doux dès ±9 V. Un passe-haut de 20 Hz retire la composante continue, comme le condensateur d'un vrai ampli.
- Le jeu en pause se tait.
- **Coût** : environ 2 % d'un cœur et 6 Mo par rack de 8 modules.

### Limites connues

- Un blanc s'entend si Java s'arrête tout entier plus de 20 à 30 ms (gros passage du ramasse-miettes). Un affichage qui saccade ne suffit pas.
- Sous `/tick freeze`, un joueur qui se déconnecte touche enfoncée laisse sa note tenir chez les autres jusqu'au dégel : rien ne tourne pour la lâcher.
- Lâcher puis réappuyer en moins de 3 ticks prolonge la note au lieu de la rejouer.
- Deux joueurs sur le même poussoir : la porte se ferme dès que l'un des deux relâche.
- Un module aux potentiomètres tournés reste muet pendant sa première mesure, à l'entrée dans un monde ou une dimension.
- Le jeu n'a que 8 voies pour tous ses sons en flux, musique comprise.

## 9. Le clavier et le séquenceur (étape 5)

Deux façons de jouer des notes, à combiner librement sur un même rack :

```
bloc clavier ──câble audio──► prises « clavier hauteur » et « clavier porte » ──cordons──► VCO, ADSR…

carte du joueur ──câble de bus──► rack ─┬─► module convertisseur ──cordon──► VCO
 (séquenceur)                           └─► prises « porte A » et « porte B » ──cordons──► ADSR…
```

### Le panneau d'entrée

À gauche de la façade, quatre prises de sortie. On en tire des cordons comme d'un module.

| Prise | Signal | Vient de |
| --- | --- | --- |
| Clavier, hauteur | hauteur, 1 V/octave, 0 V = do du milieu | le bloc clavier relié |
| Clavier, porte | porte, 0 ou 5 V | le même |
| Porte A, porte B | porte, 0 ou 5 V | un conducteur du bus, choisi par un sélecteur de 0 à 31 |

### Le bus

- **Broches** : gauche, droite, dessus et dessous du rack. L'avant est la façade, l'arrière l'alimentation. Le rack ne pilote rien : il lit la réunion de ce qui touche ces quatre faces.
- **Convertisseur** : il lit 8 ou 16 conducteurs de suite, à partir du rang choisi en façade : 0, 8, 16 ou 24 (pas 24 pour 16 bits). Un bus de 32 porte donc quatre voix de 8 bits, ou deux voix et leurs portes.
- Un conducteur à X, à Z ou en conflit vaut 0 pour le son, et la façade le montre.

**Un convertisseur juste.** Une échelle R-2R de 8 bits sous 5 V donne 5/256 V par pas. Un AOP de gain 1 + 1 kΩ/15 kΩ = 16/15 en fait 1/48 V :

```
R-2R (R = 100 kΩ) ──► (+) AOP ──┬──► jack « hauteur »
                      (−) ◄─[1k]┘
                       └──[15k]── masse

1 pas = 5/256 · 16/15 = 1/48 V          1 demi-ton = 1/12 V = 4 pas
```

Le code vaut donc `4 × demi-ton` : les bits 2 à 7 choisissent la note, sur 5,3 octaves, et les bits 0 et 1 désaccordent par quarts de demi-ton. Les 50 Ω de sortie d'une carte, devant 200 kΩ, coûtent au plus 1,6 cent. Un pas de 1/12 V serait plus simple à lire, mais la pleine échelle ferait 21 V : impossible sous ±12 V.

### Le bloc clavier

- Clic droit : l'écran montre 29 touches, d'un do à un mi. On joue à la souris, ou au clavier de l'ordinateur, d'après la **position** des touches et non leur lettre : la même main en AZERTY et en QWERTY. Deux touches changent d'octave, de −4 à +4.
- **Une note à la fois** (D156) : la dernière touche enfoncée gagne. Quand on la lâche, la précédente encore tenue reprend, sans rouvrir la porte. La hauteur reste quand on lâche tout : la fin de la note est juste.
- Relié au rack par le câble audio, à 16 blocs au plus. Un clavier par rack, un rack par clavier. Il ne consomme rien.
- Un seul joueur à la fois devant un clavier.
- Fermer l'écran, partir, mourir ou s'éloigner lâche la touche : le serveur s'en charge, comme pour les poussoirs du rack.

### Le temps

Un paquet arrive avec 0 à 80 ms de retard, et ce retard change sans cesse : jouées à l'arrivée, les notes boiteraient. Chaque changement porte donc sa date (`EventClock`) :

```
échantillon où jouer = date · 48 000 + décalage          décalage : 1er événement reçu, plus 100 ms
```

- **En retard sur sa date** : jouée tout de suite, et le décalage augmente d'autant. Un serveur qui ralentit fait ralentir la musique, sans la couper.
- **Trop en avance** (plus de 250 ms) pendant 2 s : le décalage revient à 100 ms, peu à peu. La musique presse alors de 5 % au plus : 1 s de retard se résorbe en 20 s. Repris d'un coup, il collerait les notes en attente les unes aux autres.
- **À plus de 1 s** : l'envoyeur a changé, ou le serveur s'est figé longtemps ; on repart de cet événement, et les notes plus vieilles encore en attente sont sautées. Deux ou trois notes peuvent alors se suivre de près, puis le rythme est juste.
- **Deux valeurs sont séparées d'au moins 10 ms** (`SignalLine`) : arrivées ensemble, une porte ouverte et refermée s'annuleraient.

| Signal | Date | Qui l'entend |
| --- | --- | --- |
| Bus | horloge du rack : elle avance de la durée réelle d'un tick, même avec `/tick rate` | tous, par cette horloge |
| Touche | horloge de celui qui joue | lui sans détour, les autres par cette horloge |

Le client donne la date de ses propres notes. Une date fausse ne dérange que leur rythme : elle ne fait jamais attendre plus d'une seconde, et le serveur n'en tire rien.

**Mesuré en jeu**, avec deux clients sur la même machine, par le son enregistré à la sortie de chacun. Le repère est le début d'un clic d'interface joué au même instant : le retard propre à la carte son s'ajoute donc dans la réalité.

| De la touche au son | Médiane | Étendue |
| --- | --- | --- |
| Chez celui qui joue | 85 ms (155 ms avant la pompe) | 72 à 90 ms |
| Chez l'autre joueur | 195 ms | 184 à 202 ms |

Un musicien sent un retard au-delà de 20 à 30 ms environ : on joue juste, mais on le remarque. Descendre plus bas demanderait un flux séparé de celui du jeu.

**Tempos.** Une carte change ses sorties au plus une fois par tick, donc 20 fois par seconde. Un pas dure un nombre entier de ticks :

| Pas | Ticks | Tempo en doubles croches | Tempo en croches |
| --- | --- | --- | --- |
| 100 ms | 2 | 150 | 300 |
| 150 ms | 3 | 100 | 200 |
| 200 ms | 4 | 75 | 150 |
| 250 ms | 5 | 60 | 120 |

### Critères

| Critère | Résultat | Test |
| --- | --- | --- |
| Gamme du clavier juste à 1 cent près sur un VCO idéal, 4 octaves | tenu | `RackSignalsPlayTest` |
| Huit notes en boucle par le bus : moins de 2 ms d'écart sur chaque pas, malgré 80 ms de gigue | tenu | `RackSignalsPlayTest` |
| Deux clients aux retards différents entendent la même suite | tenu | `RackSignalsPlayTest` |
| Après un gel du serveur de moins de 1 s, aucune note perdue et un rythme juste à 6 % près | tenu | `SignalLineTest` |
| Convertisseur de 8 bits à 1/48 V par pas accepté par le banc, juste à 2 cents près | tenu | `ConverterBenchTest` |
| Un séquenceur câblé avec des portes joue seize notes justes et régulières, par un câble de bus | tenu | `AudioSequencerGameTests` |

**En jeu, le même séquenceur** (pas de 250 ms) : les mots arrivent aux clients avec 229 à 273 ms d'écart, et s'entendent toutes les 250 ms, à 6 ms près. Les 37 notes sont les mêmes, dans le même ordre, chez les deux joueurs.

**Serveur figé 900 ms** pendant la séquence : il rattrape ensuite ses ticks en 50 ms environ. Les deux joueurs entendent une seule pause (une note de 988 ms au lieu de 250), puis des pas de 244 à 254 ms, sans note sautée ni rafale.

## 10. En survie (étape 6)

Aucune pièce n'a de recette de complaisance : les semi-conducteurs et l'aluminium sortent des machines du mod, et le reste se monte à l'établi à partir de leurs vraies matières.

| Pièce | Recette | Pourquoi |
| --- | --- | --- |
| Aluminium | four à arc : 2 argiles + 3 charbons → 1 lingot | Al₂O₃ + 3 C → 2 Al + 3 CO, vers 2000 °C. Procédé réel, supplanté par l'électrolyse |
| Condensateur polarisé | 1 aluminium + 1 papier + 1 fil de cuivre → 4 | deux feuilles, un buvard d'électrolyte, deux pattes |
| Haut-parleur | bobine + lingot de fer + papier | bobine mobile, aimant et saladier, membrane |
| Jack | fil de cuivre + pépite de fer + papier → 2 | lames, canon, isolant |
| JFET N | four à diffusion : N, N, P + silicium + 3 fils → 4 | contacts N⁺ en haut, canal N, grille P dessous |
| JFET P | P, P, N → 4 | l'inverse |
| AOP audio, OTA | plan de puce, puis masques, wafer et testeur : 64 par wafer | ce sont des circuits intégrés |

- L'empilement du JFET N est celui de la Zener retourné. C'est vrai aussi en réalité : seule change la place des contacts.
- Les JFET, le condensateur polarisé, le haut-parleur et le jack ont des pattes : ils se soudent à la station ou à l'inséreuse, et ne se mettent pas en bobine.

### Progrès et quêtes

| Progrès | Il s'obtient quand |
| --- | --- |
| Premier module | le banc audio accepte un module |
| Vous entendez ? | un rack alimenté joue, avec un module relié à la sortie et un haut-parleur |
| La machine joue seule | le bus d'une carte ouvre une porte de façade reliée par un cordon |

Le chapitre « Le synthé modulaire » compte douze quêtes, du premier haut-parleur au séquenceur. Deux tutoriels montrent le rack et le séquenceur.

## 11. La suite

Une question reste ouverte, les modules en plus : Q13 dans `13-DECISIONS.md`. La percussion en est sortie (D157). Restent aussi l'équilibrage des coûts, avec tout le reste du mod, et un essai sur une vraie carte son.
