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
    /** Assez pour « debug_retire », un port imposé aux processeurs. */
    public static final int MAX_REF_LENGTH = 16;
    /**
     * Broches de tous les éléments, toutes feuilles confondues. Sans ce plafond, une puce à 512
     * ports posée 512 fois sur 65 feuilles épuiserait la mémoire du serveur à la compilation.
     */
    public static final int MAX_TOTAL_PINS = 200_000;
    /** Bits des équipotentielles, toutes feuilles confondues (un bus de 32 bits en compte 32). */
    public static final int MAX_TOTAL_BITS = 500_000;

    private LogicLimits() {
    }
}
