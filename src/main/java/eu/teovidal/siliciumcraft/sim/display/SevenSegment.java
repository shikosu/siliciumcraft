package eu.teovidal.siliciumcraft.sim.display;

import eu.teovidal.siliciumcraft.sim.board.BusWord;

/**
 * Entrées d'un afficheur 7 segments : 8 conducteurs a, b, c, d, e, f, g et point, dans cet ordre, à partir du
 * conducteur 0, 8, 16 ou 24. Aucun décodeur n'est intégré : le motif reçu est affiché tel quel.
 */
public final class SevenSegment {

    /** Nombre de conducteurs lus : sept segments et le point. */
    public static final int SEGMENTS = 8;
    /** Nombre de départs possibles sur un bus de 32 conducteurs. */
    public static final int OFFSETS = 4;

    private SevenSegment() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le premier conducteur qui suit celui-ci : 0, 8, 16, 24 puis de nouveau 0 */
    public static int nextOffset(int offset) {
        return (offset + SEGMENTS) % (OFFSETS * SEGMENTS);
    }

    /** @return le premier conducteur valide le plus proche par défaut, pour une valeur sauvegardée quelconque */
    public static int checkedOffset(int offset) {
        return Math.floorMod(offset / SEGMENTS, OFFSETS) * SEGMENTS;
    }

    /**
     * @param offset conducteur du segment a
     * @return un bit par segment allumé, le bit 0 pour a, le bit 7 pour le point
     */
    public static int segments(BusWord word, int offset) {
        return Conductors.ones(word) >>> offset & 0xFF;
    }
}
