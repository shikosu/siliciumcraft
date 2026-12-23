package eu.teovidal.siliciumcraft.sim.cpu;

/** Familles d'instructions qui n'ont pas la même durée : un pipeline perd des cycles après un saut pris. */
public enum InstrClass {
    /** Calculs, et FENCE qui ne fait rien. */
    ALU,
    LOAD,
    STORE,
    BRANCH_TAKEN,
    BRANCH_NOT_TAKEN,
    JUMP;

    /**
     * @param word   instruction exécutée, légale
     * @param jumped vrai si l'instruction suivante n'est pas celle qui la suit en mémoire
     */
    public static InstrClass of(int word, boolean jumped) {
        return switch (Rv32Encoding.opcode(word)) {
            case Rv32Encoding.LOAD -> LOAD;
            case Rv32Encoding.STORE -> STORE;
            case Rv32Encoding.BRANCH -> jumped ? BRANCH_TAKEN : BRANCH_NOT_TAKEN;
            case Rv32Encoding.JAL, Rv32Encoding.JALR -> JUMP;
            default -> ALU;
        };
    }
}
