# CLAUDE.md — SiliciumCraft

Ce fichier donne à Claude (Claude Code) le contexte du projet. À lire en entier avant toute modification du code.

## Le projet en bref

SiliciumCraft est un mod Minecraft **1.21.1** pour **NeoForge**. En survie, le joueur réinvente l'électronique, du relais jusqu'à un processeur **RISC-V RV32I** :

- un **éditeur électronique** (composants discrets, simulation DC + transitoire par analyse nodale modifiée, MNA) ;
- un **éditeur logique** (portes inventées, bus, sous-circuits, simulation événementielle) ;
- une **mécanique d'invention** : une porte n'existe dans l'éditeur logique qu'après avoir été câblée avec des transistors et validée par un banc de test ;
- une **chaîne de fabrication** (PCB, puis puces de silicium) ;
- un **réseau d'énergie** en volts et ampères, avec un pont vers le FE.

La conception complète est dans `docs/`. En cas de doute sur un comportement, la doc fait foi. Si elle est muette ou contradictoire, **demander avant d'inventer**.

| Sujet | Fichier |
| --- | --- |
| Vision, décisions | `docs/01-VISION.md` |
| Ères technologiques | `docs/02-PROGRESSION.md` |
| Énergie | `docs/03-ENERGIE.md` |
| Solveur MNA | `docs/04-SIMULATION-ANALOGIQUE.md` |
| Invention des portes | `docs/05-INVENTION.md` |
| Éditeur et moteur logiques | `docs/06-SIMULATION-LOGIQUE.md` |
| Fabrication | `docs/07-FABRICATION.md` |
| Blocs, redstone, châssis | `docs/08-MONDE.md` |
| CPU RV32I | `docs/09-CPU-RV32I.md` |
| Architecture du code | `docs/10-ARCHITECTURE.md` |
| Environnement de dev | `docs/11-SETUP.md` |
| Feuille de route | `docs/12-ROADMAP.md` |
| Décisions et questions ouvertes | `docs/13-DECISIONS.md` |
| Industrie, production à la chaîne | `docs/14-INDUSTRIE.md` |
| Audio analogique, synthé modulaire | `docs/15-AUDIO.md` |
| Montages de modules à OTA et JFET | `docs/16-MODULES-AUDIO.md` |
| Défis notés et classement | `docs/17-DEFIS.md` |
| Glossaire | `docs/GLOSSAIRE.md` |

**Phase actuelle : après la phase 10.** Les phases 0 à 10 sont codées ; l'équilibrage en survie et la préparation d'une publication restent à faire (voir `docs/12-ROADMAP.md`).

## Stack technique

| Élément | Version / choix |
| --- | --- |
| Minecraft | 1.21.1 |
| Loader | NeoForge 21.1.x (voir `gradle.properties`) |
| Plugin Gradle | ModDevGradle (MDK officiel 1.21.1) |
| Java | 21 |
| Mappings | Parchment |
| Tests | JUnit 5 |
| Mod ID | `siliciumcraft` (définitif, décision D18 ; seul le nom affiché peut changer) |
| Paquetage racine | `eu.teovidal.siliciumcraft` |

## Commandes

```bash
./gradlew build            # compile et produit le jar dans build/libs
./gradlew test             # tests JUnit (moteurs de simulation, codecs)
./gradlew runGameTestServer # tests en jeu (GameTests), sur un serveur sans affichage
./gradlew runClient        # lance le client de développement
./gradlew runServer        # lance un serveur dédié de développement
./gradlew runData          # data generation (recettes, modèles, traductions)
```

Avant de déclarer une tâche terminée : `./gradlew test` doit passer, et `./gradlew build` aussi si du code Minecraft a été touché.

## Règles d'architecture (non négociables)

1. **Le paquetage `sim` n'importe jamais `net.minecraft` ni `net.neoforged`.** Il contient `sim.analog` (MNA), `sim.logic` (événementiel), `sim.cpu` (RV32I), `sim.audio` (son, phase 9), et depuis la phase 10 `sim.scope` et `sim.dsp` (oscilloscope, FFT), `sim.curves` (Bode, courbes I-V), `sim.display` (afficheurs) et `sim.challenge` (défis notés). Il doit compiler et se tester sans le jeu.
2. **Le serveur fait autorité.** Il stocke les designs et exécute les cartes du monde. Le client ne simule que pour l'aperçu dans les éditeurs, et n'envoie jamais un résultat de simulation que le serveur croirait sur parole. Une exception, limitée au son : le client calcule le son du synthé (D121).
3. **Unités SI partout dans `sim`** : volts, ampères, ohms, farads, henrys, secondes, en `double`. Pas de conversion implicite. Les constantes portent leur unité dans le nom : `R_INT_OHM`, `DT_S`.
4. **Les designs sont des données**, sérialisées par `Codec` / `StreamCodec`. Ils sont stockés en data components sur les items (pas de NBT brut sur les items depuis la 1.20.5).
5. **Budget de performance** : aucune simulation ne doit dépasser son budget par tick. Toute boucle de simulation a un plafond d'itérations et une sortie propre (état « non convergé » remonté, jamais de boucle infinie).
6. **Pas de dépendance ajoutée** sans le noter dans `docs/13-DECISIONS.md`. Pas de code copié depuis un projet GPL (par ex. Falstad CircuitJS) : le mod est sous LGPL-3.0 (D183), moins stricte que la GPL. S'en inspirer seulement. Toute reprise d'un autre projet se note dans le tableau des licences du `README.md`.

## Pièges NeoForge 1.21.1

- `new ResourceLocation(ns, path)` n'existe plus : utiliser `ResourceLocation.fromNamespaceAndPath(MODID, path)`.
- Les capabilities ne sont plus `Capability<T>` / `LazyOptional` (API Forge). On les enregistre via `RegisterCapabilitiesEvent`, par exemple `Capabilities.EnergyStorage.BLOCK` pour le FE.
- Les paquets réseau implémentent `CustomPacketPayload` et s'enregistrent dans `RegisterPayloadHandlersEvent`.
- Le fichier de métadonnées est `META-INF/neoforge.mods.toml`, pas `mods.toml`.
- Le constructeur de la classe `@Mod` reçoit `IEventBus` et `ModContainer`.
- Méfiance envers les exemples trouvés en ligne : beaucoup visent Forge 1.20 ou NeoForge 1.20.x. Vérifier dans la [doc NeoForge 1.21.1](https://docs.neoforged.net/docs/1.21.1/gettingstarted/) en cas de doute, et le dire si une API est incertaine.

## Conventions de code

- **Identifiants en anglais** (classes, méthodes, variables), **commentaires et Javadoc en français**.
- Java 21 moderne : `record` pour les données immuables (nœuds, résultats de solveur), `sealed interface` pour les familles fermées (types de composants), `switch` à motifs.
- Une classe = une responsabilité. Les modèles de composants (`Resistor`, `Capacitor`, `Diode`, `Mosfet`…) implémentent une interface commune `Component` avec `stamp(...)` (contribution à la matrice) et, s'ils ne sont pas linéaires, `linearize(...)`.
- Pas de nombre magique : toute constante physique ou de gameplay est nommée et commentée avec sa source ou son unité.
- Les registres NeoForge sont regroupés dans `registry/` (un fichier par type : `ModBlocks`, `ModItems`, `ModBlockEntities`, `ModMenus`, `ModDataComponents`).

## Tests

- Chaque modèle de composant a un test JUnit.
- Les résultats de référence viennent de **LTspice** : le circuit `.asc` correspondant est rangé dans `src/test/resources/ltspice/`, et la tolérance est écrite dans le test (en général 0,1 % en DC, 1 % en transitoire).
- Circuits de référence de la phase 0 : diviseur de tension, charge RC, redresseur à diode, inverseur CMOS (caractéristique de transfert et t_pd).

## Comment travailler avec Téo

Téo est étudiant en BUT GEII (1re année). Il connaît bien l'électronique (LTspice, KiCad, FPGA en VHDL/Verilog) et le C/C++/C#, mais **un peu seulement Java, et jamais le modding Minecraft**.

- Répondre **en français**, de façon pédagogique et structurée, étape par étape.
- **Expliquer le code bloc par bloc** : ce que fait chaque bloc et pourquoi. Pour une notion NeoForge vue pour la première fois (BlockEntity, Codec, Menu, payload…), l'expliquer brièvement à sa première apparition.
- Faire le parallèle avec C# quand ça aide (records ≈ `record`, interfaces scellées, génériques effacés à l'exécution en Java, contrairement à C#).
- Pour la simulation, donner les équations : stamps MNA, linéarisation, critères de convergence.
- **Signaler franchement les erreurs** dans son code, ses schémas ou ses calculs, sans détour.
- Faire de petits pas vérifiables : une modification → une compilation ou un test → on passe à la suite. Pas de gros refactor non demandé.
- Avant de toucher à un point marqué « question ouverte » dans `docs/13-DECISIONS.md`, demander.
- Après une décision prise en session, proposer de l'ajouter à `docs/13-DECISIONS.md`.
