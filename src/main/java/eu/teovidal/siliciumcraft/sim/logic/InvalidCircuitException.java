package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Levée quand un circuit logique est mal construit : nom en double, fil sans
 * source, sous-circuit inconnu, récursion… Le message dit quoi et où.
 */
public class InvalidCircuitException extends IllegalArgumentException {

    /** @param message description de l'erreur, en français */
    public InvalidCircuitException(String message) {
        super(message);
    }
}
