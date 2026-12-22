package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Levée quand un réseau garde trop de jonctions après fusion des câbles : le résoudre
 * dépasserait le budget de calcul d'un tick (règle 5 de {@code CLAUDE.md}).
 */
public class GridTooLargeException extends RuntimeException {

    /**
     * @param junctions    nombre de jonctions du réseau réduit
     * @param maxJunctions plafond accepté par le solveur
     */
    public GridTooLargeException(int junctions, int maxJunctions) {
        super("Réseau trop grand : " + junctions + " jonctions après fusion des câbles (maximum : "
                + maxJunctions + ").");
    }
}
