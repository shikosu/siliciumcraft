package eu.teovidal.siliciumcraft.sim.cpu.asm;

import java.util.List;

/** Instruction de la source après analyse ; les pseudo-instructions sont déjà développées, sauf {@code li}. */
sealed interface Statement {

    int line();

    int column();

    /** Ce que désigne l'immédiat d'une instruction. */
    enum Relocation {
        /** Pas d'expression. */
        NONE,
        /** Constante, vérifiée selon le format. */
        CONSTANT,
        /** {@code %hi()} */
        HI,
        /** {@code %lo()} */
        LO,
        /** {@code %pcrel_hi()} ; aussi le premier mot de {@code la}, {@code call}… */
        PCREL_HI,
        /** {@code %pcrel_lo(étiquette)} : l'expression désigne l'{@code auipc} associé. */
        PCREL_LO,
        /** Second mot d'une paire développée : relatif au mot précédent. */
        PAIR_LO,
        /** Adresse visée par un branchement ou un saut. */
        TARGET
    }

    record Section(Kind kind, int line, int column) implements Statement {
        enum Kind { TEXT, RODATA, BSS, DISCARDED }
    }

    record Label(String name, int line, int column) implements Statement {
    }

    record Instruction(Rv32Op op, int rd, int rs1, int rs2, Relocation relocation, Expr expr, int line,
            int column) implements Statement {
    }

    /** @param low vrai pour {@code li rd, %lo(…)}, qui tient toujours en un mot */
    record LoadImmediate(int rd, Expr expr, boolean low, int line, int column) implements Statement {
    }

    /** {@code .byte}, {@code .half}, {@code .word}. */
    record Data(int size, List<Expr> values, int line, int column) implements Statement {
    }

    record Bytes(byte[] bytes, int line, int column) implements Statement {
    }

    /** {@code .space} ; {@code value} peut être {@code null}. */
    record Space(Expr count, Expr value, int line, int column) implements Statement {
    }

    /** @param fill valeur de remplissage ou {@code null} ; @param max octets sautés au plus, ou {@code null} */
    record Align(Expr amount, boolean powerOfTwo, Expr fill, Expr max, int line, int column) implements Statement {
    }

    record Org(Expr offset, Expr fill, int line, int column) implements Statement {
    }

    record Equ(String name, Expr value, int line, int column) implements Statement {
    }
}
