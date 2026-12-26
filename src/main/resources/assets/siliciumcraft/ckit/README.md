# SiliciumCraft C kit

Everything needed to write a C program for the in-game RISC-V (RV32I) computer.

## Requirements

A cross compiler installed on your machine (the mod does not ship one), either:

- **GCC**: `riscv64-unknown-elf-gcc` (package `gcc-riscv64-unknown-elf`, or xPack RISC-V GCC with `make CROSS=riscv-none-elf-`);
- **Clang and lld**: `clang`, `ld.lld` and `llvm-objcopy`, with `make CLANG=1`.

You also need `make`. On Windows, `make`, `cp` and `rm` come with MSYS2 or WSL for instance.

## Use

1. In this folder: `make` (or `make CLANG=1`).
2. `main.elf` is copied one folder up.
3. In game: hold a program tape, open the terminal, **Import**, `main.elf`.
4. Burn the tape to a ROM card and put the card in the chassis.

## Files

| File | Role |
| --- | --- |
| `main.c` | your program (the example prints a few results and reads lines back) |
| `siliciumcraft.h` | I/O registers and small helpers |
| `crt0.s` | startup: stack, copy `.data`, clear `.bss`, `main`, then `ebreak` |
| `link.ld` | memory map; **raise it** if your ROM and RAM cards are bigger than tier 1 (16 KiB and 4 KiB) |
| `runtime.c` | multiply, divide, `memcpy`, `memset`: RV32I has no such instructions |
| `Makefile` | the build |

## Good to know

- ROM cannot be written: string literals and `const` data stay there. An initialised variable is copied to RAM at startup.
- No C library: no `printf`, no `malloc`. No floating point, no 64-bit division.
- In the terminal's debugger, an imported program has no labels. `llvm-objdump -d main.elf` or `riscv64-unknown-elf-objdump -d main.elf` give function addresses to set breakpoints on.
- `sc_breakpoint()` stops the program; "Continue" resumes right after it.
- The "C kit" button never overwrites an existing file. To get the original back, move yours away and click again.
