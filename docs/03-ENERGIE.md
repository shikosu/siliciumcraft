# 03 — Système d'énergie

Le réseau d'énergie du monde est un **circuit résistif en courant continu**, résolu par la même méthode nodale que l'éditeur électronique (voir `04-SIMULATION-ANALOGIQUE.md`), mais à basse fréquence. Il n'est recalculé que si la topologie change, ou toutes les N ticks si des charges varient.

## Modèle des éléments

```
   Source (Thévenin)          Câble            Charge (machine)
   ┌───────────────┐
   │  E    R_int   │      R = ρ·L / S       R_eq = U_nom² / P_nom
 ──┤ (+)──/\/\/\───├──────/\/\/\/\────────┬──────/\/\/\──────┐
   └───────────────┘                      │                  │
                                         GND ───────────────┘
```

| Élément | Modèle | Comportement en jeu |
| --- | --- | --- |
| Source (dynamo, générateur, batterie) | f.é.m. E en série avec R_int | La tension aux bornes chute quand on tire du courant |
| Générateur à combustion | f.é.m. 12, 24 ou 48 V, chute de 5 % à pleine puissance, puis limitation à 800 W (D54) | 800 W au plus ; brûle ce que brûle un four, à raison de 40 J par tick de combustion (D49) |
| Câble | R = ρ·L / S | Section plus grosse = plus cher en cuivre, mais chauffe moins |
| Charge (machine) | R_eq = U_nom² / P_nom | Sous-alimentée, elle tourne plus lentement, puisque P = U² / R |
| Disjoncteur | Interrupteur commandé par I(t), courbe C | Protège le réseau (voir plus bas) |
| Accumulateur au plomb | Une charge, une source ou rien, jamais deux à la fois | Tampon entre production et consommation (voir plus bas) |

### Exemple chiffré : câble de cuivre

Un bloc de câble : L = 1 m, S = 1 mm² = 1·10⁻⁶ m², ρ_Cu = 1,68·10⁻⁸ Ω·m.

```
R = ρ·L / S = 1,68·10⁻⁸ × 1 / 1·10⁻⁶ ≈ 0,017 Ω par bloc
```

Pour 50 blocs parcourus par 10 A : R = 0,84 Ω, la chute de tension vaut ΔU = R·I = 8,4 V et la puissance perdue P = R·I² = 84 W. Sur un réseau 12 V, c'est inacceptable : le joueur doit monter en tension ou en section. **C'est exactement la raison réelle du transport en haute tension.**

### Limites et échauffement

Chaque type de câble a un courant nominal I_max, qui porte l'âme à 70 °C, la limite permanente d'un isolant PVC. Au-delà, l'effet Joule l'emporte (D70). E est la chaleur en plus de ce régime nominal :

```
dE/dt = R·(I² − I_max²) − E/τ       τ = m·c·50 K / (R·I_max²) ≈ 90 s pour 1,5 mm²
```

Le câble fond (bloc détruit, fumée) quand l'âme atteint 160 °C. En permanence, il tient donc jusqu'à √(140/50) = 1,67·I_max ; à 2·I_max, il fond en 83 s.

| Câble | Section | R par bloc | I_max | Fusion en permanence |
| --- | --- | --- | --- | --- |
| Câble de cuivre | 1,5 mm² | 11,2 mΩ | 16 A | 27 A |
| Câble de puissance | 6 mm² | 2,8 mΩ | 40 A | 67 A |

Le réseau ne dépasse pas 48 V : il n'y a pas de câble haute tension.

### Disjoncteur

Calibres 6, 10, 16 et 32 A, courbe C de l'IEC 60898-1 :

- **Thermique** : `dx/dt = ((I/I_n)² − x)/66 s`, déclenche à x = 1,69. Jamais en dessous de 1,3·I_n, en 107 s à 1,45·I_n, en 20 s à 2,55·I_n.
- **Magnétique** : immédiat à partir de 7,5·I_n, donc sur un court-circuit.

Il se réarme à la main, une fois le bilame refroidi. Un calibre égal au courant nominal du câble le protège à tout courant (16 A pour 1,5 mm², 32 A pour 6 mm²). Un calibre trop grand ne protège plus rien, comme dans une vraie installation.

### Accumulateur au plomb

Quatre batteries 12 V / 7 Ah ([Yuasa NP7-12L](https://docs.rs-online.com/0504/A700000016238796.pdf), p. 1), couplées en 12, 24 ou 48 V : environ 1,25 MJ, soit 20 charbons.

- Une batterie de 12 V demande 14,5 V pour se charger : le bloc contient donc un **chargeur** (119 W au plus, rendement 85 %) et une **sortie régulée** (0,96·U_nom, 500 W au plus).
- Il fournit sous 0,93·U_nom et se charge au-dessus de 0,975·U_nom. Sa sortie est sous le seuil de charge : un accumulateur n'en recharge jamais un autre.
- Si la source s'effondre, il demande deux fois moins de puissance, jusqu'à 1/32.
- Il garde sa charge quand on le casse. Un comparateur la lit de 0 à 15.

### Contacteur de puissance

Un interrupteur du réseau, commandé par la redstone : sous signal, il relie le câble de devant à celui de derrière. Il attend que le signal n'ait pas bougé pendant 2 ticks, et deux manœuvres sont séparées d'au moins 4 ticks : un signal qui bat ne reconstruit pas le réseau à chaque tick.

## Pont FE (décision D24)

- **1 FE = 1 J.** Comme un tick dure 50 ms, **1 FE/t = 20 W**.
- **Convertisseur FE → réseau** : source de tension réglable (consigne U, puissance max).
- **Convertisseur réseau → FE** : charge qui remplit un tampon FE.
- Le convertisseur a un rendement (par ex. 95 %) pour éviter les boucles d'énergie infinie entre mods.

## Niveaux de tension par ère

| Ère | Tensions | Remarque |
| --- | --- | --- |
| 0–1 | 12 V | Dynamo ; une carte à relais reçoit la tension du réseau telle quelle |
| 2 | 250 V, sur la carte seulement | Tubes : anode sous 250 V, filament sous 6,3 V. Le réseau reste en 12 V : la carte porte un vibreur et un transformateur élévateur, comme un autoradio des années 1950 |
| 3–5 | 5 V | Logique ; il faut un régulateur. Une seule tension : toutes les portes inventées sont caractérisées à 5 V (D66) |
| Audio (3–4) | ±12 V, sur la carte seulement | Convertisseur à deux sorties (D122). Le réseau ne change pas |

La technologie choisie dans l'éditeur (CMOS, TTL, RTL, relais, tubes, audio) fixe l'alimentation montée sur la carte (`BoardSupply`, D76) :

| Alimentation | VCC | Puissance prise au réseau | Fonctionne à partir de |
| --- | --- | --- | --- |
| Logique | 5 V, régulateur linéaire | V·(I + 5 mA) : l'excédent part en chaleur | VCC = 4,5 V |
| Relais | la tension du réseau | V·(I + 5 mA) | 4,5 V |
| Tubes | 250 V, proportionnel sous 10,5 V | (P + 1,9 W par filament) / 0,7 | VCC = 225 V |
| Audio | +12 V (VCC) et −12 V (VEE), 500 mA chacun (limités à 550 mA), proportionnels sous 9 V | 0,96 W + P / 0,9 (à partir de 9 V) | VCC = 10,8 V |

Toutes se coupent au-dessus de 26 V.

Une **alimentation régulée** (régulateur linéaire, puis convertisseur à découpage) devient ainsi un objet à concevoir dans l'éditeur électronique.

## Lien avec les cartes

Une carte posée dans le monde reçoit son énergie par ses broches VCC/GND. Sa consommation, calculée par la simulation de son circuit, est vue par le réseau comme une charge (ou, pour un design logique, comme un courant moyen I_CC déduit de la puissance statique et dynamique de ses portes).

Un signal ne porte pas d'énergie : ce que prend un circuit sur une entrée de redstone ou de bus (la bobine d'un relais, par exemple) est compté dans la consommation de la carte qui le reçoit.

## Implémentation (pistes)

- Un `GridNetwork` par composante connexe de câbles, recalculé à chaque ajout ou retrait de bloc.
- Les nœuds du réseau sont les jonctions, pas chaque bloc : une ligne droite de 50 câbles devient **une seule** résistance équivalente (fusion des câbles en série) pour réduire la taille de la matrice.
- Résolution par le solveur DC de `sim.analog`. Les charges et sources à puissance constante sont non linéaires : 2 à 3 itérations de Newton suffisent en pratique.
