package eu.teovidal.siliciumcraft.sim.industry;

/** Nombre de cartes identiques que porte un panneau : plus une carte a de pièces, plus elle est grande. */
public final class PanelLayout {

    /** Cartes par panneau, au plus. */
    public static final int MAX_BOARDS = 8;

    /** Pièces d'une carte au plus, pour 8, 4 puis 2 cartes par panneau. Au-delà, une seule tient. */
    private static final int[] MAX_PARTS = {32, 128, 512};

    private PanelLayout() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param parts nombre de pièces d'une carte */
    public static int boards(int parts) {
        int boards = MAX_BOARDS;
        for (int limit : MAX_PARTS) {
            if (parts <= limit) {
                return boards;
            }
            boards /= 2;
        }
        return boards;
    }
}
