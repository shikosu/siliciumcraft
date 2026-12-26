# Kit C de SiliciumCraft

De quoi écrire en C un programme pour l'ordinateur RISC-V (RV32I) du jeu.

## Il faut

Un compilateur croisé installé sur votre machine (le mod n'en fournit pas), au choix :

- **GCC** : `riscv64-unknown-elf-gcc` (paquet `gcc-riscv64-unknown-elf`, ou xPack RISC-V GCC avec `make CROSS=riscv-none-elf-`) ;
- **Clang et lld** : `clang`, `ld.lld` et `llvm-objcopy`, avec `make CLANG=1`.

Il faut aussi `make`. Sous Windows, `make` et les commandes `cp` et `rm` viennent par exemple de MSYS2 ou de WSL.

## Utiliser

1. Dans ce dossier : `make` (ou `make CLANG=1`).
2. `main.elf` est copié dans le dossier du dessus.
3. En jeu : tenez une bande programme, ouvrez le terminal, **Importer**, `main.elf`.
4. Gravez la bande sur une carte ROM, mettez la carte dans le châssis.

## Les fichiers

| Fichier | Rôle |
| --- | --- |
| `main.c` | votre programme (l'exemple affiche des calculs et relit des lignes) |
| `siliciumcraft.h` | registres d'entrées-sorties et petites fonctions |
| `crt0.s` | démarrage : pile, copie de `.data`, mise à zéro de `.bss`, `main`, puis `ebreak` |
| `link.ld` | carte mémoire ; **à agrandir** si vos cartes ROM et RAM sont plus grosses que celles de tier 1 (16 Kio et 4 Kio) |
| `runtime.c` | multiplication, division, `memcpy`, `memset` : RV32I n'a pas ces instructions |
| `Makefile` | la construction |

## À savoir

- La ROM ne s'écrit pas : une chaîne `"..."` et un `const` y restent. Une variable initialisée est copiée en RAM au démarrage.
- Pas de bibliothèque C : ni `printf` ni `malloc`. Pas de nombres à virgule ni de division sur 64 bits.
- Dans le débogueur du terminal, un programme importé n'a pas d'étiquettes. `llvm-objdump -d main.elf` ou `riscv64-unknown-elf-objdump -d main.elf` donnent les adresses des fonctions pour y poser des points d'arrêt.
- `sc_breakpoint()` arrête le programme ; « Continuer » reprend juste après.
- Le bouton « Kit C » n'écrase jamais un fichier présent. Pour repartir de l'original, déplacez le fichier puis recliquez.
