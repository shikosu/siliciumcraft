# 11 — Environnement de développement

On part du **MDK officiel NeoForge 1.21.1 avec ModDevGradle**, le **JDK 21** et **IntelliJ IDEA**. Venant du C#, la marche vers Java est courte. Le vrai apprentissage, ce sont les API de NeoForge.

## Outils

| Outil | Rôle |
| --- | --- |
| JDK 21 | Version requise par Minecraft 1.21.1 et NeoForge ([doc NeoForge 1.21.1](https://docs.neoforged.net/docs/1.21.1/gettingstarted/)) |
| [MDK 1.21.1 ModDevGradle](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle) | Modèle de projet : bouton « Use this template » sur GitHub |
| IntelliJ IDEA Community + plugin Minecraft Development | IDE, lancement client et serveur |
| Parchment | Noms lisibles pour les paramètres des méthodes de Minecraft |
| Blockbench | Modèles 3D et textures |
| JUnit 5 | Tests du cœur de simulation |
| LTspice | Valeurs de référence des tests analogiques |
| Git + GitHub | Versionnage dès le premier jour |

## Installation pas à pas

1. Installer un **JDK 21** (Temurin ou Microsoft OpenJDK), puis vérifier avec `java -version`.
2. Sur GitHub, ouvrir le MDK 1.21.1 ModDevGradle → **Use this template** → créer le dépôt `siliciumcraft`.
3. Cloner le dépôt et l'ouvrir dans IntelliJ (**Open**, pas Import). Attendre la fin de la synchronisation Gradle.
4. Dans `gradle.properties`, renseigner `mod_id=siliciumcraft`, `mod_name=SiliciumCraft`, `mod_group_id=eu.teovidal.siliciumcraft`, et vérifier la version de NeoForge (21.1.x).
5. Renommer le paquetage `com.example.examplemod` et la classe principale en conséquence.
6. Lancer `./gradlew runClient` : le mod doit apparaître dans la liste des mods.
7. Ajouter JUnit 5 dans `build.gradle` (s'il n'y est pas) :

   ```groovy
   dependencies {
       testImplementation 'org.junit.jupiter:junit-jupiter:5.10.2'
       testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
   }
   test {
       useJUnitPlatform()
   }
   ```

8. Copier `CLAUDE.md`, `README.md` et `docs/` à la racine du dépôt, puis faire le premier commit.

## JEI

`runClient` et `runServer` chargent **JEI** (Just Enough Items) sans rien installer : Gradle le télécharge (`localRuntime` dans `build.gradle`, version dans `gradle.properties`). Notre jar ne le contient pas. Dans une installation normale, le joueur ajoute lui-même JEI **19.51 ou plus récent** pour 1.21.1, avec les bibliothèques que JEI réclame (Mezz Config pour la version 19.76). Sur un serveur, JEI doit aussi être installé côté serveur pour que le bouton « + » marche.

Pour vérifier que le mod se passe de JEI, ranger ces lignes dans un fichier `sans-jei.gradle`, puis lancer `./gradlew -I sans-jei.gradle runGameTestServer` :

```groovy
allprojects { afterEvaluate {
    configurations.localRuntime.exclude group: 'mezz.jei'
    configurations.localRuntime.exclude group: 'net.mezzdev.config'
} }
```

## Carte de démonstration

`tools/carte/carte.sh generer` bâtit un monde plat dans `run/carte/monde` : usines, lithographie, énergie, bus, capteurs, afficheurs, ordinateurs, synthés et bancs de test, chacun sur un damier d'un mètre, et chaque bloc du mod en galerie. `tools/carte/carte.sh verifier` en fait tourner une copie, joue les gestes du joueur et contrôle ce qui sort. Pour y jouer, copier le dossier dans `run/saves/` sous un nouveau nom.

- `CARTE_SEULEMENT=bases,lots` : seulement ces plans, dans les deux modes. `CARTE_PORT=25601` : un autre port, pour en lancer plusieurs.
- Un plan (`plans/<nom>.json`) dit quoi poser ; sa fiche (`carte.json` ou `rangees/<famille>.json`) donne le panneau. Ce qu'un plan ne sait pas dire s'écrit dans la famille, `java/Montages….java`.
- L'outil n'entre dans la compilation qu'avec `-Pcarte` : ne pas lancer `build -Pcarte`.

## FTB Quests

Le livre de quêtes (D116) se lit avec **FTB Quests**, facultatif. `runClient` et `runServer` le chargent tout seuls, avec les mods qu'il exige ; les versions sont dans `gradle.properties`. Notre jar n'en contient aucun : leur licence (« All Rights Reserved ») l'interdit.

Dans une installation normale, poser ces jars dans le dossier `mods` du jeu, et sur le serveur s'il y en a un :

| Mod | Version (NeoForge 1.21.1) | |
| --- | --- | --- |
| FTB Quests | 2101.1.42 | |
| FTB Library | 2101.1.41 ou plus | exigé par FTB Quests |
| FTB Teams | 2101.1.9 ou plus | exigé par FTB Quests |
| Architectury | 13.0.11 ou plus | exigé par les trois |
| FTB XMod Compat | 21.1.7 ou plus | facultatif : un clic sur l'objet d'une quête ouvre sa recette dans JEI |

`build/libs` n'est pas un dossier de mods : c'est là que Gradle écrit notre jar, et `./gradlew clean` l'efface.

Pour retrouver le livre du mod après l'avoir modifié, supprimer `config/ftbquests/quests` et relancer le jeu. Pour vérifier que le mod se passe de FTB Quests, faire comme pour JEI, avec les groupes `dev.ftb.mods` et `dev.architectury`.

## Ponder et Flywheel

Les tutoriels (D86) ont besoin de **Ponder**, qui a besoin de **Flywheel**. Gradle les télécharge depuis `maven.createmod.net` ; les versions sont dans `gradle.properties`. À la différence de JEI, `./gradlew build` les **embarque** dans notre jar (`jarJar` dans `build.gradle`) : le joueur n'a rien à installer.

Essayé avec Create 6.0.10, qui embarque les mêmes bibliothèques en plus ancien : NeoForge garde les nôtres, et les deux mods se lancent ensemble. Pour refaire l'essai, poser le jar de Create dans `run/mods/`.

## Java pour un développeur C#

| C# | Java | Remarque |
| --- | --- | --- |
| `record Point(int X, int Y)` | `record Point(int x, int y)` | Quasi identique |
| `List<T>` | `List<T>` / `ArrayList<T>` | Génériques **effacés** à l'exécution en Java |
| `Func<T,R>` / lambda | `Function<T,R>` / lambda | Interfaces fonctionnelles |
| `properties { get; set; }` | getters/setters explicites | Pas de propriétés en Java |
| `struct` | — | Pas de type valeur : tout objet est une référence |
| `?.`, `??` | `Optional`, tests de `null` | |
| `switch` à motifs | `switch` à motifs (Java 21) | Avec `sealed interface`, le compilateur vérifie l'exhaustivité |
| Namespaces | Paquetages = dossiers | Le chemin du fichier doit suivre le paquetage |

## Concepts NeoForge à apprendre, dans l'ordre

1. **Registres** (`DeferredRegister`) : déclarer blocs, items, onglet créatif.
2. **BlockEntity + ticker** : un bloc qui stocke des données et exécute du code à chaque tick. C'est le cœur des cartes et des machines.
3. **Codec et StreamCodec** : sérialiser les données (sauvegarde et réseau).
4. **Data components** : remplacent le NBT des items depuis la 1.20.5. Une carte fabriquée y embarque son design.
5. **Menus et screens** (`AbstractContainerMenu`, `Screen`) : interfaces des machines, puis éditeurs.
6. **Paquets réseau** (`CustomPacketPayload`, `RegisterPayloadHandlersEvent`).
7. **Capabilities** (`RegisterCapabilitiesEvent`, `Capabilities.EnergyStorage.BLOCK`) : énergie FE.
8. **Data generation** : recettes, modèles et traductions générés par du code.

## Premiers pas

- [ ] Installer JDK 21 et IntelliJ IDEA, créer le dépôt depuis le MDK
- [ ] Fixer le mod ID et le paquetage Java
- [ ] `runClient` : voir le mod dans la liste
- [ ] Premier item (fil de cuivre) et premier bloc (lampe)
- [ ] Paquetage `sim` sans aucun import `net.minecraft`, premier test JUnit (diviseur de tension, `04-SIMULATION-ANALOGIQUE.md` §3)
