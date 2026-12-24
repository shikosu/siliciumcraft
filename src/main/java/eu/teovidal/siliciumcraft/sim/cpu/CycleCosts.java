package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.Collections;
import java.util.List;

/**
 * Durée moyenne de chaque famille d'instructions, en 256<sup>es</sup> de cycle (format Q8, comme en virgule
 * fixe sur un DSP). Des entiers : deux exécutions du même programme comptent exactement les mêmes cycles.
 *
 * @param q8 un coût par {@link InstrClass}, dans l'ordre de l'énumération
 */
public record CycleCosts(List<Integer> q8) {

    /** Un cycle. */
    public static final int ONE = 256;
    /** Au-delà, le processeur est considéré comme bloqué (sans unité, en cycles par instruction). */
    public static final int MAX_CYCLES = 64;

    public CycleCosts {
        q8 = List.copyOf(q8);
        if (q8.size() != InstrClass.values().length
                || q8.stream().anyMatch(cost -> cost < ONE || cost > MAX_CYCLES * ONE)) {
            throw new IllegalArgumentException("Coûts impossibles : " + q8);
        }
    }

    /** @return des coûts tous égaux à ce nombre de cycles */
    public static CycleCosts uniform(int cycles) {
        return new CycleCosts(Collections.nCopies(InstrClass.values().length, cycles * ONE));
    }

    public int of(InstrClass family) {
        return q8.get(family.ordinal());
    }
}
