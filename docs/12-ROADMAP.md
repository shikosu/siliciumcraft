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

- [ ] Projet MDK propre, mod ID, paquetages, registres
- [ ] Items : fil de cuivre, résistance, pile ; blocs : dynamo, câble, lampe
- [ ] Réseau d'énergie DC (`GridNetwork`) avec chute de tension et fusion des câbles
- [ ] Multimètre (item) : affiche U et I sur un câble
- [ ] Pont FE (convertisseurs)

## Phase 2 — Éditeur électronique et invention

- [ ] Modèle `SchematicDesign` + Codec
- [ ] Écran d'édition : grille, placement, fils, zoom et déplacement
- [ ] Aperçu de simulation côté client (fil dédié), sondes
- [ ] Oscilloscope
- [ ] Banc de test (`InventionBench`) et fiche d'invention
- [ ] Inventions stockées par joueur

## Phase 3 — Éditeur logique (MVP)

- [ ] Modèle `LogicDesign` + Codec, sous-circuits
- [ ] Écran d'édition logique, bus
- [ ] `EventSimulator` (0, 1, X, Z)
- [ ] `TimingAnalyzer` : chemin critique, f_max
- [ ] Détection des boucles combinatoires et de la récursion

**Jalon MVP** : partie de démonstration de l'ère 0 jusqu'à un compteur 4 bits fait avec ses propres portes.

## Phase 4 — PCB dans le monde

- [ ] Chaîne PCB (4 machines)
- [ ] `PcbBlock` à broches, assignation des faces
- [ ] Redstone (entrées, sorties)
- [ ] Câble de bus
- [ ] Châssis et fond de panier

## Phase 5 — Silicium

- [ ] Les 6 machines de la chaîne
- [ ] Masques générés depuis le design
- [ ] Rendement (Poisson), salle blanche

## Phase 6 — Processeur

- [ ] Émulateur RV32I + tests rv32ui
- [ ] MMIO : GPIO, terminal, timer
- [ ] Terminal en jeu et assembleur
- [ ] Graveur de ROM, import de binaire
- [ ] Banc de certification du CPU du joueur

## Phase 7 — Ères 1 et 2

- [ ] Relais (électroaimant, contacts), logique à relais
- [ ] Tubes à vide (diode, triode), hautes tensions

Ce sont les ères les plus simples à simuler, mais les moins critiques pour valider le concept.
