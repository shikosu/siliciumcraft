package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Ensemble de numéros de portes, parcouru dans l'ordre croissant : un {@code BitSet} réduit à ce que la
 * boucle du simulateur utilise, sans ses vérifications à chaque appel.
 */
final class GateSet {

    private final long[] words;
    private final int size;
    /** Aucun mot avant celui-ci n'est occupé. */
    private int lowest;

    GateSet(int size) {
        this.size = size;
        this.words = new long[size + 63 >>> 6];
    }

    void add(int index) {
        int word = index >>> 6;
        words[word] |= 1L << index; // Java ne garde que les 6 bits de poids faible du décalage
        if (word < lowest) {
            lowest = word;
        }
    }

    void addAll() {
        for (int index = 0; index < size; index++) {
            add(index);
        }
    }

    void remove(int index) {
        words[index >>> 6] &= ~(1L << index);
    }

    /** @return le plus petit numéro présent, ou −1 */
    int first() {
        for (; lowest < words.length; lowest++) {
            if (words[lowest] != 0) {
                return lowest * 64 + Long.numberOfTrailingZeros(words[lowest]);
            }
        }
        return -1;
    }
}
