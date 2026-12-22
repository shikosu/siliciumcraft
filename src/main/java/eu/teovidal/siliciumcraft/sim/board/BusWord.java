package eu.teovidal.siliciumcraft.sim.board;

import eu.teovidal.siliciumcraft.sim.logic.Signal;

/**
 * Ce qui pilote les 32 conducteurs d'une face ou d'un câble de bus, un bit par conducteur et un
 * masque par niveau. Un conducteur absent des trois masques n'est piloté par personne (Z).
 *
 * <p>Réunir deux mots est un simple OU : le résultat ne dépend donc pas de l'ordre dans lequel on
 * parcourt les appareils reliés.
 *
 * @param low     conducteurs qu'une sortie met à 0
 * @param high    conducteurs qu'une sortie met à 1
 * @param unknown conducteurs pilotés à un niveau indéterminé
 */
public record BusWord(int low, int high, int unknown) {

    /** Personne ne pilote rien. */
    public static final BusWord NONE = new BusWord(0, 0, 0);

    public BusWord merge(BusWord other) {
        return new BusWord(low | other.low, high | other.high, unknown | other.unknown);
    }

    /** @return ce mot, avec en plus une sortie de ce niveau sur ce conducteur */
    BusWord drive(int rank, Signal level) {
        int bit = 1 << rank;
        return switch (level) {
            case LOW -> new BusWord(low | bit, high, unknown);
            case HIGH -> new BusWord(low, high | bit, unknown);
            case X -> new BusWord(low, high, unknown | bit);
            case Z -> this;
        };
    }

    /** @return le niveau d'un conducteur ; X si deux sorties se contredisent */
    public Signal signal(int rank) {
        boolean isLow = (low >>> rank & 1) != 0;
        boolean isHigh = (high >>> rank & 1) != 0;
        if ((unknown >>> rank & 1) != 0 || isLow && isHigh) {
            return Signal.X;
        }
        return isLow ? Signal.LOW : isHigh ? Signal.HIGH : Signal.Z;
    }

    /** @return les conducteurs en court-circuit : une sortie à 0 contre une sortie à 1 */
    public int conflicts() {
        return low & high;
    }
}
