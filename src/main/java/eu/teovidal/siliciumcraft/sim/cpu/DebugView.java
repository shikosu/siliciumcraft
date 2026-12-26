package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.List;

/**
 * Ce que le débogueur lit d'un ordinateur entre deux calculs.
 *
 * @param codeStart   adresse de la première instruction de {@code code}
 * @param code        instructions qui se suivent, {@link #CODE_WORDS} au plus ; s'arrête où la mémoire finit
 * @param memoryStart adresse du premier octet de {@code memory}, multiple de 16
 * @param memory      {@link #MEMORY_BYTES} octets au plus, à ne pas modifier ; s'arrête où la mémoire finit
 * @param breakpoints points d'arrêt posés
 */
public record DebugView(int codeStart, List<Integer> code, int memoryStart, byte[] memory,
                        List<Integer> breakpoints) {

    /** Lignes de désassemblage d'un écran de débogueur. */
    public static final int CODE_WORDS = 16;
    /** Lignes montrées avant {@code pc} quand la vue le suit. */
    public static final int LINES_BEFORE_PC = 5;
    public static final int MEMORY_BYTES = 256;
    public static final int MEMORY_ROW_BYTES = 16;

    public DebugView {
        code = List.copyOf(code);
        breakpoints = List.copyOf(breakpoints);
        if (code.size() > CODE_WORDS || memory.length > MEMORY_BYTES
                || breakpoints.size() > Computer.MAX_BREAKPOINTS) {
            throw new IllegalArgumentException("Vue de débogage trop grosse");
        }
    }

    /**
     * Où mène un défilement : remonter s'arrête au début de la zone (ROM, RAM…), au lieu de passer dans la
     * zone d'avant, qui n'a rien à montrer.
     *
     * @param delta déplacement en octets, négatif pour remonter
     */
    public static int scrolled(int start, int delta) {
        int region = start & -MemoryMap.REGION_BYTES;
        return delta < 0 && Integer.compareUnsigned(start - region, -delta) < 0 ? region : start + delta;
    }
}
