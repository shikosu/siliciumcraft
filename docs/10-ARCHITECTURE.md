# 10 — Architecture logicielle

Le mod se découpe en trois couches. **Règle d'or : les moteurs de simulation ne dépendent pas de Minecraft.** On peut donc les développer et les tester dès la phase 0, sans lancer le jeu.

## Couches

```
┌──────────────────────── CLIENT (joueur) ─────────────────────────┐
│  Éditeur électronique   Éditeur logique    Rendu et aperçu       │
│  schéma, sondes,        portes, bus,       simulation locale     │
│  oscilloscope           sous-circuits      d'aperçu              │
└───────────────────────────────┬──────────────────────────────────┘
                                │  paquets réseau : designs envoyés, états renvoyés
                                ▼
┌──────────────────── SERVEUR MINECRAFT · NeoForge ────────────────┐
│  Blocs et BlockEntities   Réseau d'énergie     Progression        │
│  cartes, châssis,         volts, ampères,      inventions, ères,  │
│  machines                 pont FE              recettes           │
└───────────────────────────────┬──────────────────────────────────┘
                                │  appels directs (le serveur fait autorité)
                                ▼
╔═══════════ CŒUR PUR JAVA · sans import Minecraft · JUnit ═════════╗
║  Solveur MNA            Moteur logique        Émulateur RV32I      ║
║  DC, transitoire,       événementiel,         assembleur, MMIO,    ║
║  Newton                 délais, f_max         certification        ║
╚═══════════════════════════════════════════════════════════════════╝
```

Le client utilise le même cœur, mais **uniquement pour l'aperçu** dans les éditeurs.

Une exception, limitée au son (D121) : **le client calcule le son** du synthé (`15-AUDIO.md`). Le serveur garde les plans, les boutons, les cordons et les notes. Rien dans le monde ne dépend de ce que le client a calculé.

## Arborescence des paquetages (proposition)

```
eu.teovidal.siliciumcraft
├── SiliciumCraft.java            classe @Mod, point d'entrée
├── registry/                     ModBlocks, ModItems, ModBlockEntities, ModMenus,
│                                 ModDataComponents, ModCreativeTabs
├── sim/                          ⚠ AUCUN import net.minecraft / net.neoforged
│   ├── analog/                   Circuit, Node, Component (sealed), Resistor, Capacitor,
│   │                             Diode, Mosfet, Bjt, MnaSolver, TransientSolver
│   ├── logic/                    Netlist, Gate, Signal, EventSimulator, TimingAnalyzer
│   ├── invention/                InventionBench, InventionReport, TruthTable, LogicFamily
│   ├── sheet/                    géométrie d'une feuille (grille, fils, connexions, historique),
│   │                             commune aux deux éditeurs
│   ├── schematic/                SchematicDesign, ComponentCatalog, CircuitExtractor,
│   │                             DesignValidator, ErcChecker, PreviewSession (décision D31)
│   ├── board/                    BoardDesign, LogicBoard, AnalogBoard, Pinout, PartsList, Fingerprint
│   ├── silicon/                  Lithography, DieReport, ChipYield, CleanAir, RoomScanner
│   ├── cpu/                      Rv32iCore, Decoder, Memory, MmioBus, Assembler
│   ├── grid/                     GridSolver (réseau d'énergie du monde)
│   ├── audio/                    son à partir des circuits (phase 9) : écoute de l'éditeur, banc audio,
│   │                             moteur rapide à 48 kHz, montages d'exemple
│   ├── scope/, dsp/              oscilloscope (acquisition, déclenchement, mesures) et FFT
│   ├── curves/                   diagramme de Bode et courbes I-V : réglages, calcul interruptible
│   ├── display/                  afficheur 7 segments et matrice de LED : courant, luminosité
│   ├── challenge/                défis notés : bancs, mesures, empreinte d'un circuit, classement ;
│   │                             reference/ dessine la solution de référence de chacun
│   └── industry/                 Belt (pièces d'un convoyeur), ArmPose (cinématique du bras),
│                                 ControlPins (connecteur RUN, SEL, READY…), PanelLayout, SolderHeater,
│                                 ProductionOrder (commande de N cartes), HoistTrip (trajet du chariot),
│                                 LotLoop (lots dans la boucle, sans interblocage)
├── design/                       Codecs des designs
│   ├── SchematicCodecs           pour SchematicDesign, qui est dans sim/schematic
│   ├── LogicDesign               circuit logique (portes, bus, sous-circuits)
│   ├── DesignRef                 nom + empreinte (pour masques, plaques, wafers)
│   └── SiliconCodecs             MaskSet, WaferState, SiliconChip
├── block/                        blocs et BlockEntities (PCB, châssis, machines, câbles)
│   └── industry/                 convoyeur, moteur, aiguillage, capteur, bras robotisé ; AssemblyMachineBlock
│                                 (machines de ligne), TunnelMachineBlockEntity (celles à tapis),
│                                 SeriesLineBlockEntity (composants en série), PodMachineBlockEntity
│                                 (machines à lots de wafers), HoistDockBlock, RailNetwork (chariot),
│                                 SupervisionStationBlock, SupervisionNetwork
├── fabrication/                  MachineProcess : ce que fait chaque machine ; MachineRecipes : le
│                                 catalogue de leurs recettes, calculé en les faisant tourner
├── certification/                registre des processeurs certifiés (SavedData), fil de calcul des essais
├── challenge/                    essais du banc de défis, classements (SavedData), carnet du joueur
├── cleanroom/                    CleanRoomManager, détection des pièces et état de l'air
├── energy/                       GridNetwork, pont FE (IEnergyStorage)
├── progression/                  inventions par joueur (data attachments), ères
├── quest/                        pose du livre de quêtes dans config/ftbquests, message d'accueil ; QuestReader
│                                 est la seule classe, hors tests, qui connaisse FTB Quests (D116)
├── network/                      payloads (CustomPacketPayload) + handlers
├── menu/                         AbstractContainerMenu des machines
├── sound/                        quel bloc fait quel bruit (MachineSound), combien de voix (VoiceBudget)
├── client/                       ⚠ chargé côté client seulement
│   ├── screen/                   écrans des machines, ElectronicEditorScreen, LogicEditorScreen
│   ├── render/                   BlockEntityRenderers : pièces des convoyeurs, segments du bras, panneaux et
│   │                             outils des machines de ligne, chariot et ses sangles
│   ├── tutorial/                 tutoriels Ponder (D86) : les scènes, écrites avec Director ; les décors,
│   │                             décrits par Stage ; element/ dessine courant, mesures et schémas
│   ├── sound/                    boucles des machines autour du joueur (D119)
│   └── jei/                      greffon JEI ; aucune autre classe ne doit importer ce paquetage (D85)
└── datagen/                      recettes, modèles, traductions, loot tables
    └── quest/                    contenu du livre de quêtes, une classe par chapitre
```

## Écrire un tutoriel

1. Ajouter un `Tutorial` à la liste d'une classe `…Tutorials` : identifiant, rayon, titres, décor (`Stage`), items concernés, script. Le premier item est le sujet principal ; les autres montrent aussi la scène, après les leurs.
2. Écrire le script avec `Director` (`reveal`, `lay`, `current`, `meter`, `say`, `tip`, `warn`…). Il **programme** des instructions que Ponder rejoue : un élément se crée donc au moment de la lecture, jamais avant. Pour une machine, partir de `Workshop`.
3. Lancer `./gradlew runData` : il écrit les décors (`assets/siliciumcraft/ponder/*.nbt`) et les textes des deux langues. Il refuse un texte de plus de 150 caractères et un bloc sans tutoriel.

La caméra voit les faces **nord** et **ouest**. Les bulles s'ouvrent vers la droite : placer le sujet à gauche, et laisser le sol libre à sa droite. Dans un texte, écrire `%%` pour « % ».

## Écrire une quête

1. Dans la classe du chapitre (`datagen/quest/…Quests`), ajouter `Quest.at(x, y, "nom", icône)`, puis `title`, `after` (ce qui précède : `"nom"`, ou `"chapitre.nom"` dans un autre chapitre), une ou plusieurs tâches (`own`, `achieve`, `read`) et `text`. `socket` écrit la tension et la puissance d'une machine d'après ses constantes.
2. Dans un texte, une ligne vide sépare deux paragraphes. Un paragraphe qui commence par `+` est une astuce, `!` un danger, `>` la suite.
3. Lancer `./gradlew runData`. Il refuse une dépendance inconnue, une boucle, un chemin qui passe par un détour ou un texte trop long.

**Ne jamais changer le nom d'une quête publiée** : son identifiant en est tiré, et la progression des joueurs est rangée sous cet identifiant.

FTB Quests lit le livre dans `config/ftbquests/quests`, et le réécrit à sa façon après l'avoir chargé. Le mod garde donc à côté les empreintes de ce qu'il a posé, relevées après cette réécriture : il met à jour un livre intact, et ne touche jamais à un livre modifié.

## Flux d'un design

```
 1. Le joueur édite         2. Il valide           3. Le serveur vérifie      4. Stockage
 (client, aperçu local) ──► payload SaveDesign ──► (taille, composants  ──► data component
                                                    possédés, inventions)    de l'item « plan »
                                                                                   │
 7. La carte tourne ◄── 6. Elle est posée ◄── 5. Fabrication (PCB / puce) ◄────────┘
 (BoardManager,            (BlockEntity copie
  serveur)                  le design)
```

## Fils d'exécution

| Où | Quoi | Fil |
| --- | --- | --- |
| Serveur | Cartes logiques dans le monde | Fil serveur, budget d'événements par tick |
| Serveur | Cartes analogiques dans le monde | Fil dédié (`BackgroundBoards`), 25 ms par tick ; résultat publié au tick suivant (D40) |
| Serveur | Ordinateurs dans le monde | Fil dédié (`BackgroundBoards`), 4 millions d'instructions par tick, réglable (D59) |
| Serveur | Compilation d'un plan en carte | Fil dédié (`BoardCompiler`) |
| Serveur | Banc d'invention, banc de certification, banc de défis (calcul long) | Pool de fils dédié ; résultat rapatrié sur le fil serveur |
| Serveur | Assemblage d'un texte source | Fil dédié (`PlayerTaskQueue`), un travail à la fois par joueur |
| Client | Aperçu de simulation dans l'éditeur | Fil dédié ; l'écran lit le dernier instantané |
| Client | Écoute d'un schéma (phase 9, en cours) | Fil à part ; le son est joué quand le calcul est fini |

Règle : **on ne touche jamais au monde (`Level`) depuis un autre fil que le fil serveur.**

## Sécurité multijoueur

- Le serveur ne fait jamais confiance au client : un design reçu est revalidé (taille max, composants réellement débloqués, pas de récursion).
- Tailles plafonnées : nombre de composants, nombre de nœuds, profondeur de hiérarchie, taille d'un programme ROM.
- Toute simulation a un budget borné (itérations, événements, instructions).
- Un programme envoyé est un fichier : débit limité, taille vérifiée avant toute allocation, contenu analysé par le serveur. L'item ne porte qu'un renvoi (`BlobRef` : empreinte, taille, nom), le contenu est dans `BlobStore`.
