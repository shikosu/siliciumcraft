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
| Relais, transformateurs, tubes et puces DIP : étape de plus, à la vague | Inséreuse et machine à vague, seulement pour ces cartes |
| Autres mods : objets seulement | Capability standard `ItemHandler`, aucune dépendance (ferme Q10) |

## Livraisons

Chacune est jouable et testée avant la suivante.

| # | Contenu | Ère |
| --- | --- | --- |
| 1 | **Transport et commande** : convoyeur, moteur, aiguillage, capteur, bras robotisé. Automatise déjà l'atelier | 3 |
| 2 | **Montage des cartes** : panneaux, bobines, sérigraphe, placeuse, four à refusion, dépaneleuse, poste de supervision | 3 et 4 |
| 3 | **Composants traversants** : inséreuse, soudure à la vague | 4 |
| 4 | **Circuits nus** : gravure en continu, perceuse à plusieurs broches | 4 |
| 5 | **Composants en série** : ligne de composants passifs, ligne de transistors | 4 |
| 6 | **Semi-conducteurs** : wafers par lots, boîtes fermées, rail au plafond | 4 |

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
- Un filtre compare l'objet, sans son nom ni son contenu ; il distingue seulement les bobines par leur composant, et les puces par leur circuit et leur boîtier.

## Commander une machine

### Connecteur de signal

Sur le dessus d'un moteur, sous un aiguillage, et à gauche et à droite du socle d'un bras, dont le dessus bouge. Les machines de ligne l'ont sur le dessus de leur entrée. Un câble simple ne touche que le conducteur 0 : il suffit pour la marche. Un bus de 8 donne tout.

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

### Poste de supervision

Un **câble réseau** le relie à la face du dessous des machines et des bras. On y commande « N cartes de ce plan » ; les détails sont avec la ligne de montage. Une machine commandée par le poste **et** par `RUN` démarre si l'un des deux le demande.

## Ligne de montage (livraisons 2 à 4)

```
 panneau cuivré ─► [Ligne de gravure] ─► [Perceuse multibroche] ─► panneau percé
                        plan                 quatre à la fois

 panneau percé ─► [Sérigraphe] ─► [Placeuse] ─► [Four à refusion] ─► [Dépaneleuse] ─► cartes
                   pâte, pochoir    bobines        chaud d'abord          1 → N
                                                      │
                 relais, transfos, tubes, DIP :       └─► [Inséreuse] ─► [Vague] ─► [Dépaneleuse]
                                                           en vrac      soudure
```

C'est l'ordre d'une vraie ligne : chargeur, sérigraphie de la pâte, placement, refusion. Les composants traversants viennent toujours après.

### Machines

La façade regarde le joueur qui pose la machine. Les panneaux la traversent **de gauche à droite, vu de face**, à la hauteur d'un convoyeur. La case posée est l'entrée ; les autres se placent à sa droite. La prise de courant est au dos de l'entrée, le connecteur de signal sur son dessus, et la prise réseau dessous.

| Machine | Cases | Courant | Durée par panneau | Ère |
| --- | --- | --- | --- | --- |
| Ligne de gravure | 3 | 24 V, 360 W | 12 s de traversée, 4 s entre deux panneaux | 4 |
| Perceuse multibroche | 2 | 24 V, 240 W | 10 s pour une pile de quatre au plus | 3 |
| Sérigraphe | 1 | 24 V, 96 W | 3 s | 3 |
| Placeuse | 2 | 24 V, 240 W | 40 composants par seconde, 2 s au moins | 4 |
| Four à refusion | 3 | 48 V, 600 W pendant la chauffe | 12 s de traversée, 4 s entre deux panneaux | 3 |
| Inséreuse | 2 | 24 V, 240 W | 20 composants par seconde, 2 s au moins | 4 |
| Machine à vague | 3 | 48 V, 600 W pendant la chauffe | 12 s de traversée, 4 s entre deux panneaux | 3 |
| Dépaneleuse | 1 | 24 V, 96 W | 2 s | 3 |
| Embobineuse (atelier) | 1 | 24 V, 48 W | 40 composants par seconde | 3 |

La placeuse va quatre fois plus vite que la station de soudure (10 composants par seconde). C'est elle qui fixe le débit, comme sur une vraie ligne.

### Circuits nus : gravure et perçage

- **Ligne de gravure.** Un laser dessine le plan sur le cuivre, sans film ni masque (LDI). Des buses arrosent ensuite le panneau de chlorure de cuivre, puis il est rincé et séché. Rien à changer entre deux plans : ils se suivent dans le tunnel. Le bain se régénère, il n'y a donc aucun produit à remettre. La vitesse du tapis suit la puissance reçue.
- Aux ordres d'un poste, elle prend le premier plan dont il reste des cartes à lancer. Un plan refusé ne retient pas les autres. En Manuel, ou avec `RUN`, elle suit le plan de son emplacement.
- **Perceuse multibroche.** Elle perce une pile de quatre panneaux identiques au plus, dans le même temps qu'un seul. Collée derrière la ligne de gravure, elle prend à chaque fois ce qui est arrivé : le débit suit tout seul.
- Un panneau dont **tout** est traversant (relais, transformateurs, tubes) le garde en mémoire dès la gravure. Le sérigraphe, la placeuse et le four le laissent alors passer sans pâte, sans composant et sans chaleur. Une ligne complète fait donc toutes les cartes.
- La presse et la station de gravure de l'atelier restent utiles : la première fait les panneaux cuivrés, la seconde les pochoirs.

### Panneau

Deux stratifiés assemblés donnent un stratifié de grand format ; la presse y met deux lingots de cuivre. La station de gravure et la perceuse de l'atelier le traitent comme une plaque, dans le même temps.

| Pièces d'une carte | Cartes par panneau |
| --- | --- |
| 32 au plus | 8 |
| 128 au plus | 4 |
| 512 au plus | 2 |
| au-delà | 1 |

Un panneau coûte deux plaques : il fait gagner du stratifié sur les petites cartes, et du temps sur toutes.

### Matières

- **Pochoir** : un lingot de fer gravé d'après le plan, à la station de gravure. Il ne s'use pas. Le sérigraphe en garde quatre et prend celui du panneau qui arrive.
- **Pâte à braser** : un pot par panneau.
- **Bobine** : 256 composants identiques. L'embobineuse remplit une bobine vide ; pleine, elle sort seule ; entamée, elle se retire à la main et se complète plus tard. Vidée par la placeuse, la bobine vide ressort par le dessus ou les côtés, jamais sur la ligne.
- La placeuse a 18 chargeurs. Un bras ou un entonnoir n'y met que ce que ses plans demandent, deux bobines au plus par composant. Un bras et un convoyeur portent les bobines une par une.

### Composants de surface et traversants

| Sorte | Composants | Monté par |
| --- | --- | --- |
| Traversants | relais, transformateur, diode à vide, triode, JFET (TO-92), **puces en boîtier DIP** | la station de soudure, ou l'inséreuse, puis la vague |
| De surface | tous les autres, et les **puces en boîtier QFP** | la station de soudure, ou la placeuse |

Une petite puce peut maintenant être mise en boîtier **QFP** : c'est au joueur de choisir, au testeur. La même puce en DIP ou en QFP a le même circuit ; un plan accepte les deux. La placeuse prend les puces QFP en pile, comme sur un plateau, sans bobine.

La nomenclature d'un plan ne dit pas le boîtier d'une puce. Pour une puce de 40 broches au plus, le bouton **QFP / DIP** de la placeuse tranche : elle la pose en QFP, ou la laisse à l'inséreuse en DIP. Le panneau garde ce choix. Au-delà de 40 broches, c'est toujours un QFP.

### Inséreuse et machine à vague

L'inséreuse prend ses pièces **en vrac**, dans neuf magasins : un relais ou un tube ne se met pas en bobine. Elle lit le plan sur le panneau, déjà garni. La machine à vague soude ensuite par-dessous ; une **barre de soudure** par panneau.

- **Carte sans composant traversant** : son panneau passe dans les deux machines sans être touché, sans soudure et même à froid. Une seule ligne fait donc les deux sortes de cartes.
- **Carte sans composant de surface** (relais, tubes ou puces DIP seuls) : le panneau percé va directement à l'inséreuse, qui a besoin du plan, dans son emplacement ou au poste. Ni pâte, ni placeuse, ni four.
- La dépaneleuse refuse un panneau à qui il manque ses pièces traversantes, et le dit.
- Le bain suit la même équation que le four, avec C = 150 J/K : τ = 125 s, prêt en 76 s environ, tenu entre 252 et 258 °C. Sous les ordres du poste, il ne chauffe que si une commande en cours a des pièces traversantes.
- Machine cassée en plein travail : elle rend le panneau, et la barre avec.

### Four

Température du premier ordre, comme un circuit RC : `C·dT/dt = P − G·(T − T_amb)`.

| Grandeur | Valeur de jeu |
| --- | --- |
| Capacité thermique C | 120 J/K |
| Pertes G | 1,2 W/K, donc une constante de temps C/G = 100 s |
| Chauffe de 20 à 245 °C | environ 1 min à 600 W |
| Maintien à 245 °C | 270 W en moyenne ; le thermostat coupe à 250 °C et rallume à 240 °C |
| Fusion de la soudure (SAC305) | 217 °C : en dessous, le tapis s'arrête et les panneaux attendent |

Rien ne brûle et rien n'est raté : un four trop froid fait seulement attendre. En Manuel, son bouton allume ou éteint la chauffe.

### Poste de supervision

Quatre plans, chacun avec sa commande : « N cartes ». Le poste consomme 12 W sous 24 V. Par le **câble réseau**, il trouve les machines (24 au plus, 256 câbles au plus) et leur transmet les plans.

- La **première machine** qui prend un panneau pour une commande le compte et le marque ; elle ne le fait que s'il reste des cartes à lancer. Une ligne peut donc commencer au panneau cuivré comme au panneau percé. N est arrondi au panneau supérieur.
- Chaque commande lancée a son **identité**, que portent ses panneaux (« Compté dans une commande »). Ils ne s'empilent pas avec les autres. Deux commandes du même plan ne se mélangent donc pas, et un panneau d'une commande disparue est recompté dans la nouvelle.
- Une machine dont le panneau n'est demandé par aucune commande affiche « Attend une commande ». Au milieu d'une ligne, c'est un panneau de trop : il bloque les suivants, il faut l'ôter.
- Les autres machines et les bras travaillent, et le four reste chaud, tant que la commande n'est pas finie.
- Les cartes sont comptées à la sortie de la dépaneleuse.
- Arrêter puis relancer une commande recommence le compte ; les cartes encore sur la ligne en font partie.
- Si toutes les cartes sont lancées et que la ligne reste vide pendant une minute, des panneaux ont été retirés ou perdus : la commande s'arrête. Elle ne se relance pas seule, car un câble coupé viderait alors le stock de panneaux.
- L'écran montre l'état de chaque machine, et ce qui lui manque.

Les machines du réseau doivent être sur Distance.

## Composants en série (livraison 5)

Deux lignes de 3 cases changent des matières brutes en **bobines pleines** de 256 composants. L'atelier et l'embobineuse restent utiles pour débuter ; relais, transformateurs et tubes restent à la bobineuse.

| Machine | Alimentation | Durée d'une bobine | Composants |
| --- | --- | --- | --- |
| Ligne de composants passifs | 24 V, 360 W | 20 s | résistance, condensateur, condensateur haute tension, bobine, potentiomètre, interrupteur, buzzer, quartz |
| Ligne de transistors | 48 V, 600 W | 30 s | diode, zener, DEL, NPN, PNP, NMOS, PMOS |

- **Modèle.** On pose un composant dans un des neuf emplacements de modèle : la ligne le reproduit, sans jamais le consommer. Il faut donc avoir fait le premier à la main.
- **Flux tiré.** Sous chaque modèle, la ligne garde une bobine pleine d'avance. Prendre cette bobine en relance une ; sinon, la ligne s'arrête. Les modèles se servent à tour de rôle, et celui à qui il manque une matière ne retient pas les autres.
- **Ordres.** En Manuel, un appui fait une bobine. Par câble, `RUN` lance la ligne et `SEL` choisit un des sept premiers modèles (0 : tous). Sous un poste de supervision, elle ne fait que les composants des commandes en cours. Ses bobines ne retiennent pas une commande qui finit.
- **Sortie.** Un bras, un entonnoir ou le bloc voisin du bout de la ligne prend les bobines pleines. Un coffre au bout de la ligne se remplit donc sans fin : pour garder le flux tiré, laisser ce bout libre et servir la placeuse avec un bras.
- Cassée en plein travail, elle rend la bobine vide et les matières, telles qu'elle les avait prises.
- Changer un modèle n'enlève pas l'ancienne bobine : la ligne demande de la retirer (« Bobine à retirer »).

### Matières pour une bobine

| Composant | Matières |
| --- | --- |
| Résistance | 4 argiles (céramique), 2 charbons (film résistif), 2 cuivres |
| Condensateur ; haute tension | 8 argiles ; 16 argiles, avec 4 cuivres |
| Bobine | 4 argiles, 4 fers (ferrite), 4 cuivres |
| Potentiomètre | 4 argiles, 4 charbons, 4 cuivres |
| Interrupteur | 4 argiles, 2 fers, 4 cuivres |
| Buzzer ; quartz | 4 argiles, 8 quartz, 4 cuivres ; 4 argiles, 16 quartz, 2 cuivres |
| Diode ; zener | 1 tranche, 2 dopants N et 2 P (zener : 4 et 4), 2 cuivres, 4 algues séchées (résine) |
| DEL | 1 tranche, 2 dopants N et 2 P, 4 poudres de glowstone, 2 cuivres, 4 vitres |
| NPN ; PNP | 1 tranche, 4 dopants N et 2 P (PNP : 2 et 4), 4 cuivres, 4 algues séchées |
| NMOS ; PMOS | comme NPN ; PNP, avec 2 vitres pour l'oxyde de grille |

Une tranche vierge suffit pour 256 transistors, contre 64 siliciums au four à diffusion : c'est le gain de la série.

## Puces par lots (livraison 6)

Une **boîte à wafers** (FOUP) porte 1 à 25 wafers identiques : même plan, même couche, mêmes défauts. L'atelier traite un wafer à la fois ; ici, tout le lot avance ensemble.

```
                    ┌──────────── une fois par couche (7 à 11) ───────────┐
                    ▼                                                     │
 wafers ─► chargeur ─► cellule de lithographie ─► îlot de procédés ───────┤
              ▲                                                           │ dernière couche
              └────────────── boîte vide ◄──────────── testeur de lots ◄──┘
                                                             └─► puces en boîtier, rebuts
```

| Machine | Cases | Alimentation | Durée, lot de 25 | Ce qu'on y met |
| --- | --- | --- | --- | --- |
| Chargeur de lots | 2 | 24 V, 96 W | 5 s | boîtes vides, wafers vierges |
| Cellule de lithographie | 3 | 48 V, 960 W | 25 s (5 s de réglage, puis 0,8 s par wafer) | une machine de lithographie de l'atelier, des masques, de la résine |
| Îlot de procédés | 3 | 48 V, 1 200 W | 25 s, quel que soit le nombre de wafers | gaz, dopants, fil de cuivre |
| Testeur de lots | 2 | 24 V, 240 W | 1 s par wafer, plus 0,5 s pour 20 puces | plan de la puce, boîtiers DIP ou QFP |

- **Finesse.** La machine de lithographie posée dans la cellule (aligneur, photorépéteur, scanner) donne le tier. Elle et les masques servent jusqu'au bout : les retirer en plein travail le met en pause.
- **Matières.** Une dose sert à quatre wafers, au lieu d'un seul à l'atelier. Un lot de 25 prend donc 7 doses par étape.
- **Propreté.** Les wafers ne quittent leur boîte que dans l'air filtré des machines : chaque étape compte pour une classe ISO de mieux que la pièce. La salle blanche reste utile, surtout aux tiers fins. La classe se lit aux deux ports, devant ou au-dessus (au plus propre), et le port le plus sale compte. La machine peut donc être posée dans la salle, ou encastrée dans son mur, façade vers l'intérieur.
- **Testeur.** Il traite un wafer après l'autre, avec le même tirage au sort que l'atelier. À court de boîtiers ou de place, il attend sans rien perdre.
- **À la main.** Un clic droit, boîte en main, rend ses wafers. Une boîte pleine ne s'empile pas.
- Une boîte n'est jamais poussée dans la machine voisine : le lot repasse par les mêmes machines, il faut choisir où il va. Un bras, un entonnoir ou le chariot s'en charge. Les puces du testeur, elles, sortent seules.

### Rail et chariot

Un **rail de plafond** (256 cases au plus, 2 à 6 blocs au-dessus des machines) et une **station** à un bout. Le chariot consomme 120 W sous 24 V, seulement en marche. Il roule à 4 m/s, accélère à 4 m/s² et lève à 2 m/s.

Il trouve seul ce qui est sous le rail : les ports des machines à lots, et les **réserves**, c'est-à-dire tout coffre ou inventaire. Il porte d'abord ce qui libère la boucle :

| Rang | Boîte | Où elle va |
| --- | --- | --- |
| 1 | lot fini | testeur |
| 2 | lot insolé | îlot de procédés |
| 3 | lot entamé | lithographie |
| 4 | boîte vide | chargeur |
| 5 | lot neuf | lithographie |

À rang égal, il prend la plus proche. Il choisit une machine équipée pour ce lot (bonne finesse, bon plan). S'il n'y en a pas, il sert quand même la première : son écran dit ce qui manque. Une boîte qu'aucune machine du rail n'attend part en réserve.

**Limite de lots.** Une boucle trop pleine se bloque : les îlots sont pleins de lots qui attendent la lithographie, elle-même pleine de lots qui attendent les îlots. Chaque machine a deux places, une à l'entrée et une à la sortie. Avec *n* îlots, il faut donc 2·n + 2 lots pour tout bloquer, et le chariot n'en laisse entrer que **2·n + 1**. `LotLoopTest` le vérifie par tirages au sort, et montre qu'un lot de plus peut bloquer. Sans îlot sous le rail, il n'y a pas de boucle, donc pas de limite.

- Un seul chariot par rail : deux stations sur le même rail s'arrêtent.
- Rail coupé : la boîte tombe là où elle est, et le chariot rentre. Zone non chargée : il attend au bord.
- Si sa boîte n'a plus de place nulle part, il la garde et le dit. Un coffre sous le rail l'évite.

### Commander des puces

Au poste de supervision, un **jeu de masques** à la place d'un plan : la commande compte alors des **wafers**, par lots de 25. Le chargeur ne remplit que des lots complets, la cellule prend les masques de la commande, et les wafers sont comptés finis au testeur.

- Sous un poste, le chariot ne porte que les lots des commandes en cours, et les boîtes vides. Un lot sans commande boucherait une machine. Avec `RUN`, il porte tout.
- En Manuel, un appui sur Cycle fait un transport.
- Un lot rangé dans une réserve du rail compte encore pour sa commande.

## Coût pour le serveur

Mesuré avec le chronomètre de NeoForge (`TimeTracker`) sur 392 ticks par bloc, en microsecondes. Un tick dure 50 000 µs.

| Installation | Moyenne par tick | Détail |
| --- | --- | --- |
| Usine de puces complète : 4 machines, chariot, poste | 30 µs | chariot 11, lithographie 6, poste 5 |
| Ligne de cartes complète : 6 machines, poste | 36 µs | placeuse 11, vague 9, four 7 |
| Ligne de composants passifs | 1,4 µs | |
| Bras robotisé qui travaille | 3,4 µs | |
| Moteur de convoyeur ; un convoyeur chargé | 2,3 µs ; 0,4 à 1,9 µs | |
| Pire cas : rail de 256 cases, 24 coffres pleins de lots tous différents, rien à livrer | 55 µs | pointe à 1,3 ms, à chaque relevé du rail |

Ce chronomètre ne compte pas le réseau d'énergie. Le tick entier du serveur de test, lui, compte tout (445 ticks par essai) :

| Dans l'arène | Tick moyen | 99 ticks sur 100 sous |
| --- | --- | --- |
| rien | 0,11 ms | 0,16 ms |
| usine de puces complète | 0,20 ms | 0,33 ms |
| ligne de cartes complète | 0,22 ms | 0,78 ms |
| pire cas du rail | 0,14 ms | 1,13 ms |

Trois règles tiennent ces chiffres :

- une machine au repos ne se calcule qu'un tick sur quatre ;
- le poste parcourt son réseau une fois par seconde, un moteur sa ligne deux fois par seconde ;
- le chariot au repos ne relève son rail que toutes les 0,5 s, et toutes les 1 s s'il n'y a rien à porter.

## Sources

- [US7833351](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/7833351) : taille des lots de procédé, comparée à celle des boîtes (FOUP). [US12286306](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/12286306) : transport par rail au plafond. [US12176232](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/12176232) : réserve de boîtes (stocker).
- [Structure et fabrication d'une résistance (ROHM)](https://www.rohm.com/electronics-basics/resistors/chip-resistor-structure) : plaque d'alumine, couches sérigraphiées puis cuites, mise en bande à la fin.
- [Tape casting (Wikipédia, en anglais)](https://en.wikipedia.org/wiki/Tape_casting) : la céramique coulée en bande des condensateurs.
- [US7923297](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/7923297) : de la tranche au boîtier, par sciage, collage, soudure des fils et moulage en résine.
- [Pull production (Lean Enterprise Institute)](https://www.lean.org/lexicon-terms/pull/) : ne refaire que ce qui a été pris.
- [Laser Direct Imaging (Sierra Circuits)](https://www.protoexpress.com/blog/laser-direct-imaging-sharp-precise-technology/) : le laser dessine le fichier directement sur la résine, sans film.
- [Cupric Chloride Process (Chemcut)](https://www.ondrovo.com/a/20221020-pcb-etching/Chemcut_Bulletin_8_Cupri_Chloride_Proces.pdf) : gravure au chlorure de cuivre et régénération du bain.
- [US6857828](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/6857828) : les perceuses à plusieurs broches percent des piles de quatre ou cinq panneaux. [US6960050](https://patents.google.com/patent/US6960050) : portique sur une poutre en granit.
- [SMEMA (Wikipédia)](https://en.wikipedia.org/wiki/SMEMA) et [IPC/SMEMA 9851 (ANSI)](https://webstore.ansi.org/standards/ipc/ipcsmema98512007) : passage d'une carte d'une machine à l'autre.
- [Modeling an SMT Line to Improve Throughput](https://iconnect007.com/article/110962/modeling-an-smt-line-to-improve-throughput/110965/smt) : la placeuse est d'ordinaire le goulot ; 2 à 6 s pour passer un panneau.
- [Mixed Technology PCB Assembly (JLCPCB)](https://jlcpcb.com/blog/mixed-technology-pcb-assembly-combining-smt-and-tht) : refusion d'abord, traversants et vague ensuite.
- [Solder Melting Point Guide (JLCPCB)](https://jlcpcb.com/blog/solder-melting-point-guide) : fusion et pic du SAC305.
