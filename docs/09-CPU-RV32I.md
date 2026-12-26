# 09 — Processeur : RV32I de référence et CPU du joueur

Le mod fournit un **CPU RV32I fabricable, émulé en Java**. Le joueur peut aussi concevoir son propre CPU dans l'éditeur logique. S'il est compatible RV32I et passe la suite de tests, il est **certifié** : il tourne alors à la vitesse de l'émulateur, avec les performances issues de son propre design.

## Pourquoi RV32I

- Jeu d'instructions ouvert et documenté ([spécification RISC-V](https://github.com/riscv/riscv-isa-manual)).
- **40 instructions**, **32 registres de 32 bits** (x0 câblé à 0), **6 formats** d'encodage.
- Assez petit pour être conçu porte par porte.
- GCC et LLVM savent compiler du C pour lui : `-march=rv32i -mabi=ilp32`.

## Les 40 instructions

| Groupe | Instructions |
| --- | --- |
| Immédiats hauts (U) | LUI, AUIPC |
| Sauts (J, I) | JAL, JALR |
| Branchements (B) | BEQ, BNE, BLT, BGE, BLTU, BGEU |
| Chargements (I) | LB, LH, LW, LBU, LHU |
| Stockages (S) | SB, SH, SW |
| Arithmétique immédiate (I) | ADDI, SLTI, SLTIU, XORI, ORI, ANDI, SLLI, SRLI, SRAI |
| Arithmétique registres (R) | ADD, SUB, SLL, SLT, SLTU, XOR, SRL, SRA, OR, AND |
| Système | FENCE, ECALL, EBREAK |

## Formats d'encodage

```
 31        25 24   20 19   15 14  12 11        7 6      0
┌────────────┬───────┬───────┬──────┬───────────┬────────┐
│   funct7   │  rs2  │  rs1  │funct3│    rd     │ opcode │  R
├────────────┴───────┼───────┼──────┼───────────┼────────┤
│     imm[11:0]      │  rs1  │funct3│    rd     │ opcode │  I
├────────────┬───────┼───────┼──────┼───────────┼────────┤
│ imm[11:5]  │  rs2  │  rs1  │funct3│ imm[4:0]  │ opcode │  S
├────────────┼───────┼───────┼──────┼───────────┼────────┤
│imm[12|10:5]│  rs2  │  rs1  │funct3│imm[4:1|11]│ opcode │  B
├────────────┴───────┴───────┴──────┼───────────┼────────┤
│            imm[31:12]             │    rd     │ opcode │  U
├───────────────────────────────────┼───────────┼────────┤
│       imm[20|10:1|11|19:12]       │    rd     │ opcode │  J
└───────────────────────────────────┴───────────┴────────┘
```

## CPU de référence (émulé)

### Boucle

```
tant qu'il reste du budget sur ce tick :
    instr ← mémoire[pc]          (fetch)
    décoder opcode, rd, rs1, rs2, imm   (decode)
    exécuter, écrire rd (sauf x0), mettre à jour pc   (execute)
```

### Budget par tick

```
instructions par tick = f_clk / (CPI × 20)
```

Exemple : f_clk = 1 MHz, CPI = 1 → 50 000 instructions par tick. Un **plafond global par serveur** est réparti entre tous les CPU actifs.

### Carte mémoire (proposition)

| Plage | Contenu |
| --- | --- |
| `0x0000_0000` – `0x0FFF_FFFF` | ROM (puce ROM : programme, taille selon le tier) |
| `0x1000_0000` – `0x1FFF_FFFF` | RAM (puce RAM : taille selon le tier) |
| `0xF000_0000` | GPIO, OUT : niveau des broches de sortie |
| `0xF000_0004` | GPIO, IN : niveau des broches (lecture seule) |
| `0xF000_0008` | GPIO, DIR : un bit à 1 met la broche en sortie ; tout est en entrée au démarrage |
| `0xF000_000C` | GPIO, REDSTONE : en lecture, niveau reçu ; en écriture, niveau émis (0 à 15) |
| `0xF000_0010` | Terminal, TX : écrire un octet l'envoie |
| `0xF000_0014` | Terminal, RX : bits 0 à 7, octet reçu ; bit 8, donnée prête ; une écriture passe à l'octet suivant |
| `0xF000_0018` | Terminal, état : bit 0, place dans TX ; bit 1, donnée prête dans RX |
| `0xF000_0020`, `0xF000_0024` | Compteur de cycles (64 bits, poids faible d'abord) |
| `0xF000_0028` | Fréquence de l'horloge, en hertz |

Il y a un port GPIO par face du châssis. L'adresse ci-dessus est celle de la face droite ; les autres sont à `0xF000_0040` (gauche), `0xF000_0050` (avant), `0xF000_0060` (dessus) et `0xF000_0070` (dessous), avec les mêmes quatre registres. La face arrière reçoit l'alimentation. Une broche en l'air se lit 0.

Toute la zone `0xF000_0000` est sur la **carte d'E/S**. Sans cette carte, un accès y arrête le processeur, comme n'importe quelle adresse où il n'y a rien.

Un accès hors des plages mappées déclenche une exception (le CPU s'arrête, et le terminal affiche `pc` et la cause).

### Programmation

- **Assembleur en jeu** dans le terminal, avec la syntaxe de GNU as :
  - les 40 instructions, les registres par numéro ou par nom (`x10`, `a0`), les étiquettes, y compris locales (`1:`, `1b`, `1f`) ;
  - les pseudo-instructions courantes (`li`, `la`, `mv`, `not`, `neg`, `j`, `call`, `tail`, `ret`, `nop`, `beqz`, `bgt`…) ;
  - les directives `.text`, `.rodata`, `.bss`, `.equ`, `.word`, `.half`, `.byte`, `.ascii`, `.asciz`, `.space`, `.balign`, `.p2align`, `.org` ;
  - 64 Kio de texte au plus. Il n'y a pas de section `.data` : rien ne remplit la RAM au démarrage, c'est au programme de copier ses valeurs depuis la ROM.
- **Import d'un binaire** compilé hors du jeu (`riscv64-unknown-elf-gcc -march=rv32i -mabi=ilp32`), gravé sur une puce ROM via un graveur de ROM. Le fichier est un binaire brut ou un ELF 32 bits, lié pour démarrer à l'adresse 0.

### Terminal

Bloc accolé au châssis par n'importe quelle face sauf l'avant. Écran de **80 colonnes et 24 lignes**, gardé par le serveur : on le retrouve tel qu'on l'a laissé, et plusieurs joueurs voient la même chose.

- **Contrôles** : BEL, BS, TAB, LF (revient aussi en début de ligne), CR.
- **Séquences ANSI** : `ESC[l;cH` place le curseur, `ESC[nA` à `ESC[nD` le déplacent, `ESC[J` et `ESC[K` effacent, `ESC[…m` règle le gras (1), l'inversion (7) et les 8 couleurs (30 à 37). Les autres sont lues et ignorées.
- **Texte en UTF-8** : une lettre accentuée fait donc deux octets, à l'écran comme au clavier.
- **Clavier** : Entrée envoie `\n` ; les flèches envoient `ESC[A` à `ESC[D`.
- **Débogage** : `pc`, registres, cause de l'arrêt, pause, pas à pas, reset, et le débogueur ci-dessous.

Pour programmer, on tient une **bande perforée** : le terminal ouvre l'éditeur ou importe un fichier, le serveur assemble lui-même le texte et range le programme sur la bande, puis le graveur de ROM le copie dans une carte ROM.

### Arrêts : EBREAK, ECALL et fautes

| Arrêt | « Marche » | « Pas à pas » |
| --- | --- | --- |
| `ebreak` | reprend à l'instruction suivante (`pc + 4`), registres et mémoire intacts | avance `pc` sur l'instruction suivante, sans rien d'autre |
| point d'arrêt du débogueur | exécute l'instruction et continue | exécute l'instruction |
| `ecall` (programme terminé) et fautes | sans effet : RESET | sans effet : RESET |

### Débogueur

Bouton « Débogueur » du terminal. Comme l'écran, ce qu'on y regarde est commun à tous les joueurs ; seuls ceux qui l'ont ouvert reçoivent des données, 5 fois par seconde.

- **Code** : 16 instructions autour de `pc` (la molette parcourt, sans sortir du début de la zone ; « Suivre pc » y revient, comme à la réouverture du débogueur par un joueur seul) et les 32 registres ; ceux qui viennent de changer sont en orange. Un programme assemblé en jeu montre ses étiquettes.
- **Points d'arrêt** : 4 au plus, par un clic sur une instruction, ou en tapant une étiquette ou une adresse hexadécimale. L'arrêt a lieu **avant** l'instruction. Les adresses posées sont affichées, et un clic y mène ; un cinquième point ou une étiquette inconnue est signalé. RESET les garde ; changer une carte les efface. Ils sont sauvegardés avec l'ordinateur.
- **Continuer, Pause, Pas à pas, Passer** : « Passer » exécute un appel (`jal` ou `jalr` avec retour dans `ra` ou `t0`) d'un bloc et se met en pause au retour, reconnu à l'adresse et à la pile (une récursion s'arrête au bon niveau). Pour un retour dans `t0` (`__riscv_save_N`, qui réserve de la pile), seule l'adresse compte.
- **Mémoire** : 256 octets de ROM ou de RAM à partir d'une adresse choisie, en hexadécimal et en texte. Les périphériques n'y sont pas.

Sans point d'arrêt, la boucle d'exécution est celle d'avant (6,6 ns par instruction, mesuré). Avec un point d'arrêt posé, une seconde boucle vérifie `pc` avant chaque instruction (environ 7,4 à 7,9 ns). Le saut des boucles d'attente reste actif dans les deux : il ne saute que la répétition d'un tour entier déjà vérifié.

Les étiquettes voyagent à part du programme : un fichier facultatif (1024 étiquettes de 31 caractères au plus) désigné par la bande, puis par la carte ROM. Un programme importé n'en a pas.

### Programmes d'exemple

L'éditeur de programme a un bouton « Exemples » : Bonjour, Clignotant, Chenillard, Entrée, Échecs et Cube 3D (`src/main/resources/assets/siliciumcraft/programs/`). Chacun est assemblé et exécuté par un test.

**Origine des portages** : `cube_mv.asm` est de l'auteur du mod. `chess.asm` est de g4m3boy666 ([Assembly-Chess](https://github.com/g4m3boy666/Assembly-Chess)) ; il a donné son accord le 2026-12-26 et mis son dépôt sous licence MIT. Le portage `chess_rv32.s` reste sous MIT : l'avis de copyright et le texte de la licence sont à la fin du fichier, et doivent y rester.

### Kit C

Écran « Importer », bouton « Kit C » : écrit `siliciumcraft/programs/c-kit/` (démarrage `crt0.s`, script d'édition de liens, `siliciumcraft.h`, `runtime.c`, `main.c`, `Makefile`, notices en français et en anglais). Un fichier présent n'est jamais écrasé. `make` (GCC) ou `make CLANG=1` (Clang et lld) produit `main.elf` et le copie dans le dossier lu par « Importer ».

`runtime.c` fournit la multiplication, la division 32 bits et `memcpy`, `memset`, `memmove`, `memcmp` : RV32I n'a ni multiplication ni division. La division 64 bits et les nombres à virgule ne sont pas fournis. Le binaire de test `src/test/resources/ckit/main.elf` vient de Clang 22 et lld ; la chaîne GCC n'a pas été essayée.

## CPU conçu par le joueur : la certification

Simuler un CPU entier porte par porte est beaucoup trop lent pour tourner en continu dans le monde.

1. Le joueur place son CPU sur un **banc de certification** : la puce gravée, essayée à son tier, ou le plan logique seul, essayé au tier 1 pour le mettre au point avant de payer une gravure.
2. Le banc fait tourner la suite **rv32ui** des [riscv-tests officiels](https://github.com/riscv-software-src/riscv-tests) en simulation porte par porte, en **comparant pas à pas** avec l'émulateur de référence : registre écrit, valeur et accès mémoire de chaque instruction.
3. Si tout passe, le CPU est **certifié**. Il tourne alors sur l'émulateur rapide, avec :
   - son propre **f_max** (analyse temporelle, `06-SIMULATION-LOGIQUE.md`) ;
   - son propre **CPI** moyen, mesuré pendant les tests (monocycle : 1 ; multicycle : 3–5 ; pipeline : ~1,2 avec les aléas).
4. Si un test échoue, le banc affiche l'instruction fautive, la valeur attendue et la valeur obtenue : c'est un outil de **débogage matériel**.

### Interface imposée au CPU du joueur

Pour que le banc puisse le piloter, le design doit exposer :

| Port | Largeur | Sens |
| --- | --- | --- |
| `clk`, `reset` | 1 | Entrée |
| `imem_addr` / `imem_data` | 32 / 32 | Sortie / entrée |
| `dmem_addr`, `dmem_wdata`, `dmem_we`, `dmem_be` | 32, 32, 1, 4 | Sorties |
| `dmem_rdata` | 32 | Entrée |
| `debug_retire` | 1 | Sortie : une instruction se termine pendant ce cycle |
| `debug_rd`, `debug_data` | 5, 32 | Sorties : registre écrit par cette instruction (0 si aucun) et valeur écrite |
| `debug_halt` | 1 | Sortie : cette instruction arrête le processeur (ECALL, EBREAK, instruction illégale) |

La mémoire se lit sans horloge et s'écrit au front montant, comme une vraie SRAM asynchrone. Les adresses sont celles du mot : le CPU choisit lui-même l'octet ou le demi-mot.

### Règles de conception

Le banc refuse un plan, avec la raison, si l'une de ces règles n'est pas suivie :

- **Une seule horloge.** `clk` va directement à l'entrée CLK des bascules D, et nulle part ailleurs : ni horloge divisée, ni horloge validée par une porte. Pour figer un registre, on reboucle sa sortie par un multiplexeur.
- **Seules les bascules D mémorisent** : aucun verrou.
- **Aucune boucle sans bascule**, mémoires comprises. En particulier, `dmem_addr`, `dmem_wdata`, `dmem_we` et `dmem_be` ne dépendent pas de `dmem_rdata` sans passer par une bascule.
- **Reset synchrone**, maintenu pendant 4 fronts. Les registres x1 à x31 n'ont pas besoin d'être remis à zéro.
- **Une instruction de stockage écrit une seule fois**, au plus tard dans le cycle où elle se termine (`debug_retire`). Une instruction annulée par un saut n'écrit rien.
- **Au plus 64 cycles par instruction.**
- Le plan doit pouvoir être gravé : portes CMOS, 208 broches au plus.

L'horloge du banc est la plus rapide que permet l'analyse temporelle, avec des mémoires du même tier que la puce. Si le plan est correct, il fonctionne donc à sa f_max.

### Déroulement et mesure

- Les 41 programmes rv32ui, puis un **programme aléatoire** différent pour chaque puce : il attrape des fautes que rv32ui laisse passer, par exemple un `JALR` qui ne met pas le bit 0 à zéro.
- Au premier écart, le banc donne le test, l'adresse, l'instruction, la valeur attendue et la valeur obtenue.
- Le CPI est mesuré par famille d'instructions. Les cycles perdus après un saut pris sont comptés au saut.
- Un processeur monocycle de 15 500 portes demande 5 à 8 s de calcul, sur un fil à part. Tous les bancs du serveur se partagent ce fil, à tour de rôle.

### Le bloc

- Alimentation : **24 V, 96 W**. Sous 18 V, l'essai est suspendu, puis reprend où il en était.
- Le **certificat appartient au monde**, pas à l'item : toutes les puces du même plan et du même tier en profitent aussitôt, et un certificat ne peut pas être falsifié. Un châssis qui attendait ce processeur démarre dès que le certificat arrive.
- Le programme aléatoire se déduit du monde et de la puce : retirer puis remettre la puce ne change pas de programme, et un échec se reproduit.
- Un essai interrompu par un déchargement du chunk recommence du début ; un verdict rendu est sauvegardé.
- Entonnoirs : on pose par le haut et les côtés, on reprend par le bas une fois la puce jugée. Comparateur : 0 en cours, 1 pour un échec, 15 pour un processeur certifié.

### Un exemple complet

Les tests du mod contiennent un RV32I monocycle entièrement dessiné dans l'éditeur logique (`CpuDesign`) : 40 sous-circuits, 15 458 portes, 113 366 transistors, 208 broches. Au tier 2, il est certifié à 2,80 MHz avec un CPI de 1. Dans un châssis, il tourne à 1,24 MHz : ce sont les ROM de tier 1 (450 ns) qui le limitent, pas lui.

## CPU à jeu d'instructions libre (question ouverte)

Un CPU au jeu d'instructions maison (façon IM-1) resterait possible, mais il ne tournerait qu'en simulation porte par porte, donc lentement. À décider plus tard.
