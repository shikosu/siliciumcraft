package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Levée quand un circuit logique est mal construit : nom en double, fil sans
 * source, sous-circuit inconnu, récursion… Le message dit quoi et où.
 */
public class InvalidCircuitException extends IllegalArgumentException {

    /** Ce qui ne va pas, quand l'éditeur sait le dire dans la langue du joueur. */
    public enum Fault {
        OTHER,
        /** Deux sources (entrée, constante) sur le même nœud. */
        SHORT,
        /** Fil lu que rien ne pilote. */
        UNDRIVEN,
        /** Sous-circuit qui se contient, ou hiérarchie ou circuit trop grands. */
        HIERARCHY
    }

    private final Fault fault;
    private final String culprit;

    /** @param message description de l'erreur, en français */
    public InvalidCircuitException(String message) {
        this(message, Fault.OTHER, "");
    }

    /** @param culprit chemin aplati de l'élément en cause, par ex. {@code IC3/U7} ; vide s'il est inconnu */
    public InvalidCircuitException(String message, Fault fault, String culprit) {
        super(message);
        this.fault = fault;
        this.culprit = culprit;
    }

    public Fault fault() {
        return fault;
    }

    public String culprit() {
        return culprit;
    }
}
