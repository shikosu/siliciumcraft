# 02 — Progression par ères

La progression suit l'histoire réelle de l'électronique en six ères. Chacune apporte ses composants, sa tension d'alimentation et ses machines. **L'ère 3 est le pivot** : la première porte inventée avec des transistors ouvre l'éditeur logique.

```
┌─────────────────────────────────────────────────────────────┐
│ Ère 0 · Électricité de base                                 │
│ Dynamo, fil de cuivre, interrupteur, lampe, multimètre      │
└──────────────────────────────┬──────────────────────────────┘
                               ▼
┌─────────────────────────────────────────────────────────────┐
│ Ère 1 · Relais électromécaniques                            │
│ Électroaimant, relais, logique câblée, horloges lentes      │
└──────────────────────────────┬──────────────────────────────┘
                               ▼
┌─────────────────────────────────────────────────────────────┐
│ Ère 2 · Tubes à vide                                        │
│ Diode et triode à vide, amplification, redressement         │
└──────────────────────────────┬──────────────────────────────┘
                               ▼
╔═════════════════════════════════════════════════════════════╗
║ Ère 3 · Transistors discrets              ★ PIVOT           ║
║ Silicium dopé, BJT, MOSFET → portes inventées               ║
║ → débloque l'ÉDITEUR LOGIQUE                                ║
╚══════════════════════════════╤══════════════════════════════╝
                               ▼
┌─────────────────────────────────────────────────────────────┐
│ Ère 4 · Circuits intégrés                                   │
│ Wafers, photolithographie, puces logiques et mémoires       │
└──────────────────────────────┬──────────────────────────────┘
                               ▼
┌─────────────────────────────────────────────────────────────┐
│ Ère 5 · Processeurs                                         │
│ CPU RV32I de référence, châssis, terminal, certification    │
└─────────────────────────────────────────────────────────────┘
```

## Détail par ère

| Ère | Composants (éditeur électronique) | Tension typique | Machines clés | Débloque |
| --- | --- | --- | --- | --- |
| 0 · Électricité | Résistance, interrupteur, source (pile), voltmètre, ampèremètre. Dans le monde : dynamo, câble, lampe | 12 V | Dynamo à manivelle, tréfileuse (fil de cuivre, câble de puissance), accumulateur, disjoncteur | Éditeur électronique (version basique) |
| 1 · Relais | Bobine, relais inverseur, condensateur, buzzer | 12 V | Bobineuse | Automatismes : temporisation, mémoire, oscillateur, contacteur de puissance |
| 2 · Tubes | Diode et triode à vide, transformateur, condensateur haute tension | 250 V, fabriqués sur la carte à partir du 12 V | Pompe à vide | Amplification, redressement |
| 3 · Transistors | Diode Si, Zener, LED, BJT NPN/PNP, MOSFET N/P, potentiomètre, photorésistance et thermistance (établi, avec silicium ou aluminium) ; condensateur polarisé et JFET (audio) | 5 V ; ±12 V sur la carte (audio) | Four à diffusion (dopants, silicium et fil → diodes et transistors), banc de test | **Invention des portes**, éditeur logique, PCB |
| 4 · CI | Régulateur 5 V et AOP ; AOP audio et OTA ; quartz et puces (éditeur logique) | 5 V ; ±12 V sur la carte (audio) | Chaîne silicium (6 machines), salle blanche | Puces sur mesure, mémoires |
| 5 · CPU | CPU, ROM, RAM, carte d'E/S | 5 V | Châssis, terminal, banc de certification | Ordinateur programmable |

## Afficheurs

L'afficheur 7 segments (8 DEL, 1 résistance) et la matrice 8×8 (6 DEL, 2 NMOS, 1 résistance) s'ouvrent avec la DEL, en ère 3, et les portes logiques. Ils demandent 12 V et donnent une raison de construire un décodeur et un registre (`08-MONDE.md`). Ils ont leur chapitre de quêtes, « Afficheurs », dans le groupe « À côté ».

## Branche audio

Le synthé modulaire (`15-AUDIO.md`) est une branche **facultative** : aucune ère n'en dépend. Chaque pièce arrive à son ère, et les semi-conducteurs sortent des machines du mod (D151, D152) :

| Pièce | Fabrication | Ère |
| --- | --- | --- |
| Haut-parleur, jack, câble audio, clavier, bloc haut-parleur | établi : bobine, fil, fer, papier, planches | 1 |
| Condensateur polarisé | établi, avec l'aluminium du four à arc | 3 |
| JFET N et P | four à diffusion | 3 |
| AOP audio, OTA | plan de puce et chaîne du silicium | 4 |
| Rack | établi, avec un AOP, audio ou non | 4 |

## Défis notés

Le **banc de défis** (`17-DEFIS.md`) est une seconde branche **facultative**, ouverte dès le multimètre (ère 0) et sans fin : seize énoncés, du pont diviseur à l'unité de calcul d'un processeur, avec un record et un classement par mesure. Il ne donne que de l'expérience et des progrès.

## Progrès en jeu

L'onglet **SiliciumCraft** de l'écran des progrès (touche L) montre cet ordre au joueur : 39 progrès, du lingot de cuivre au processeur dessiné porte par porte. Ils ne donnent rien et ne bloquent rien.

- La plupart s'obtiennent en ayant l'item. Les autres viennent d'une **étape** (`Milestone`) : lampe allumée, porte validée, carte en service, relais qui claque, tubes chauds, composant grillé, programme lancé, processeur certifié, défi réussi.
- Un bloc n'a pas de propriétaire : une étape franchie par un bloc compte pour tous les joueurs à moins de 32 blocs.
- L'arbre et ses textes sont dans une seule table, `ModAdvancements`.

## Livre de quêtes

Avec **FTB Quests** installé, le mod fournit un livre de quêtes (D116) : 132 quêtes en treize chapitres, en français et en anglais. Il répond à trois questions : par quoi commencer, où l'on va, et par quel chemin.

| Chapitres | Contenu |
| --- | --- |
| Par où commencer | La carte du mod : une étape par ère, de la première lampe au processeur dessiné. Chaque étape renvoie au chapitre qui la détaille |
| Un par étape | Courant, cartes, relais, tubes, transistors, portes, puces, ordinateur : objet par objet, avec la tension et la puissance de chaque machine |
| Le synthé modulaire | À côté des ères : du premier haut-parleur au séquenceur |
| Les afficheurs | À côté des ères : des 7 segments à la matrice |
| Les défis | À côté des ères : le banc de défis, ses mesures et son classement |
| L'usine | De l'atelier à la production en série |

- **Cercle** : une étape. **Engrenage** : un moment clé. **Losange** : un détour, dont rien ne dépend.
- Les quêtes **ne bloquent rien** : ce qui est fait en avance compte. Elles se valident seules, en ayant l'objet ou en obtenant un progrès ; seules les pages à lire se cochent à la main.
- Elles ne donnent que de l'expérience (10 points, 50 pour un moment clé), jamais d'objet.
- Au premier passage d'un joueur dans un monde, un message propose d'ouvrir le livre.
- Un test retire tour à tour chaque objet du livre et vérifie qu'une quête ne demande jamais un objet que son chemin n'a pas annoncé.

Sans FTB Quests, l'arbre des progrès guide seul le joueur.

## Tutoriels en jeu

Chaque bloc a au moins un **tutoriel animé** : une petite scène en 3D qui se monte toute seule, avec le courant qui circule, les mesures du multimètre et des textes courts (D86). Il y en a 71, rangés en sept rayons : énergie, conception, composants, cartes, silicium, ordinateur, industrie.

| Pour ouvrir | Geste |
| --- | --- |
| depuis un item | pointer l'item et garder la touche « ponder » enfoncée (Z sur un clavier AZERTY, réglable) |
| depuis une machine | bouton « ? » en haut à droite de sa fenêtre |

- **Un tutoriel ne doit pas mentir** : tension, puissance et durée d'une machine viennent de `MachineKind`, et les circuits dessinés passent dans les vrais moteurs pendant les tests. Les autres chiffres sont écrits dans les textes : les relire quand on change une valeur du jeu.
- Toutes les machines s'expliquent dans le même ordre : leur rôle, leur prise, ce qu'on y met, leur travail, ce qui en sort.
- Blanc : explication. Vert : astuce. Rouge : danger ou erreur fréquente.

## Principes d'équilibrage

- **Chaque ère rend la précédente obsolète en partie, pas en totalité.** Le relais reste utile pour commuter de fortes puissances, et les tubes pour les hautes tensions.
- **Le coût monte avec la densité**, pas avec la quantité de grind : une puce CMOS coûte cher à fabriquer la première fois, mais son coût marginal est faible.
- **Pas de saut d'ère par craft** : on passe à l'ère suivante en inventant ou en fabriquant quelque chose de nouveau, jamais en achetant un « livre ».

## Décision liée

- Les relais et les tubes ne donnent pas de portes dans l'éditeur logique avant l'ère 3 (décision D21, `13-DECISIONS.md`). Leurs circuits se soudent sur une carte et fonctionnent dans le monde.
