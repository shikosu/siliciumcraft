# 13 — Journal des décisions et questions ouvertes

Chaque décision importante est notée ici, datée, avec sa raison. Une décision ne se change qu'en ajoutant une nouvelle entrée qui la remplace (on garde l'historique).

## Décisions

| # | Date | Décision | Raison |
| --- | --- | --- | --- |
| D01 | 2026-12-18 | Minecraft 1.21.1 + NeoForge | Standard des modpacks tech en 1.21.1, API d'énergie et capabilities intégrées |
| D02 | 2026-12-18 | Simulation hybride : énergie analogique, calcul numérique séparé | Réalisme là où il compte, coût de calcul maîtrisé |
| D03 | 2026-12-18 | Deux éditeurs : électronique (discret) et logique | Le passage analogique → numérique devient un moment de jeu |
| D04 | 2026-12-18 | Éditeur électronique en DC + transitoire (MNA) | Assez réaliste pour RC, oscillateurs, portes à transistors ; coût raisonnable |
| D05 | 2026-12-18 | Portes débloquées en les construisant avec des transistors | Cœur du concept d'« invention » |
| D06 | 2026-12-18 | Progression survie en ères historiques complètes (relais → tubes → transistors → CI → CPU) | Fil conducteur réaliste et pédagogique |
| D07 | 2026-12-18 | Fabrication des puces de niveau intermédiaire (6 étapes) | Équilibre entre réalisme et grind |
| D08 | 2026-12-18 | Énergie en V/A/W propre + pont FE | Réalisme (chute de tension, Joule) et compatibilité avec les modpacks |
| D09 | 2026-12-18 | Cartes : bloc à broches + châssis + redstone vanilla | Flexibilité et intégration au jeu de base |
| D10 | 2026-12-18 | CPU de référence RV32I + CPU du joueur certifiable | Jeu d'instructions réel, outillage existant (GCC, riscv-tests) |
| D11 | 2026-12-18 | Le paquetage `sim` est indépendant de Minecraft | Testable en JUnit, développable dès la phase 0 |
| D12 | 2026-12-18 | Développement : 5 à 10 h par semaine, MVP = phase 3 | Ambition réaliste |
| D13 | 2026-12-18 | Dépendance de test : JUnit 5.10.2 (`junit-jupiter`, `junit-platform-launcher`), portée `test` uniquement | Tests du cœur `sim` ; absente du jar final ; prévue par `11-SETUP.md` |
| D14 | 2026-12-18 | Base MDK nettoyée : mod ID `siliciumcraft`, paquetage `eu.teovidal.siliciumcraft`, bloc / item / onglet et `Config` d'exemple supprimés | Partir d'une base propre ; une configuration sera recréée quand un besoin réel apparaîtra (budgets de simulation, par exemple) |
| D15 | 2026-12-18 | Solveur DC : LU dense écrite à la main avec pivot partiel ; matrice jugée singulière si un pivot est < 1e-12 × max\|G\| (`SingularMatrixException`, non vérifiée) ; courant d'une source de tension compté entrant par la borne + | Aucune dépendance ajoutée (règle 6 de `CLAUDE.md`) et algorithme maîtrisé. Seuil relatif car les arrondis laissent un pivot résiduel ~1e-19 sur un sous-réseau flottant. Limite connue : une résistance > ~1e11 Ω est vue comme un circuit ouvert |
| D16 | 2026-12-22 | Fuite G_min = 1e-9 S en parallèle de chaque jonction, et entre drain et source de chaque MOSFET | Sans elle, un nœud situé entre deux composants bloqués est flottant et la matrice devient singulière. 1e-9 S plutôt que les 1e-12 S de SPICE : les tensions des nœuds « presque flottants » sont calculées avec plus de chiffres exacts ; coût : 5 nA de fuite sous 5 V |
| D17 | 2026-12-22 | Convergence de Newton jugée sur les tensions de jonction (écart < 1 µV), et non sur toutes les inconnues | Une source idéale fige les tensions de nœuds dès la 1re itération : le critère de `04` §5 s'arrêterait trop tôt, avec un courant faux |
| D18 | 2026-12-22 | (Q01) Le mod ID `siliciumcraft` est définitif ; le nom affiché reste modifiable | L'identifiant est inscrit dans les mondes sauvegardés |
| D19 | 2026-12-22 | (Q02) PCB générés depuis le schéma, sans éditeur de routage | Un troisième éditeur coûterait trop avant le MVP |
| D20 | 2026-12-22 | (Q03) Échelle de temps : temps réel par défaut, facteur de ralenti réglable par carte | Rend visibles les circuits rapides et allège le calcul |
| D21 | 2026-12-22 | (Q04) Relais et tubes ne donnent pas de portes dans l'éditeur logique avant l'ère 3 | Garde l'ère 3 comme pivot (cohérent avec D05) |
| D22 | 2026-12-22 | (Q06) Destruction par surintensité : option de configuration serveur, activée par défaut | Réalisme par défaut, sans l'imposer |
| D23 | 2026-12-22 | (Q07) Inventions stockées par joueur ; la fiche d'invention est un item échangeable | Chacun invente, le commerce reste possible |
| D24 | 2026-12-22 | (Q11) Pont FE : 1 FE = 1 J (1 FE/t = 20 W), rendement 95 % | Unités SI ; le rendement évite les boucles d'énergie infinie |
| D25 | 2026-12-22 | MOSFET niveau 1 : le facteur (1 + λ·V_DS) s'applique aussi au régime linéaire | Comme dans SPICE. Avec λ en saturation seulement (ancienne table de `04` §5), I_D faisait un saut à la limite des deux régimes, ce qui peut empêcher Newton de converger |
| D26 | 2026-12-22 | LU rendue robuste pour les circuits à gain (complète D15) : (1) les équations des sources de tension sont éliminées en premier ; (2) le pivot diagonal est gardé s'il vaut au moins 1e-9 × le meilleur candidat ; (3) un pivot est jugé nul s'il est < 1e-12 × la somme des \|termes\| soustraits pour l'obtenir, et non plus < 1e-12 × max\|G\| | L'ancienne version déclarait singuliers des circuits valides : chaîne de 48 inverseurs CMOS, résistances > 1e11 Ω. Vérifié contre une élimination à 100 chiffres sur 600 matrices aléatoires |
| D27 | 2026-12-22 | Transitoire : un pas qui ne converge pas est coupé en deux, au plus 6 fois | Prévu par `04` §5 ; le plafond borne le coût d'un pas |
| D28 | 2026-12-22 | Solveur DC, suite de la revue (complète D26) : (1) les nœuds flottants et les boucles de sources sont cherchés sur le **câblage**, plus par un seuil sur les pivots, qui passe à 1e-15 ; (2) si Newton échoue, **mise sous tension progressive** : un condensateur fictif par nœud, réduit par étapes jusqu'à 0 (60 étapes au plus) | Un seuil numérique confondait un réseau flottant (accepté à tort, avec −1e13 V) et un circuit mêlant 1 mΩ et 1 GΩ (refusé à tort). Newton seul oscillait sans fin sur ~1 % des circuits à 2 MOSFET ; 0 échec sur 20 000 circuits aléatoires depuis. Limite : un montage bipolaire sans aucune résistance entre VCC et la masse peut ne pas converger |
| D29 | 2026-12-22 | Banc d'invention : 5 pF ajoutés sur chaque grille et chaque base ; charge de sortie = l'entrée la plus chargée de la même porte ; sortance plafonnée à 50 ; niveaux CMOS 0,05 / 4,95 V, TTL 0,4 / 2,4 V, RTL 0,3 / 3,0 V sous 5 V ; état Z détecté par un tirage de 1 MΩ vers VCC puis vers la masse | Nos transistors n'ont pas de capacité interne : sans elle, t_pd serait nul. Les niveaux CMOS et TTL viennent des séries CD4000B et 74 ; ceux de la RTL sont une valeur de jeu. Complété le 2026-12-23 : t_pd est mesuré à mi-course de la sortie réelle, l'énergie est la moyenne des deux fronts (C·V²/2 pour un inverseur CMOS), un circuit qui oscille est refusé, et un essai est plafonné à 400 000 pas |
| D30 | 2026-12-22 | Moteur logique : **retard inertiel** (au plus un événement en attente par porte, annulé si les entrées rechangent) ; à date égale, tous les changements sont appliqués avant d'évaluer les portes ; les mémoires démarrent à X | L'algorithme décrit dans `06` compare à la sortie actuelle : après une impulsion plus courte que t_pd, il laissait une sortie fausse en permanence. Le verrou SR suit la même règle ; un verrou D ou une bascule D garde la valeur capturée |
| D31 | 2026-12-22 | Éditeur électronique : (1) le modèle du schéma est dans `sim/schematic` (Java pur) et seuls ses codecs sont dans `design/` ; (2) une extrémité posée sur un fil s'y connecte, un simple croisement non, et le point de jonction n'est pas stocké ; (3) l'aperçu avance en temps réel, avec au plus 1 division d'oscilloscope toutes les 100 ms | (1) Tout l'éditeur se teste sans le jeu. (2) Même règle que LTspice. (3) Rend visibles les circuits rapides, comme D20 |
| D32 | 2026-12-23 | Banc des mémoires : séquence de 27 changements d'entrée en transitoire, 1 s d'attente après chacun ; t_setup trouvé par dichotomie à 5 % près ; t_clk→q = pire retard observé sur Q, D → Q compris pour un verrou transparent | Un verrou n'a pas de point de repos unique en DC : il y ressemble à une porte ET ou à un tampon 3 états. Attendre 1 s refuse les mémoires dynamiques, dont la charge fuit. Complété le 2026-12-23 : chaque situation est ensuite maintenue jusqu'à la fuite de toute charge isolée, car 1 s ne suffisait pas à démasquer un gros condensateur |
| D33 | 2026-12-23 | Survie : (1) dessiner est gratuit ; le banc exige les composants dans l'inventaire, sans les consommer ; la fabrication (phase 4) les consomme ; (2) les composants ont dès maintenant des recettes **provisoires**, avant la phase 5 ; (3) apprendre une fiche d'invention ne la consomme pas ; (4) refaire l'essai redonne une fiche ; 64 inventions au plus par joueur | (1) à (3) : choix de Téo. (4) : la doc est muette, valeur facile à changer |
| D34 | 2026-12-23 | Plan logique : feuille principale + sous-circuits et portes inventées rangés à plat, une fois chacun ; largeur d'un bus déduite de ses broches ; une porte renvoie à l'identifiant de l'invention | Un additionneur 32 bits n'enregistre qu'un additionneur complet, et le serveur peut vérifier que le joueur possède ses portes |
| D35 | 2026-12-23 | Tests : JUnit voit les classes de Minecraft (`addModdingDependenciesTo`), pour les codecs ; les comportements en jeu sont vérifiés par des GameTests (`./gradlew runGameTestServer`) | Aucune dépendance ajoutée au jar |
| D36 | 2026-12-23 | **Valeurs de la phase 1, à équilibrer** : dynamo 12 V, R_int = 1 Ω, 10 s par tour de manivelle ; lampe 12 V / 10 W, allumée à partir de 50 % de sa puissance ; FE → réseau : consigne 6, 12, 24 ou 48 V, 1000 W au plus ; réseau → FE : charge de 120 W sous 12 V ; rendement 95 % ; un câble de cuivre de 1,5 mm² (16 A) fond après avoir reçu 724 J ; il faut toujours un câble entre deux appareils ; 256 jonctions au plus par réseau | La doc donne les principes (`03`), pas les valeurs. 724 J = m·c·ΔT pour 1 m de cuivre porté de 20 à 160 °C, limite de l'isolant |
| D37 | 2026-12-23 | Enregistrer un plan logique : (1) seul le dessin est vérifié, et la réponse est immédiate : un plan inachevé s'enregistre ; le circuit complet est vérifié au moment de le fabriquer ; (2) plafonds pour tout le plan : 200 000 broches et 500 000 bits, en plus des 500 000 éléments une fois à plat ; (3) une porte est permise si le joueur l'a inventée ou si elle figure dans un plan logique qu'il transporte | (1) : on doit pouvoir s'arrêter au milieu d'un dessin. (2) : un plan malveillant de 65 feuilles demandait 1,6 s de calcul. (3) : un plan reçu reste modifiable et peut être importé comme puce ; on ne peut toujours pas forger une porte |
| D38 | 2026-12-23 | Composants grillés : (1) échauffement du premier ordre, dx/dt = (charge − x)/τ avec charge = max(P/P_max, (I/I_max)²) ; détruit à x = 2 ; un dépassement de tension détruit tout de suite ; (2) limites des fiches techniques : résistance 0,25 W et 250 V (CFR-25), diode 1N4148, MOSFET 2N7000, bipolaire 2N3904 ; condensateur 50 V, bobine 1 A et interrupteur 3 A sont des choix de jeu ; τ = 14 s pour la résistance, 5 s pour le reste ; (3) dans l'éditeur, le composant est animé puis retiré, et Ctrl+Z le remet ; (4) quand l'aperçu est au ralenti, la charge qui persiste continue de chauffer en temps réel ; (5) le banc refuse une porte dont un composant grillerait au repos | Animation et suppression : choix de Téo. τ = 14 s : une CFR-25 doit tenir 5 s sous 2,5 fois sa tension nominale. (4) : sinon une surcharge de 100 fois mettrait 28 s à griller à 1 ms/div. Limite : le banc ne surveille pas les pointes pendant les commutations |

## Questions ouvertes

| # | Question | Options | Lié à |
| --- | --- | --- | --- |
| Q05 | **CPU à jeu d'instructions libre** en plus de RV32I ? | Oui (lent) · Non | `09-CPU-RV32I.md` |
| Q08 | **Licence** et plateformes de publication | MIT · LGPL · GPL ; Modrinth, CurseForge | `README.md` |
| Q09 | **Graphismes** : seul ou avec un collaborateur ? | — | — |
| Q10 | **Compatibilité** : JEI ou EMI ; interaction avec Create, CC:Tweaked ? | — | `08-MONDE.md` |

## Modèle d'entrée

```markdown
| D13 | AAAA-MM-JJ | <décision> | <raison> |
```

Quand une question est tranchée : on la retire du tableau des questions et on ajoute la décision correspondante.
