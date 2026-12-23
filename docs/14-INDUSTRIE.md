# 14 — Industrie : produire à la chaîne

L'**atelier** (les 17 machines de `07-FABRICATION.md`) fait une pièce à la fois et reste tel quel. L'**industrie** est un second niveau : plus cher, plus long à préparer, mais automatique et bien plus rapide en série. Un plan existant marche dans les deux.

| Choix de Téo (2026-12-23) | Conséquence |
| --- | --- |
| Convoyeurs et bras propres au mod, pièces visibles | Premier rendu animé du mod (`BlockEntityRenderer`) |
| Deux niveaux, atelier et industrie | Aucune machine existante ne change de rôle |
| Taille selon la machine | Blocs de 1 à 3 cases, posés d'un coup comme un lit |
| Commande par ses circuits **et** par un poste de supervision | Connecteur de signal et prise réseau sur chaque machine |
| Sélecteur Manuel / Distance | Rien ne démarre seul : un bouton en Manuel, un ordre en Distance |
| Gain par lots et panneaux | Un panneau porte plusieurs cartes identiques |
| Pas de défauts sur les cartes | Ni inspection, ni réparation |
| Mise en bobine des composants actuels | Aucun composant en double |
| Relais, transformateurs, tubes : étape de plus, à la vague | Inséreuse et machine à vague, seulement pour ces cartes |
| Autres mods : objets seulement | Capability standard `ItemHandler`, aucune dépendance (ferme Q10) |

## Livraisons

Chacune est jouable et testée avant la suivante.

| # | Contenu | Ère |
| --- | --- | --- |
| 1 | **Transport et commande** : convoyeur, moteur, aiguillage, capteur, bras robotisé. Automatise déjà l'atelier | 3 |
| 2 | **Montage des cartes** : panneaux, bobines, sérigraphe, placeuse, four à refusion, dépaneleuse, poste de supervision | 3 et 4 |
| 3 | **Composants traversants** : inséreuse, soudure à la vague | 4 |
| 4 | **Circuits nus** : gravure en continu, perceuse à plusieurs broches | 4 |
| 5 | **Composants** en masse | à préciser avec Téo |
| 6 | **Semi-conducteurs** : wafers par lots, boîtes fermées, rail au plafond | à préciser avec Téo |

La placeuse et le poste de supervision demandent une puce gravée par le joueur dans leur recette. Le reste de la livraison 2 demande des transistors.

## Transport

### Convoyeur et moteur

Le convoyeur est **passif** : un **moteur** posé contre une ligne entraîne tous les segments qui se suivent, 32 au plus. Une seule prise de courant et un seul connecteur suffisent donc pour toute une ligne.

| Grandeur | Valeur (à équilibrer) |
| --- | --- |
| Vitesse à pleine puissance | 1 bloc/s |
| Moteur | 24 V, 10 W à vide + 2 W par segment |
| Pièces par segment | 2 au plus, espacées d'un demi-bloc |

- Une pièce est une pile d'objets. Elle entre par l'arrière ou les côtés, et sort par l'avant : convoyeur suivant, machine ou coffre.
- **Accumulation** : si la sortie est pleine, la pièce de tête attend et les autres se rangent derrière. Rien n'est perdu, rien ne tombe.
- La vitesse suit la puissance reçue, comme les machines.
- Au début d'une ligne, le premier segment prend jusqu'à 16 objets à la fois dans le coffre ou la machine placé derrière lui.
- À la main : un clic sur la bande avec un objet le pose, un clic à main vide le reprend.
- Le serveur calcule les positions ; le client les prolonge entre deux messages.

### Aiguillage et capteur

- **Aiguillage** : un segment à trois sorties (tout droit, gauche, droite). La pièce s'arrête au centre, puis part vers la sortie choisie.
  - Sans câble : un filtre par sortie, posé d'un clic sur son bord avec un objet (à main vide pour le retirer). Ce qu'aucun filtre ne veut va vers une sortie sans filtre ; s'il n'y en a pas, la pièce attend.
  - Avec un bus **sous** l'aiguillage : `RUN` laisse partir la pièce, `SEL` vaut 0 tout droit, 1 à gauche, 2 à droite. `DONE` signale une pièce qui attend un ordre.
- **Capteur optique** : regarde le segment devant lui et met son conducteur à 1 quand une pièce passe. Un filtre facultatif le limite à un objet.

### Bras robotisé

Six **mouvements** au plus, chacun une prise et une dépose, appris en cliquant avec le **boîtier d'apprentissage**. Portée : 3 blocs. Chaque mouvement peut avoir un filtre d'objet. Le bras prend et dépose dans un convoyeur, une machine ou un coffre, 16 objets au plus à la fois. Il consomme 60 W sous 24 V pendant qu'il bouge.

Son écran a le sélecteur Manuel / Distance, le bouton Cycle, son état et ses mouvements. En Distance, `SEL` choisit le mouvement de 1 à 6 ; 0 le laisse prendre le premier mouvement possible, à tour de rôle. S'il n'a plus la place de déposer, il garde la pièce et attend : rien n'est perdu.

La pose du bras se calcule par cinématique inverse d'un bras à deux segments `L1`, `L2`, pour une cible à la distance `d` de l'épaule :

```
cos(coude) = (d² − L1² − L2²) / (2·L1·L2)
épaule     = angle de la cible − atan2(L2·sin(coude), L1 + L2·cos(coude))
```

La durée d'un cycle vient des angles à parcourir, à vitesse angulaire bornée : un trajet court est plus rapide.

### Échanges avec les autres blocs

- **Prendre** : par le dessous si le bloc a un inventaire de ce côté, comme un entonnoir. Un four ne donne donc que ce qu'il a cuit, jamais son minerai ni son charbon.
- **Déposer** : un convoyeur pousse par la face qu'il touche, un bras pose par le dessus.
- Un filtre compare l'objet seul, sans son nom ni son contenu.

## Commander une machine

### Connecteur de signal

Sur le dessus d'un moteur, sous un aiguillage, et à gauche et à droite du socle d'un bras, dont le dessus bouge. Les machines des livraisons suivantes l'auront sur le dessus. Un câble simple ne touche que le conducteur 0 : il suffit pour la marche. Un bus de 8 donne tout.

| Conducteur | Nom | Sens | Rôle |
| --- | --- | --- | --- |
| 0 | `RUN` | vers la machine | À 1, elle enchaîne les cycles. Une impulsion en lance un seul |
| 1 à 3 | `SEL` | vers la machine | Numéro du mouvement (bras) ou de la sortie (aiguillage) |
| 4 | `READY` | vers le circuit | Prête à travailler : pièce, matières et place en sortie |
| 5 | `BUSY` | vers le circuit | Cycle en cours |
| 6 | `DONE` | vers le circuit | Une pièce finie attend en sortie |
| 7 | `FAULT` | vers le circuit | Arrêt anormal : courant, matière, plan refusé |

Un conducteur en l'air (Z) ou indéterminé (X) vaut 0 pour une machine : elle ne démarre jamais par erreur.

Entre deux vraies machines d'une ligne de cartes, la norme **IPC-SMEMA-9851** fait la même chose avec deux signaux, « Board Available » et « Machine Ready » : le transfert a lieu quand les deux sont actifs. Ici, `DONE` de l'amont et `READY` de l'aval jouent ces rôles.

### Manuel et Distance

| Sélecteur | Comportement |
| --- | --- |
| Manuel (à la pose) | Le bouton Cycle lance un cycle. `RUN` et le réseau sont ignorés |
| Distance | Obéit à `RUN` ou à un ordre du poste de supervision |

Un **moteur de convoyeur** est à part : sans câble sur son connecteur, il tourne dès qu'il a du courant ; avec un câble, il obéit à `RUN`. Trente boutons à presser pour une ligne n'auraient aucun intérêt.

### Poste de supervision (livraison 2)

Un **câble réseau** le relie à la face du dessous des machines. On y commande « N cartes de ce plan ». Il transmet le plan aux machines, autorise leurs cycles jusqu'à N, et affiche leur état, les matières manquantes et les pannes. Une machine commandée par le poste **et** par `RUN` démarre si l'un des deux le demande.

## Ligne de montage (livraison 2)

```
 panneau percé ─► [Sérigraphe] ─► [Placeuse] ─► [Four à refusion] ─► [Dépaneleuse] ─► cartes
                   pâte, pochoir    bobines        chaud d'abord          1 → N
                                                      │
                          relais, transfos, tubes :   └─► [Inséreuse] ─► [Vague] ─► (livraison 3)
```

C'est l'ordre d'une vraie ligne : chargeur, sérigraphie de la pâte, placement, refusion. Les composants traversants viennent toujours après.

- **Panneau** : plaque cuivrée de grand format. L'atelier sait le presser, le graver et le percer. Il porte 8 petites cartes, 4 moyennes, 2 grandes ou 1 très grande, selon le nombre de pièces du plan.
- **Pochoir** : feuille de métal percée aux endroits à souder, gravée depuis le plan dans la station de gravure. Il ne s'use pas.
- **Bobine** : 256 composants identiques, sur une bobine vide. Elle se vide dans la placeuse et la bobine vide ressort.
- **Four** : il doit chauffer avant de servir, et reste chaud. Température du premier ordre, `C·dT/dt = P − G·(T − T_amb)`. La soudure SAC305 fond vers 217 °C, le pic visé est de 245 °C.

Les valeurs de cette livraison seront fixées et testées à son début.

## Sources

- [SMEMA (Wikipédia)](https://en.wikipedia.org/wiki/SMEMA) et [IPC/SMEMA 9851 (ANSI)](https://webstore.ansi.org/standards/ipc/ipcsmema98512007) : passage d'une carte d'une machine à l'autre.
- [Modeling an SMT Line to Improve Throughput](https://iconnect007.com/article/110962/modeling-an-smt-line-to-improve-throughput/110965/smt) : la placeuse est d'ordinaire le goulot ; 2 à 6 s pour passer un panneau.
- [Mixed Technology PCB Assembly (JLCPCB)](https://jlcpcb.com/blog/mixed-technology-pcb-assembly-combining-smt-and-tht) : refusion d'abord, traversants et vague ensuite.
- [Solder Melting Point Guide (JLCPCB)](https://jlcpcb.com/blog/solder-melting-point-guide) : fusion et pic du SAC305.
