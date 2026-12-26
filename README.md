# SiliciumCraft

> Réinvente l'électronique dans Minecraft, du premier relais jusqu'à ton propre processeur RISC-V.

**Minecraft 1.21.1 · NeoForge · Java 21** — statut : *phases 0 à 10 codées, équilibrage en survie à faire*

## Le concept

SiliciumCraft est un mod de progression survie. Le joueur ne craft pas des « puces » toutes faites : il les **conçoit**.

```
 Électricité ──► Relais ──► Tubes ──► Transistors ──► Circuits intégrés ──► Processeurs
   (ère 0)       (ère 1)    (ère 2)     (ère 3)            (ère 4)              (ère 5)
                                           │
                                           └─ 1re porte inventée → éditeur logique débloqué
```

- **Éditeur électronique** : schéma de composants discrets, simulé en DC et en transitoire (analyse nodale modifiée, comme SPICE), avec sondes, oscilloscope, diagramme de Bode et courbes I-V.
- **Invention** : une porte NAND n'existe que lorsque tu l'as câblée avec des transistors et qu'un banc de test a validé sa table de vérité. Ses caractéristiques (temps de propagation, consommation) sont celles de *ton* circuit.
- **Éditeur logique** : portes inventées, bus, sous-circuits réutilisables, analyse temporelle et fréquence maximale.
- **Fabrication** : PCB, puis chaîne silicium en six étapes (Czochralski, wafers, photolithographie…), avec un rendement qui dépend de la surface de la puce.
- **Processeur** : un CPU RV32I de référence, et la possibilité de faire certifier le tien. Programmes en assembleur ou en C, avec un débogueur.
- **Défis** : seize cahiers des charges mesurés sur un banc, avec un classement par serveur.
- **Énergie** : réseau en volts et ampères, câbles résistifs, disjoncteur, et pont vers le FE.

## Documentation

| Fichier | Contenu |
| --- | --- |
| [CLAUDE.md](CLAUDE.md) | Contexte et règles pour Claude Code |
| [docs/01-VISION.md](docs/01-VISION.md) | Vision, décisions, positionnement |
| [docs/02-PROGRESSION.md](docs/02-PROGRESSION.md) | Les six ères |
| [docs/03-ENERGIE.md](docs/03-ENERGIE.md) | Réseau d'énergie, pont FE |
| [docs/04-SIMULATION-ANALOGIQUE.md](docs/04-SIMULATION-ANALOGIQUE.md) | Solveur MNA |
| [docs/05-INVENTION.md](docs/05-INVENTION.md) | Banc de test et invention des portes |
| [docs/06-SIMULATION-LOGIQUE.md](docs/06-SIMULATION-LOGIQUE.md) | Éditeur et moteur logiques |
| [docs/07-FABRICATION.md](docs/07-FABRICATION.md) | Chaînes PCB et silicium |
| [docs/08-MONDE.md](docs/08-MONDE.md) | Blocs à broches, redstone, châssis |
| [docs/09-CPU-RV32I.md](docs/09-CPU-RV32I.md) | Émulateur, MMIO, certification |
| [docs/10-ARCHITECTURE.md](docs/10-ARCHITECTURE.md) | Architecture du code |
| [docs/11-SETUP.md](docs/11-SETUP.md) | Environnement de développement |
| [docs/12-ROADMAP.md](docs/12-ROADMAP.md) | Feuille de route |
| [docs/13-DECISIONS.md](docs/13-DECISIONS.md) | Journal des décisions, questions ouvertes |
| [docs/14-INDUSTRIE.md](docs/14-INDUSTRIE.md) | Production à la chaîne |
| [docs/15-AUDIO.md](docs/15-AUDIO.md) | Audio analogique, synthé modulaire |
| [docs/16-MODULES-AUDIO.md](docs/16-MODULES-AUDIO.md) | Montages de modules à OTA et JFET |
| [docs/17-DEFIS.md](docs/17-DEFIS.md) | Défis notés et classement |
| [docs/GLOSSAIRE.md](docs/GLOSSAIRE.md) | Glossaire |

## Démarrage rapide (développement)

```bash
git clone <url-du-depot>
cd siliciumcraft
./gradlew test        # tests des moteurs de simulation
./gradlew runClient   # lance Minecraft avec le mod
```

Prérequis : JDK 21. Détails dans [docs/11-SETUP.md](docs/11-SETUP.md).

## Licence

Copyright (C) 2026 shikosu

SiliciumCraft est un logiciel libre, sous licence **GNU LGPL version 3** ([COPYING.LESSER](COPYING.LESSER), qui complète la GPL version 3, [COPYING](COPYING)). Il est fourni sans aucune garantie. En bref : chacun peut l'utiliser, le modifier et le redistribuer, addons et modpacks compris ; une version modifiée du mod doit rester sous cette licence, avec son code source.

Ce qui vient d'ailleurs garde sa propre licence :

| Élément | Origine | Licence |
| --- | --- | --- |
| Tests du processeur, `data/siliciumcraft/rv32ui/` | [riscv-tests](https://github.com/riscv-software-src/riscv-tests) | BSD à 3 clauses |
| Ponder et Flywheel, embarqués dans le jar | [Ponder](https://github.com/Creators-of-Create/Ponder), [Flywheel](https://github.com/Engine-Room/Flywheel) | MIT |
| Gabarit de départ du projet | [NeoForge MDK](https://github.com/NeoForged/MDK) | MIT, voir [TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt) |
| Programme d'échecs, `programs/chess_rv32.s` | portage d'[Assembly-Chess](https://github.com/g4m3boy666/Assembly-Chess), de g4m3boy666 | MIT, avec l'accord de son auteur ; texte à la fin du fichier |
