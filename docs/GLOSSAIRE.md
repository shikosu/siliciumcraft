# Glossaire

| Terme | Définition |
| --- | --- |
| **1 V/octave** | Norme de hauteur d'un synthé : 1 V de plus double la fréquence. |
| **Banc audio** | Essai d'un module de synthé avec le solveur MNA ; il mesure ses défauts (phase 9, étape 2). |
| **Banc de défis** | Bloc qui mesure un plan contre un cahier des charges, avec records et classement (`17-DEFIS.md`) |
| **BlockEntity** | Objet attaché à un bloc qui stocke des données et peut exécuter du code à chaque tick (NeoForge/Minecraft). |
| **BOM** | *Bill of Materials* : liste des composants d'un design, consommée à l'assemblage. |
| **Capability** | Mécanisme NeoForge pour exposer une fonction (par ex. stockage d'énergie FE) sur un bloc ou un item. |
| **Certification** | Validation d'un CPU du joueur par comparaison pas à pas avec l'émulateur RV32I. |
| **Chemin critique** | Chemin combinatoire le plus lent entre deux éléments mémoire ; il fixe f_max. |
| **Codec / StreamCodec** | Objets Minecraft qui décrivent comment sérialiser une donnée (disque / réseau). |
| **CPI** | *Cycles Per Instruction* : nombre moyen de cycles d'horloge par instruction. |
| **Data component** | Donnée typée attachée à un item (remplace le NBT des items depuis la 1.20.5). |
| **Électrolytique** | Condensateur polarisé à l'aluminium : grande capacité, mais un sens à respecter. |
| **Ère** | Étape de la progression (0 à 5). |
| **ESR** | *Equivalent Series Resistance* : résistance série d'un condensateur réel. |
| **Fan-out (sortance)** | Nombre d'entrées qu'une sortie peut piloter en gardant des niveaux logiques valides. |
| **FE** | *Forge Energy* : unité d'énergie commune aux mods tech NeoForge. |
| **Fiche d'invention** | Item produit par le banc de test : porte reconnue et caractéristiques mesurées. |
| **ISO (classe)** | Propreté de l'air d'après ISO 14644-1 : une classe de moins = dix fois moins de particules. |
| **Masque** | Item généré depuis un design logique, utilisé par la photolithographie. |
| **JFET** | Transistor à effet de champ à jonction. |
| **MMIO** | *Memory-Mapped I/O* : périphériques accessibles comme des adresses mémoire. |
| **MNA** | *Modified Nodal Analysis* : méthode de mise en équations de SPICE (G·x = b). |
| **Modèle compagnon** | Remplacement d'un élément réactif (C, L) par une conductance et une source, pour un pas de temps. |
| **Netlist** | Liste des composants et de leurs connexions, sans information graphique. |
| **Newton-Raphson** | Méthode itérative de résolution des équations non linéaires par linéarisations successives. |
| **OTA** | *Operational Transconductance Amplifier* : sortie en courant, de gain réglable par un courant (type LM13700). |
| **NM_H, NM_L** | Marges de bruit haute et basse d'une famille logique. |
| **Stamp (tampon)** | Contribution d'un composant à la matrice G et au vecteur b. |
| **t_pd** | Temps de propagation d'une porte (de 50 % de l'entrée à 50 % de la sortie). |
| **T1, T2, T3** | Finesse de gravure d'une puce, fixée par la machine de lithographie. |
| **Tick** | Pas de temps du jeu : 50 ms (20 ticks/s). |
| **Porte (*gate*)** | Signal d'un synthé qui dit qu'une note est tenue : 0 V ou 5 V. |
| **Repliement** | Une fréquence au-dessus de la moitié de la fréquence d'échantillonnage réapparaît, fausse, plus bas. |
| **Rendement (Y)** | Fraction de puces bonnes sur un wafer, ici Y = exp(−A·D₀). |
| **RV32I** | Jeu d'instructions entier de base de RISC-V, en 32 bits. |
| **VCC, VEE** | Rails d'alimentation positif et négatif d'une carte ; ±12 V sur une carte audio. |
