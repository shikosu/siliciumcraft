package eu.teovidal.siliciumcraft.sim.logicsheet;

/**
 * Tailles maximales d'un schéma logique (sans unité). <b>Ne jamais les baisser</b> : un plan déjà
 * enregistré dans un monde deviendrait illisible.
 */
public final class LogicLimits {

    /** Éléments et fils d'une feuille. */
    public static final int MAX_PARTS = 512;
    public static final int MAX_WIRES = 1024;
    /** Sous-circuits différents dans un même plan. */
    public static final int MAX_CHIPS = 64;
    /** Portes inventées différentes dans un même plan. */
    public static final int MAX_GATE_MODELS = 64;
    /** Largeur d'un bus, en bits. */
    public static final int MAX_WIDTH = 32;
    /** Coordonnée maximale, en pas de grille, dans les quatre directions. */
    public static final int MAX_COORDINATE = 512;
    public static final int MAX_NAME_LENGTH = 32;
    public static final int MAX_REF_LENGTH = 8;

    private LogicLimits() {
    }
}
