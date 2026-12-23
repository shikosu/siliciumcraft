package eu.teovidal.siliciumcraft.sim.cpu.asm;

/** Arbre d'une expression entière. {@code depth} borne la récursion à l'évaluation. */
sealed interface Expr {

    int line();

    int column();

    default int depth() {
        return 1;
    }

    record Number(long value, int line, int column) implements Expr {
    }

    record Symbol(String name, int line, int column) implements Expr {
    }

    /** Référence {@code 1f} (vers l'avant) ou {@code 1b} (vers l'arrière) à une étiquette numérique. */
    record Local(long number, boolean forward, int line, int column) implements Expr {
    }

    /** Le symbole {@code .} : adresse de ce qui est en cours d'assemblage. */
    record Here(int line, int column) implements Expr {
    }

    /** @param operator {@code -}, {@code +} ou {@code ~} */
    record Unary(String operator, Expr operand, int depth, int line, int column) implements Expr {
    }

    record Binary(String operator, Expr left, Expr right, int depth, int line, int column) implements Expr {
    }
}
