package eu.teovidal.siliciumcraft.sim.schematic;

/**
 * Tailles maximales d'un schéma (sans unité, sauf mention). Elles bornent le coût d'une simulation
 * et la taille d'un paquet réseau.
 *
 * <p><b>Ne jamais les baisser</b> : un plan déjà enregistré dans un monde deviendrait illisible.
 */
public final class SchematicLimits {

    public static final int MAX_PARTS = 256;
    public static final int MAX_WIRES = 512;
    /** Une sonde = une voie d'oscilloscope. */
    public static final int MAX_PROBES = 4;
    /** Coordonnée maximale, en pas de grille, dans les quatre directions. */
    public static final int MAX_COORDINATE = 512;
    /** Nombre de paramètres d'un composant. */
    public static final int MAX_VALUES = 8;
    public static final int MAX_NAME_LENGTH = 32;
    public static final int MAX_REF_LENGTH = 8;
    /** Longueur d'un identifiant de type ou de paramètre. */
    public static final int MAX_ID_LENGTH = 32;
    /** Longueur maximale de la précision d'un défaut, telle qu'elle passe sur le réseau. */
    public static final int MAX_DETAIL_LENGTH = 128;
    /** Nœuds électriques d'un schéma simulé dans l'éditeur. */
    public static final int MAX_NODES = 128;
    /** Nœuds électriques d'un circuit passé au banc d'invention, qui tourne sur le serveur. */
    public static final int MAX_BENCH_NODES = 64;

    /** Nœuds électriques d'une carte analogique posée : son coût croît comme n³. */
    public static final int MAX_BOARD_NODES = 64;

    /**
     * Relais d'une carte posée. Un relais au repos coûte 0,03 ms par tick, mais un vibreur 1,2 ms et
     * dix vibreurs désynchronisés 40 ms : au-delà de 16, la carte ne suivrait plus du tout.
     */
    public static final int MAX_BOARD_RELAYS = 16;

    private SchematicLimits() {
    }
}
