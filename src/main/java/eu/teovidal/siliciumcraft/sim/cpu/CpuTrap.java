package eu.teovidal.siliciumcraft.sim.cpu;

/**
 * Arrêt du processeur : l'instruction en cours n'a eu aucun effet, et {@code pc} la désigne encore.
 *
 * <p>C'est une exception Java, comme en C#, mais sans pile d'appels : elle décrit le programme émulé, pas
 * un défaut du mod, et sa construction reste ainsi peu coûteuse.
 */
public final class CpuTrap extends RuntimeException {

    /** Causes d'arrêt ; {@code ECALL} et {@code EBREAK} sont demandées par le programme. */
    public enum Cause {
        ILLEGAL_INSTRUCTION,
        MISALIGNED_JUMP,
        MISALIGNED_LOAD,
        MISALIGNED_STORE,
        FETCH_FAULT,
        LOAD_FAULT,
        STORE_FAULT,
        ECALL,
        EBREAK,
        /** Point d'arrêt du débogueur : l'instruction n'est pas encore exécutée. */
        BREAKPOINT
    }

    private final Cause cause;
    private final int value;

    /** @param value adresse fautive, ou code de l'instruction illégale ; 0 si sans objet */
    public CpuTrap(Cause cause, int value) {
        super(cause + " 0x" + Integer.toHexString(value), null, false, false);
        this.cause = cause;
        this.value = value;
    }

    public Cause reason() {
        return cause;
    }

    public int value() {
        return value;
    }
}
