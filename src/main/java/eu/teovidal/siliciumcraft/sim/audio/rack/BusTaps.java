package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Où le rack prend ses signaux sur les 32 conducteurs du bus.
 *
 * @param converters premier conducteur lu par le convertisseur de chaque emplacement ; 0 s'il n'y en a pas
 * @param gates      conducteur de chaque porte du panneau, dans l'ordre {@link RackSource#GATE_A}, {@code GATE_B}
 */
public record BusTaps(List<Integer> converters, List<Integer> gates) {

    /** Conducteurs d'un bus. */
    public static final int CONDUCTORS = 32;
    /** Un convertisseur commence à un multiple de 8 : ses bits restent dans des octets entiers. */
    public static final int CONVERTER_STEP = 8;
    public static final int GATES = 2;

    /** Les portes suivent un premier convertisseur de 8 bits. */
    public static final BusTaps INITIAL =
            new BusTaps(Collections.nCopies(RackSettings.SLOTS, 0), List.of(8, 9));

    public BusTaps {
        converters = List.copyOf(converters);
        gates = List.copyOf(gates);
        if (converters.size() != RackSettings.SLOTS || gates.size() != GATES) {
            throw new IllegalArgumentException(converters.size() + " emplacements et " + gates.size() + " portes");
        }
        converters.forEach(rank -> require(rank, rank % CONVERTER_STEP == 0));
        gates.forEach(rank -> require(rank, true));
    }

    private static void require(int rank, boolean aligned) {
        if (rank < 0 || rank >= CONDUCTORS || !aligned) {
            throw new IllegalArgumentException("Conducteur impossible : " + rank);
        }
    }

    BusTaps withConverter(int slot, int firstRank) {
        return new BusTaps(changed(converters, slot, firstRank), gates);
    }

    BusTaps withGate(int gate, int rank) {
        return new BusTaps(converters, changed(gates, gate, rank));
    }

    private static List<Integer> changed(List<Integer> all, int index, int value) {
        List<Integer> changed = new ArrayList<>(all);
        changed.set(index, value);
        return changed;
    }
}
