# 01 — Vision et décisions

## Vision

SiliciumCraft est un mod NeoForge pour Minecraft 1.21.1. En survie, le joueur y réinvente l'électronique, du premier relais jusqu'à un processeur RISC-V, en concevant lui-même ses circuits dans des éditeurs réalistes.

Le principe central est **l'invention** : un composant n'est débloqué que lorsque le joueur l'a réellement fait fonctionner. Une porte NAND n'apparaît dans l'éditeur logique qu'après avoir été câblée avec des transistors et validée par simulation.

## Piliers de conception

1. **Le réalisme sert le gameplay.** Les vraies lois (Ohm, Kirchhoff, Shockley, rendement de Poisson) créent les vrais arbitrages : vitesse ou consommation, taille de puce ou rendement.
2. **Ce que le joueur conçoit compte.** Une porte mal dimensionnée reste lente jusqu'au CPU. Il n'y a pas de pièce « générique ».
3. **L'histoire comme fil conducteur.** Chaque ère rejoue une étape réelle de l'électronique.
4. **Jouable en multijoueur.** Le serveur fait autorité et le coût de calcul est borné.

## Décisions validées

| Sujet | Décision |
| --- | --- |
| Version, loader | Minecraft 1.21.1, NeoForge, Java 21 |
| Simulation | Hybride : réseau d'énergie analogique pour alimenter, logique numérique séparée pour calculer |
| Éditeur 1 | Électronique : composants discrets, simulation DC + transitoire (MNA) |
| Éditeur 2 | Logique : portes inventées, bus, sous-circuits réutilisables, jusqu'au processeur |
| Déblocage des portes | En les construisant avec des transistors, validées automatiquement par table de vérité |
| Gameplay | Progression survie en ères : relais → tubes → transistors → CI → CPU |
| Fabrication des puces | Niveau intermédiaire, six étapes |
| Énergie | Système propre (V, A, W) avec convertisseur vers et depuis le FE |
| Monde | Blocs à broches I/O, cartes dans un châssis, compatibilité redstone vanilla |
| Processeur | CPU de référence RV32I fourni, plus CPU du joueur certifiable |
| Rythme | Projet sérieux, 5 à 10 h par semaine |

## Positionnement

Aucun mod 1.21.1 repéré ne combine simulation analogique réelle, invention des portes et CPU RISC-V.

| Mod | Version | Ce qu'il fait | Différence |
| --- | --- | --- | --- |
| [SilicCraft](https://www.curseforge.com/minecraft/mc-mods/siliccraft) | 1.21.1 NeoForge | Fabriquer silicium, puces, CPU, carte mère, puis programmer en C et en assembleur | Les pièces sont craftées, pas conçues |
| [Redstone PCBs](https://www.curseforge.com/minecraft/mc-mods/redstone-pcbs) | 1.21.1 Fabric + NeoForge | Éditeur de carte voxel 16×16×16 | Logique redstone, aucune électronique |
| [Nodewire](https://modrinth.com/mod/nodewire) | 1.21.1 NeoForge | Logique par nœuds | Abstraction logicielle |
| [Create: Circuits](https://www.curseforge.com/minecraft/mc-mods/create-circuits) | 1.21.1 NeoForge | Portes et arithmétique en blocs | Rien à concevoir |
| [Siliconic](https://www.modpackindex.com/mod/214383/siliconic) | 1.20.1 Forge | Fabrication de semi-conducteurs, salle blanche | Référence pour la fabrication, pas en 1.21.1 |

**Attention au nom** : SilicCraft est très proche de SiliciumCraft, et son concept aussi. À trancher avant la première publication (voir `13-DECISIONS.md`).

## Boucle de jeu type (ère 3)

```
 Récolter / raffiner ──► Fabriquer composants ──► Concevoir (éditeur électronique)
         ▲                                                   │
         │                                                   ▼
 Utiliser dans le monde ◄── Fabriquer la carte ◄── Tester / inventer (banc de test)
```
