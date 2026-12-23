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
| Fusible, disjoncteur | Interrupteur qui s'ouvre si I > I_n | Protège le réseau |
| Batterie | Source + stockage d'énergie (J) | Tampon entre production et consommation |

### Exemple chiffré : câble de cuivre

Un bloc de câble : L = 1 m, S = 1 mm² = 1·10⁻⁶ m², ρ_Cu = 1,68·10⁻⁸ Ω·m.

```
R = ρ·L / S = 1,68·10⁻⁸ × 1 / 1·10⁻⁶ ≈ 0,017 Ω par bloc
```

Pour 50 blocs parcourus par 10 A : R = 0,84 Ω, la chute de tension vaut ΔU = R·I = 8,4 V et la puissance perdue P = R·I² = 84 W. Sur un réseau 12 V, c'est inacceptable : le joueur doit monter en tension ou en section. **C'est exactement la raison réelle du transport en haute tension.**

### Limites et échauffement

Chaque type de câble a un courant max I_max. Au-delà, l'effet Joule (P = R·I²) l'échauffe. Proposition : un compteur de chaleur par câble, qui monte avec R·I² et descend avec un refroidissement constant. Au-dessus d'un seuil, le câble fond (bloc détruit, particules de fumée).

| Câble | Section | I_max (proposition) |
| --- | --- | --- |
| Fil de cuivre fin | 0,5 mm² | 5 A |
| Câble de cuivre | 1,5 mm² | 16 A |
| Câble de puissance | 6 mm² | 40 A |
| Câble HT (isolé) | 2,5 mm² | 25 A, jusqu'à 1 kV |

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

Une **alimentation régulée** (régulateur linéaire, puis convertisseur à découpage) devient ainsi un objet à concevoir dans l'éditeur électronique.

## Lien avec les cartes

Une carte posée dans le monde reçoit son énergie par ses broches VCC/GND. Sa consommation, calculée par la simulation de son circuit, est vue par le réseau comme une charge (ou, pour un design logique, comme un courant moyen I_CC déduit de la puissance statique et dynamique de ses portes).

## Implémentation (pistes)

- Un `GridNetwork` par composante connexe de câbles, recalculé à chaque ajout ou retrait de bloc.
- Les nœuds du réseau sont les jonctions, pas chaque bloc : une ligne droite de 50 câbles devient **une seule** résistance équivalente (fusion des câbles en série) pour réduire la taille de la matrice.
- Résolution par le solveur DC de `sim.analog`. Les charges et sources à puissance constante sont non linéaires : 2 à 3 itérations de Newton suffisent en pratique.
