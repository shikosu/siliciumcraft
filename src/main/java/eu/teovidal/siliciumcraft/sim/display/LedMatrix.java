package eu.teovidal.siliciumcraft.sim.display;

import eu.teovidal.siliciumcraft.sim.board.BusWord;

/**
 * Registre d'une matrice de 8×8 LED : un verrou de 8 bits par ligne, comme un 74HC259 adressable.
 *
 * <p>Conducteurs : 0 à 7, les données de la ligne ; 8 à 10, le numéro de la ligne (0 en haut) ; 11, l'écriture ;
 * 12 à 15, le numéro de la matrice visée. <b>La ligne est mémorisée à chaque tick où l'écriture vaut 1</b> et où les
 * conducteurs 12 à 15 portent le numéro de la matrice : c'est un verrou à niveau, pas à front. À 0, rien ne bouge.
 *
 * <p>L'image tient dans un {@code long} : l'octet {@code r} est la ligne {@code r}, et son bit 7 la colonne de gauche,
 * comme on écrit un nombre binaire.
 */
public final class LedMatrix {

    /** Côté de la matrice, en points. */
    public static final int SIZE = 8;
    /** Conducteur du bit 0 des données. */
    public static final int DATA = 0;
    /** Conducteur du bit 0 du numéro de ligne. */
    public static final int ROW = 8;
    /** Conducteur d'écriture. */
    public static final int WRITE = 11;
    /** Conducteur du bit 0 du numéro de matrice. */
    public static final int SELECT = 12;
    /** Numéros de matrice possibles : 4 conducteurs. */
    public static final int ADDRESSES = 16;

    private LedMatrix() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'image après ce tick */
    public static long write(long image, BusWord word, int address) {
        int ones = Conductors.ones(word);
        if ((ones >>> WRITE & 1) == 0 || (ones >>> SELECT & (ADDRESSES - 1)) != address) {
            return image;
        }
        int shift = (ones >>> ROW & (SIZE - 1)) * SIZE;
        return image & ~(0xFFL << shift) | (long) (ones >>> DATA & 0xFF) << shift;
    }

    /** @return vrai si le point est allumé ; la colonne 0 est à gauche */
    public static boolean dot(long image, int row, int column) {
        return (image >>> row * SIZE + SIZE - 1 - column & 1) != 0;
    }
}
