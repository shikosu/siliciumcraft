#!/usr/bin/env python3
"""Écrit les corpus .s engendrés (li.s, random.s) ; les autres sont écrits à la main."""
import pathlib
import random
import sys

out = pathlib.Path(sys.argv[1])
rng = random.Random(0x5111C1)


def signed(v):
    v &= 0xFFFFFFFF
    return v - (1 << 32) if v >> 31 else v


# li : petits nombres décalés (cas « addi + slli » de llvm-mc), bords de %hi/%lo, valeurs au hasard.
values = [signed(k << n) for k in (-33, -32, -31, -3, -1, 1, 3, 31, 32, 33) for n in range(32)]
values += [signed(h + d) for h in (0, 0x1000, 0x7FFFF000, 0x80000000, 0xFFFFF000, 0x12345000)
           for d in (-2049, -2048, -2047, -1, 0, 1, 2046, 2047, 2048, 2049)]
values += [signed(rng.getrandbits(32)) for _ in range(300)]
values += [signed(rng.getrandbits(8) << rng.randrange(25)) for _ in range(300)]
lines = ["# Engendré par tools/riscv/gen_asm_corpus.py"]
for i, v in enumerate(values):
    lines.append(f"li x{i % 32}, {v}")
    if i % 7 == 0:
        lines.append(f"li a0, {v & 0xFFFFFFFF:#x}")  # même valeur, écrite sans signe
(out / "li.s").write_text("\n".join(lines) + "\n")

ABI = ("zero ra sp gp tp t0 t1 t2 s0 s1 a0 a1 a2 a3 a4 a5 a6 a7 s2 s3 s4 s5 s6 s7 s8 s9 s10 s11 "
       "t3 t4 t5 t6").split()


def reg():
    i = rng.randrange(32)
    return ABI[i] if rng.random() < 0.7 else f"x{i}"


def imm12():
    return rng.choice([-2048, 2047, -1, 0, 1, rng.randrange(-2048, 2048)])


R = "add sub sll slt sltu xor srl sra or and".split()
I = "addi slti sltiu xori ori andi".split()
SH = "slli srli srai".split()
LOAD = "lb lh lw lbu lhu".split()
STORE = "sb sh sw".split()
BR = "beq bne blt bge bltu bgeu bgt ble bgtu bleu".split()
BRZ = "beqz bnez blez bgez bltz bgtz".split()
U2 = "mv not neg seqz snez sltz sgtz".split()

COUNT = 3000
lines = ["# Engendré par tools/riscv/gen_asm_corpus.py"]
for n in range(COUNT):
    lines.append(f"L{n}:")
    kind = rng.randrange(12)
    # Cibles proches, en avant et en arrière : toujours à portée d'un branchement.
    target = f"L{max(0, min(COUNT - 1, n + rng.randrange(-300, 300)))}"
    if kind == 0:
        lines.append(f"{rng.choice(R)} {reg()}, {reg()}, {reg()}")
    elif kind == 1:
        lines.append(f"{rng.choice(I)} {reg()}, {reg()}, {imm12()}")
    elif kind == 2:
        lines.append(f"{rng.choice(SH)} {reg()}, {reg()}, {rng.randrange(32)}")
    elif kind == 3:
        lines.append(f"{rng.choice(LOAD)} {reg()}, {imm12()}({reg()})")
    elif kind == 4:
        lines.append(f"{rng.choice(STORE)} {reg()}, {imm12()}({reg()})")
    elif kind == 5:
        lines.append(f"{rng.choice(BR)} {reg()}, {reg()}, {target}")
    elif kind == 6:
        lines.append(f"{rng.choice(BRZ)} {reg()}, {target}")
    elif kind == 7:
        lines.append(f"{rng.choice(['lui', 'auipc'])} {reg()}, {rng.choice([0, 0xFFFFF, rng.randrange(1 << 20)])}")
    elif kind == 8:
        lines.append(rng.choice([f"jal {reg()}, {target}", f"j {target}", f"jal {target}",
                                 f"call {target}", f"tail {target}"]))
    elif kind == 9:
        lines.append(rng.choice([f"jalr {reg()}, {imm12()}({reg()})", f"jalr {reg()}, {reg()}, {imm12()}",
                                 f"jalr {reg()}", f"jr {reg()}", f"jr {imm12()}({reg()})",
                                 f"jalr {imm12()}({reg()})", f"jalr {reg()}, {reg()}"]))
    elif kind == 10:
        lines.append(f"{rng.choice(U2)} {reg()}, {reg()}")
    else:
        lines.append(rng.choice([f"la {reg()}, {target}", f"{rng.choice(LOAD)} {reg()}, {target}",
                                 f"{rng.choice(STORE)} {reg()}, {target}, {reg()}"]))
(out / "random.s").write_text("\n".join(lines) + "\n")
