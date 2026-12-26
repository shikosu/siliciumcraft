package eu.teovidal.siliciumcraft.sim.board;

/**
 * Emplacement d'un port sur une carte. Une face porte {@link #CONDUCTORS} conducteurs, numérotés à
 * partir de 0 : un port de 8 bits au rang 0 occupe les rangs 0 à 7.
 *
 * @param face      face de la carte
 * @param firstRank rang du bit de poids faible
 */
public record PinSlot(BoardFace face, int firstRank) {

    public static final int CONDUCTORS = 32;

    public PinSlot {
        if (firstRank < 0 || firstRank >= CONDUCTORS) {
            throw new IllegalArgumentException("Rang hors de la face : " + firstRank);
        }
    }

    /** @return {@code true} si un port de cette largeur tient à partir de ce rang */
    boolean holds(int width) {
        return firstRank + width <= CONDUCTORS;
    }

    /** @return les conducteurs occupés par un port de cette largeur, un bit par rang */
    int mask(int width) {
        return (width == CONDUCTORS ? -1 : (1 << width) - 1) << firstRank;
    }
}
