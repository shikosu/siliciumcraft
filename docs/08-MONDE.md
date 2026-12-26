# 08 — Interaction avec le monde

Une carte fabriquée s'utilise de deux façons : posée comme un **bloc à broches**, ou insérée dans un **châssis**. Dans les deux cas, c'est le serveur qui exécute sa simulation pendant le tick du bloc.

## Bloc à broches

```
                      DESSUS : signaux
                             │
              ┌──────────────┴──────────────┐
  GAUCHE :    │                             │    DROITE :
  signaux ────┤          CARTE PCB          ├─── signaux
              │   (l'AVANT regarde celui    │
              │    qui l'a posée : signaux) │
              └──────────────┬──────────────┘
                             │
                      DESSOUS : signaux        ARRIÈRE : alimentation (VCC, GND)
```

- Dans l'éditeur, chaque port du design est assigné à une **face** (cinq faces de 32 conducteurs, D39) et à un **rang** sur cette face. L'arrière est réservé à l'alimentation.
- **Câble simple** : 1 signal. **Câble de bus** : 8, 16 ou 32 conducteurs pour relier deux cartes. Deux cartes accolées se touchent directement par leurs broches.
- Deux sorties opposées sur un même conducteur sont en **conflit** : le bus vaut X, la carte fume et consomme 50 mA de plus. Un clic au multimètre sur un câble affiche la valeur du bus.
- Les broches **VCC/GND** se branchent sur le réseau d'énergie (`03-ENERGIE.md`). Sans alimentation correcte, la carte ne fonctionne pas, ou de façon erratique si la tension est trop basse.
- **Chunk déchargé** : la simulation se met en pause et son état (tensions des condensateurs, registres, mémoire) est sauvegardé avec la BlockEntity.

## Compatibilité redstone

| Sens | Conversion |
| --- | --- |
| Redstone → broche | Niveau L (0–15) → tension V = (L / 15) × VCC |
| Broche logique → redstone | 1 → niveau 15, 0 → niveau 0 |
| Broche analogique → redstone | Niveau = arrondi de 15 × V / VCC (la redstone sert de CAN 4 bits) |

Sur une **carte à tubes**, VCC est remplacé par 5 V dans ce tableau et sur les bus : aucune haute tension ne sort d'une carte. C'est au joueur d'abaisser la tension d'anode avec un pont diviseur. Sur une **carte à relais**, chaque sortie est ramenée à la masse par 1 MΩ, sinon un contact ouvert laisserait la broche en l'air.

Une carte s'entend aussi : un relais claque quand son armature bouge, un buzzer sonne à la fréquence de son signal.

Une carte peut ainsi remplacer un montage redstone entier, et un capteur vanilla (comparateur, capteur de lumière, détecteur) devient une entrée analogique.

## Capteurs et convertisseur 8 bits

Une carte analogique peut porter une **photorésistance** ou une **thermistance** (`04` §5). Elle mesure à la place de son bloc, deux fois par seconde (`AmbientReader`). Une sortie réglée sur « CAN 8 bits » envoie la tension en nombre sur un bus.

**Lumière** : le niveau de lumière du bloc (ciel selon l'heure et le temps, ou torches), de 0 à 15.

| Niveau | 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| lux | 0 | 0,1 | 0,2 | 0,5 | 1 | 2 | 5 | 10 | 20 | 50 | 100 | 150 | 250 | 500 | 1 000 | 10 000 |

**Température** : °C = 5 + 20 × température du biome (plaine 21 °C, désert 45 °C, plaine enneigée 5 °C) ; 60 °C dans le Nether ; −0,1 °C par bloc au-dessus de Y = 80. S'ajoutent le bloc le plus chaud et le bloc le plus froid à 2 blocs au plus, leur effet divisé par la distance.

| Bloc | Lave | Feu | Feu de camp allumé | Magma | Four allumé | Glace | Neige |
| --- | --- | --- | --- | --- | --- | --- | --- |
| °C au contact | +60 | +50 | +40 | +30 | +25 | −15 | −8 |

## Châssis

Le châssis est un bloc-machine à N emplacements, reliés par un **fond de panier** :

```
┌───────────────────────── CHÂSSIS ─────────────────────────┐
│  [ALIM]   [CPU]    [RAM]    [ROM]    [E/S]    [ vide ]    │
│    │        │        │        │        │                  │
│  ══╪════════╪════════╪════════╪════════╪═══  bus d'adresses │
│  ══╪════════╪════════╪════════╪════════╪═══  bus de données │
│  ══╪════════╪════════╪════════╪════════╪═══  horloge, reset │
│  ══╧════════╧════════╧════════╧════════╧═══  VCC, GND       │
└───────────────────────────────────────────────────────────┘
```

C'est le format naturel de l'ordinateur RV32I en fin de jeu. Le joueur améliore sa machine carte par carte, comme un vrai rack. Le châssis expose vers l'extérieur les broches de sa carte E/S.

Le châssis a **6 emplacements libres**, et accepte au plus une carte de chaque sorte :

| Carte | Puces à monter | Rôle |
| --- | --- | --- |
| Alimentation | aucune | Obligatoire |
| CPU | 1 processeur | Obligatoire ; fixe la fréquence avec les mémoires |
| RAM | 4 puces RAM 8 bits identiques | Une puce par octet du bus de 32 bits |
| ROM | 4 puces ROM 8 bits identiques | Porte le programme, écrit par le graveur de ROM |
| E/S | aucune | Porte les cinq ports, la liaison du terminal et le compteur. Sans elle, le programme s'arrête dès qu'il accède à cette zone (erreur de bus) |

- Les puces se montent sur la carte dans la grille de fabrication. Une carte montée, placée seule dans la grille, rend ses puces ; une carte ROM y perd son programme.
- L'horloge tourne à la plus haute fréquence que permettent le processeur et les mémoires : `T = max(cœur, cœur → ROM, cœur → RAM, cœur → ROM → RAM)`, avec 5 % de marge.
- **Retirer ou changer une carte arrête l'ordinateur et efface sa RAM**, comme sur un vrai rack. Une coupure de courant de moins de 1 s ne l'efface pas.

- La puce processeur est celle de référence, ou un processeur du joueur **certifié** (`09-CPU-RV32I.md`). Sans certificat, le châssis le signale et ne démarre pas.

## Sons des machines

Une machine s'entend quand elle travaille, et seulement là (décision D119). Le serveur n'envoie rien : le client regarde quels blocs sont allumés autour du joueur.

| Son | Machines |
| --- | --- |
| Ventilateur | filtre de salle blanche, châssis |
| Rouleaux | convoyeur, aiguillage |
| Broche | perceuses, dépaneleuse |
| Scie | scie à wafers |
| Arc | four à arc |
| Four | presse, four à diffusion, tireuse, four à refusion, machine à vague |
| Bouillonnement | station et ligne de gravure |
| Fer à souder | station de soudure |
| Tête de pose | sérigraphe, placeuse, inséreuse, lignes de composants, testeurs, graveur de ROM |
| Lithographie | aligneur par contact, photorépéteur, scanner à excimère, cellule de lithographie |
| Bobineuse | bobineuse, tréfileuse, embobineuse |
| Pompe à vide | pompe à vide, station et îlot de procédés |
| Servomoteurs | bras robotisé, chargeur de lots |
| Roulement | chariot de plafond ; le son suit le chariot |

- **Voix** : quatre fois par seconde, on garde les machines les plus proches, 2 au plus par son et 10 en tout. Relever 401 machines prend 24 µs (mesuré en 2026-12).
- **Fondus** de 8 ticks : un son coupé net claque.
- **Portée** : 8 blocs pour un convoyeur, jusqu'à 16 pour le four à arc.
- Le volume se règle avec « Blocs » dans les options du jeu, et chaque son a son sous-titre.

## Interaction avec les autres mods

- **Énergie** : par le pont FE (`03-ENERGIE.md`).
- **JEI** (facultatif, D85) : une page par machine, avec les quantités, la durée, la tension et la puissance ; le montage des cartes ; une page d'aide pour les plans, la fiche d'invention, la bande et le wafer. Un clic sur la barre de progression d'une machine ouvre ses recettes.
- **Objets** : les entonnoirs, tapis et tuyaux des autres mods passent par la capability standard. Il n'y a pas de commande par Create ou CC:Tweaked (D89) ; les machines industrielles s'automatisent avec les cartes du joueur (`14-INDUSTRIE.md`).

## Implémentation (pistes)

- `PcbBlock` + `PcbBlockEntity` : contient le design (data component copié de l'item) et l'état de simulation.
- Pas de `BlockEntityTicker` : le `BoardManager` fait avancer toutes les cartes ensemble à la fin du tick. Toutes lisent leurs entrées (redstone, bus), toutes calculent, puis toutes écrivent leurs sorties ; un voisin n'est prévenu que si une sortie a changé.
- `SignalNetworks` range les câbles de bus en réseaux, comme `GridManager` pour l'énergie. Une carte en pause ou un bus en partie déchargé fige tout ce qui lui est relié, de proche en proche.
- Méthodes redstone du bloc : `isSignalSource`, `getSignal`, `getDirectSignal`. L'état des sorties est mis en cache dans la BlockEntity pour éviter de simuler pendant les requêtes de voisinage.
