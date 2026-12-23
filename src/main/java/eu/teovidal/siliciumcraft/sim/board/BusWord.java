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

    /** @return ce mot, réduit à ses {@code width} premiers conducteurs */
    public BusWord firstRanks(int width) {
        int mask = width >= 32 ? -1 : (1 << width) - 1;
        return new BusWord(low & mask, high & mask, unknown & mask);
    }

    /**
     * @return la valeur en texte : « 1 » pour un conducteur, « 0x3F » pour un bus. Un chiffre
     *         hexadécimal dont un bit manque devient Z si personne ne le pilote, X sinon.
     */
    public String text(int width) {
        if (width == 1) {
            return signal(0).toString();
        }
        StringBuilder text = new StringBuilder("0x");
        for (int digit = (width - 1) / 4; digit >= 0; digit--) {
            int ranks = 0xF << 4 * digit;
            if (((low ^ high) & ~unknown & ranks) == ranks) { // chaque bit est à 0 ou à 1, sans conflit
                text.append(Character.toUpperCase(Character.forDigit(high >>> 4 * digit & 0xF, 16)));
            } else {
                text.append(((low | high | unknown) & ranks) == 0 ? 'Z' : 'X');
            }
        }
        return text.toString();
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
