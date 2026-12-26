# 12 — Feuille de route

Le **MVP jouable** est atteint à la fin de la **phase 3** : le joueur fabrique une source, câble un inverseur CMOS, l'invente, puis s'en sert dans l'éditeur logique. On commence par le moteur de simulation hors de Minecraft, parce que c'est la partie la plus risquée et la plus testable.

```
 P0 Moteur MNA ─► P1 Squelette ─► P2 Éditeur élec. ─► P3 Éditeur logique ─►┐
   (hors jeu)       + ère 0          + invention          ★ MVP             │
                                                                            │
 ┌──────────────────────────────────────────────────────────────────────────┘
 └► P4 PCB dans le monde ─► P5 Silicium ─► P6 Processeur ─► P7 Ères 1–2
```

## Phase 0 — Moteur MNA hors jeu

- [x] Structures : `Circuit`, `Node`, interface `Component` (`stamp`, `linearize`)
- [x] Solveur DC linéaire (LU dense) + test diviseur de tension
- [x] Sources de tension et de courant, test du pont de Wheatstone
- [x] Transitoire Euler implicite : condensateur, bobine, test de la charge RC
- [x] Newton-Raphson + diode Shockley, limitation de jonction, test vs LTspice
- [x] MOSFET niveau 1, test de l'inverseur CMOS (transfert et t_pd)
- [x] BJT Ebers-Moll simplifié
- [x] Mesure de performance : temps par pas pour 10, 50, 100 nœuds

**Terminé quand** : tous les tests du plan de validation (`04-SIMULATION-ANALOGIQUE.md` §9) passent.

## Phase 1 — Squelette du mod et ère 0

- [x] Projet MDK propre, mod ID, paquetages, registres
- [x] Items : fil de cuivre, résistance, pile ; blocs : dynamo, câble, lampe
- [x] Réseau d'énergie DC (`GridNetwork`) avec chute de tension et fusion des câbles
- [x] Multimètre (item) : affiche U et I sur un câble
- [x] Pont FE (convertisseurs)
- [x] Accumulateur, disjoncteur, câble de puissance, tréfileuse

## Phase 2 — Éditeur électronique et invention

- [x] Modèle `SchematicDesign` + Codec
- [x] Écran d'édition : grille, placement, fils, zoom et déplacement
- [x] Aperçu de simulation côté client (fil dédié), sondes
- [x] Oscilloscope
- [x] Banc de test (`InventionBench`) et fiche d'invention
- [x] Inventions stockées par joueur

## Phase 3 — Éditeur logique (MVP)

- [x] Modèle `LogicDesign` + Codec, sous-circuits
- [x] Écran d'édition logique, bus
- [x] Étiquettes, tranches de bus, copies multiples, copier-coller
- [x] `EventSimulator` (0, 1, X, Z)
- [x] `TimingAnalyzer` : chemin critique, f_max
- [x] Détection des boucles combinatoires et de la récursion

**Jalon MVP** : partie de démonstration de l'ère 0 jusqu'à un compteur 4 bits fait avec ses propres portes.

## Phase 4 — PCB dans le monde

- [x] Chaîne PCB (4 machines)
- [x] `PcbBlock` à broches, assignation des faces
- [x] Cartes logiques et analogiques en service, sauvegardées avec le chunk
- [x] Redstone (entrées, sorties)
- [x] Câbles de signal et de bus

## Phase 5 — Silicium

- [x] Les 6 machines de la chaîne
- [x] Masques générés depuis le design
- [x] Rendement (Poisson), salle blanche
- [x] Puces importables dans l'éditeur logique, soudées sur les cartes
- [x] Four à diffusion, quartz, générateur à combustion
- [x] Régulateur 5 V et AOP (D79)
- [ ] Quartz dans l'éditeur électronique (reporté, D51 ; il existe dans l'éditeur logique)

## Phase 6 — Processeur

- [x] Émulateur RV32I + tests rv32ui
- [x] MMIO : GPIO, terminal, timer
- [x] Terminal en jeu et assembleur
- [x] Graveur de ROM, import de binaire
- [x] Banc de certification du CPU du joueur
- [x] Châssis et fond de panier (déplacé de la phase 4, D45)

## Phase 7 — Ères 1 et 2

- [x] Relais (électroaimant, contacts, rebonds), cartes à relais, contacteur de puissance
- [x] Tubes à vide (diode, triode), 250 V sur la carte, transformateur
- [x] Bobineuse, pompe à vide, zener, LED, potentiomètre, buzzer
- [x] Recettes des machines dans JEI (D85)
- [x] Tutoriels animés en 3D, un par bloc au moins (D86)
- [x] Livre de quêtes pour FTB Quests, en onze chapitres (D116)

Ce sont les ères les plus simples à simuler, mais les moins critiques pour valider le concept.

## Phase 8 — Industrie

Conception et ordre des livraisons : `14-INDUSTRIE.md`.

- [x] Livraison 1 : convoyeur, moteur, aiguillage, capteur, bras robotisé, connecteur de signal
- [x] Livraison 2 : montage des cartes et poste de supervision
- [x] Livraison 3 : composants traversants, soudure à la vague
- [x] Livraison 4 : circuits nus en continu
- [x] Livraison 5 : composants en série
- [x] Livraison 6 : semi-conducteurs par lots
- [x] Sons des machines (D119)

## Phase 9 — Audio analogique

Conception : `15-AUDIO.md`. Branche facultative : rien n'en dépend. Il est proposé de la faire avant l'équilibrage en survie (D128, modifiable).

- [x] Étape 0 : documentation
- [x] Étape 1 : labo d'écoute (±12 V, condensateur polarisé, AOP TL072, jacks et haut-parleur, bouton « Écouter »). Son enregistré dans le client : 454,2 Hz, contre 451,6 Hz dans LTspice (0,6 % d'écart)
- [x] Étape 2 : OTA (type LM13700), JFET, banc audio (cinq sortes de modules, fiche échangeable). Montages vérifiés : `16-MODULES-AUDIO.md`
- [x] Étape 3 : moteur rapide `sim.audio.engine`, à 48 kHz, sans repliement audible. Une voix complète prend 1,1 % d'un cœur ; à 526 Hz, sa note est à 0,05 cent du calcul exact.
- [x] Étape 4 : rack de 8 modules, façade à cordons, câble audio et bloc haut-parleur. Essayé avec deux clients : même suite de notes chez les deux ; un geste de l'un s'entend chez l'autre en 0,15 s ; aucun craquement sur une note tenue 60 s
- [x] Étape 5 : bloc clavier et rack sur le bus. Essayé avec deux clients : la touche s'entend 85 ms après l'appui (155 ms avant la pompe de son) ; un séquenceur câblé avec des portes joue en mesure chez les deux, même après un gel du serveur de 0,9 s
- [x] Étape 6 : survie. Les semi-conducteurs et l'aluminium sortent des machines du mod (D151 à D154) ; trois progrès, douze quêtes, deux tutoriels, fiches JEI
- [x] Montages d'exemple dans l'éditeur : neuf modules déjà dessinés (D155)
- [x] Module percussion : banc, rack et fiche (D157). Montage vérifié : la grosse caisse de `16-MODULES-AUDIO.md` §9

**Étape 1 terminée quand** : un oscillateur alimenté en ±12 V s'entend dans l'éditeur à la fréquence donnée par LTspice, à 1 % près.

## Phase 10 — Instruments, capteurs, défis

Choix et idées laissées de côté : D159.

- [x] Défauts : trace des composants grillés, impulsions courtes (D160)
- [x] Reprise du processeur après EBREAK (D172)
- [x] Capteurs analogiques (photorésistance, CTN) et CAN 8 bits
- [x] Afficheurs : 7 segments, matrice de LED
- [x] Oscilloscope : déclenchement, mesures, curseurs, XY, FFT ; réglages pendant la simulation
- [x] Analyse en petits signaux (Bode) et balayage DC (courbes I-V) : `04` §8.3, §10 et §11
- [x] Kit C et programmes d'exemple. Reste à essayer le `Makefile` du kit avec un vrai GCC RISC-V
- [x] Débogueur
- [x] Défis notés et classement : `17-DEFIS.md`
- [ ] Essai en survie, et avec plusieurs vrais joueurs : classement, débogueur partagé

## Avant une publication

- [ ] Licence du mod (Q08) : pas de fichier `LICENSE`, et `gradle.properties` dit « All Rights Reserved »
- [ ] Licence des échecs : le portage vient de `chess.asm`, de g4m3boy666 ([Assembly-Chess](https://github.com/g4m3boy666/Assembly-Chess)), dont le dépôt n'a pas de licence. Le cube, lui, est de l'auteur du mod
- [ ] `neoforge.mods.toml` : auteurs, logo, adresse de suivi des défauts
- [ ] Équilibrage en survie
