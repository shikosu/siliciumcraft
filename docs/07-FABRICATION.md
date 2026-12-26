# 07 — Chaînes de fabrication

Il y a deux chaînes : une pour les **PCB** (ère 3 et plus) et une pour les **puces de silicium** (ère 4 et plus). Le lien avec la conception est direct : le trait de gravure du PCB et le **masque de lithographie** sont des items générés à partir du design du joueur.

## Chaîne silicium : six étapes

```
 Quartz + charbon                                                       Puces
      │                                                                   ▲
      ▼                                                                   │
 [1 Four à arc] ─► [2 Tirage Czochralski] ─► [3 Scie / polisseuse] ─► [4 Photolithographie]
   Si polycristallin    lingot monocristallin P      wafers polis        │  ▲ masque (design)
                                                                          ▼
                                       [6 Test, découpe, boîtier] ◄─ [5 Station de procédé]
                                                                      gravure, dopage,
                                                                      métallisation (× couches)
```

| # | Machine | Entrée | Sortie | Notes |
| --- | --- | --- | --- | --- |
| 1 | Four à arc | Quartz, charbon | Silicium polycristallin | Réduction de SiO₂ par le carbone ; purification simplifiée. Il fait aussi l'aluminium : 2 argiles + 3 charbons (D151) |
| 2 | Tireuse Czochralski | 8 silicium, dopant P | Lingot monocristallin type P | 48 V, 720 W, 3 min. Refondre un lingot le purifie |
| 3 | Scie et polisseuse | Lingot | 8 wafers polis | |
| 4 | Photolithographie | Wafer, résine, **masques** | Wafer insolé | Une machine par tier. Elle grave aussi les masques : masques vierges + plan |
| 5 | Station de procédé | Wafer insolé, gaz, dopants, métal | Wafer traité (une couche) | Répétée une fois par couche |
| 6 | Testeur, découpe, mise en boîtier | Wafer fini, plan, boîtiers | Puces bonnes (DIP ou QFP), rebuts | Le rendement s'applique ici, par un tirage au sort pour chaque puce. Un wafer entièrement raté donne 8 rebuts, donc 1 silicium : exactement ce qu'il a coûté |

Les machines 2 à 6 ont une commande à transistor (NPN ou NMOS) dans leur recette : elles ne se fabriquent pas avant l'ère 3. Le four à arc reste accessible, car le four à diffusion a besoin de silicium. `SurvivalGameTests` vérifie que tout s'obtient en survie, et dans l'ordre des ères.

Les étapes 4 à 6 existent aussi par lots de 25 wafers, avec un chariot sur rail : voir `14-INDUSTRIE.md`.

## Rendement : la contrainte qui pousse au progrès

Le modèle de Poisson, utilisé dans l'industrie pour une première estimation :

```
Y = exp(−A · D₀)

  Y  : fraction de puces bonnes
  A  : surface d'une puce (cm²)
  D₀ : densité de défauts (défauts / cm²)
```

Exemple : avec D₀ = 0,5 cm⁻², une puce de 0,2 cm² donne Y = e^(−0,1) ≈ 90 %. Une puce de 2 cm² donne Y = e^(−1) ≈ 37 %.

Le joueur peut donc :

- **réduire D₀** : salle blanche (blocs filtrants, sas, combinaison), lingot refondu ;
- **réduire A** : gravure plus fine (tier de lithographie supérieur) ou design plus compact (moins de transistors).

### Surface d'une puce

```
A = N_transistors × surface_par_transistor(tier) + N_broches × 4·10⁻⁴ cm²
```

| Tier | Machine | Masques | Surface par transistor | Retard | Énergie | Sensibilité aux poussières |
| --- | --- | --- | --- | --- | --- | --- |
| T1 | Aligneur par contact | 7 (1 niveau de métal) | 1·10⁻⁴ cm² | ÷ 2 | ÷ 10 | × 1 |
| T2 | Photorépéteur | 9 (2 niveaux) | 1·10⁻⁵ cm² | ÷ 6 | ÷ 30 | × 3 |
| T3 | Scanner à excimère | 11 (3 niveaux) | 1·10⁻⁶ cm² | ÷ 20 | ÷ 100 | × 10 |

*(Valeurs de gameplay à équilibrer, pas des valeurs physiques. Retard et énergie : par rapport aux mêmes portes en transistors discrets.)*

Les plots des broches ne rétrécissent pas avec le tier : une petite puce à beaucoup de broches ne gagne rien à être gravée plus fin. Un wafer porte 64 puces au plus. Jusqu'à 40 broches (alimentation comprise), un boîtier DIP suffit ; au-delà et jusqu'à 208, il faut un QFP. Une petite puce va dans les deux : le DIP est traversant et se soude à la station, le QFP est monté en surface et passe aussi par la placeuse (D93).

### Les couches

Chaque couche demande une insolation (résine + masques), puis un passage à la station de procédé :

| Couche | Rôle | Matière |
| --- | --- | --- |
| Isolation | Oxyde épais entre les transistors | Gaz |
| Caisson N | Loge les PMOS | Dopant N |
| Grille | Oxyde mince et silicium polycristallin | Gaz |
| Implantation N | Sources et drains des NMOS | Dopant N |
| Implantation P | Sources et drains des PMOS | Dopant P |
| Contacts | Trous vers le silicium | Gaz |
| Métal | Pistes | Fil de cuivre |
| Via, puis métal | Un niveau de métal de plus (T2 : une fois, T3 : deux fois) | Gaz, puis fil |

Dopant N : poudre d'os (phosphore). Dopant P : argile (aluminium). Les tags `n_dopants` et `p_dopants` permettent à un datapack d'en ajouter.

### Densité de défauts et salle blanche

D₀ part de la qualité du lingot (0,5 par cm² ; 0,1 s'il a été **refondu**). Chaque passage, insolation ou procédé, ajoute :

```
ΔD₀ = 0,025 + 0,6 × sensibilité(tier) × 10^(ISO − 9)      (défauts par cm²)
```

À l'air libre (ISO 9), un wafer T1 finit donc à 0,5 + 14 × 0,625 ≈ 9 défauts par cm² ; en ISO 7, à 0,9.

Une **salle blanche** est une pièce fermée de 4 096 m³ au plus, où souffle au moins un bloc filtrant alimenté. Sa concentration C en particules suit une équation du premier ordre, comme un circuit RC :

```
V · dC/dt = S − Q · C          régime permanent : C = S / Q          constante de temps : τ = V / Q
```

| Grandeur | Valeur | Origine |
| --- | --- | --- |
| Q, un filtre à pleine puissance | 3 m³/s | 10 × un ventilateur-filtre réel de 1,2 m × 0,6 m à 0,45 m/s |
| S, une personne en tenue de ville | 3,5·10⁵ /s | 10 × la mesure de Whyte et Hejab sur 55 personnes (2,13·10⁶ /min, ≥ 0,5 µm) |
| S, avec la combinaison complète | 11 % de ce qui précède | Même étude, particules ≥ 5 µm |
| S, parois et matériel | 100 /s par m³ | Valeur de jeu |
| Câble qui traverse une paroi (énergie, signaux ou réseau) | 0,002 m³/s d'air extérieur | Valeur de jeu |
| Case de porte ouverte | 0,5 m³/s échangés avec l'autre côté | Valeur de jeu |

La classe ISO se lit sur C : 35 200 000 particules ≥ 0,5 µm par m³ pour ISO 9, dix fois moins par classe (ISO 14644-1). Un **sas** n'a pas de règle spéciale : c'est une petite pièce filtrée entre deux portes. Un clic droit sur un filtre donne l'état de sa pièce.

Un câble ne fuit que s'il **débouche hors de la salle**. Au sol sous une machine, ou serré entre d'autres câbles, il est entouré de blocs comme dans une paroi, mais ne mène nulle part : le balayage le suit et ne compte rien. Un seul trou vers une ligne enterrée compte une fois, même si elle ressort à plusieurs endroits (D184).

## Chaîne PCB : quatre étapes

| # | Étape | Machine | Notes |
| --- | --- | --- | --- |
| 1 | Plaque cuivrée | Presse à stratifier | Stratifié + feuille de cuivre |
| 2 | Insolation et gravure | Insoleuse, bac de gravure | Le tracé vient du design |
| 3 | Perçage | Perceuse CNC | En tier avancé : métallisation des trous (double face) |
| 4 | Assemblage | Station de soudure | Consomme les composants de la nomenclature (BOM) du design |

Les quatre machines se branchent sur le réseau en 24 V ; puissances et durées dans la décision D44.

## Composants des ères 1 à 3

| Machine | Entrées | Produit |
| --- | --- | --- |
| Bobineuse (12 V) | pépite de fer + 2 fils | 2 bobines |
| Bobineuse | lingot de fer + 4 fils + pépite d'or (contacts) | 2 relais |
| Bobineuse | lingot de fer + 8 fils, sans or | 1 transformateur |
| Pompe à vide (12 V) | fiole + pépite de fer (anode) + charbon (filament) + fil | 1 diode à vide |
| Pompe à vide | les mêmes, plus une grille | 1 triode |
| Four à diffusion | trois couches P, N, N ou P, N, poudre de glowstone | 4 zeners ou 4 LED |

La grille de tube, le buzzer, le potentiomètre et le condensateur haute tension se font à la main. Aucune recette des ères 1 et 2 ne demande de semi-conducteur.

## Machines et entonnoirs

Un entonnoir remplit les entrées par le haut ou les côtés, et ne reprend que la sortie. Une même matière n'occupe alors qu'**un emplacement** : un entonnoir plein de fil ne bloque pas les autres matières (D84). À la main, on range comme on veut.

L'ordre d'arrivée compte quand une recette en contient une autre. Fiole, pépite, charbon et fil font une diode ; avec une grille, une triode. Il faut donc apporter **d'abord** ce qui distingue le produit voulu : la grille pour la pompe à vide, l'or pour la bobineuse.

## Masques et tracés : des items porteurs de données

Le jeu de masques, la plaque gravée et le wafer portent, en data component, une **référence au design** : son nom, pour l'affichage, et son empreinte, qui seule compte. Une modification du design invalide les masques déjà faits : il faut les refaire, comme dans la réalité. Renommer le plan n'invalide rien.

La puce, elle, porte le circuit entier : la tenir dans son inventaire suffit pour l'importer dans l'éditeur logique.

## Plans tout faits : RAM, ROM, CPU de référence et circuits analogiques

Une RAM de 64 Kio compte 3 millions de transistors : la dessiner porte par porte n'aurait pas de sens. Le joueur reçoit donc un **plan de puce** tout fait, à condition d'avoir inventé la cellule de base. Il pose un `macro_plan` vierge sur l'établi logique ; des clics successifs font défiler les puces permises.

| Puce | Inventions nécessaires (CMOS, sauf mention) | T1 | T2 | T3 | Transistors |
| --- | --- | --- | --- | --- | --- |
| RAM 8 bits | un verrou ou une bascule | 1 Kio, 200 ns | 8 Kio, 70 ns | 64 Kio, 10 ns | 6 par bit |
| ROM 8 bits | NAND ou NOR | 4 Kio, 450 ns | 32 Kio, 150 ns | 256 Kio, 45 ns | 1 par bit |
| CPU RV32I de référence | NAND, XOR et bascule D | CPI 4 | CPI 4 | CPI 4 | 30 000 |
| Régulateur 5 V (7805) | une porte à BJT | identique | identique | identique | 20 |
| AOP (LM321) | une porte à BJT | identique | identique | identique | 25 |
| AOP audio (TL071) | une porte à BJT | identique | identique | identique | 17 |
| OTA (une moitié de LM13700) | une porte à BJT | identique | identique | identique | 15 |

- Régulateur, AOP et OTA sont des circuits bipolaires : une porte RTL ou TTL suffit. Leurs nombres de transistors sont des ordres de grandeur. Le testeur ne sort pas une puce à monter sur une carte logique, mais un **composant** de l'éditeur électronique, le même à tous les tiers. Minuscules, ils sont presque tous bons : 64 par wafer.
- La suite est la chaîne normale : masques, wafer, testeur, boîtier. Une matrice mémoire est 4 fois plus dense que la logique.
- La vitesse du CPU de référence vient de la NAND et de la bascule D du joueur : 40 portes en série dans le cœur, 8 vers une mémoire. Améliorer ses portes accélère donc l'ordinateur.
- 30 000 transistors est l'ordre de grandeur du premier ARM (environ 25 000). Avec 60 000, une puce T1 mesurerait 6 cm² et presque aucune ne serait bonne.
- **Une salle blanche est indispensable** pour ces grandes puces. En ISO 7, calcul de Poisson : environ 32 % de RAM bonnes en T1 et 14 % en T3 ; 6 % de CPU bons en T1 et 78 % en T3.
