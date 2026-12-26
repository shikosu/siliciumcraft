package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.client.screen.ToolbarLayout.Place;

/**
 * Places de la barre de simulation de l'éditeur logique, sous la feuille, en pixels d'interface et comptées depuis le
 * bord gauche de la feuille. À 320 pixels d'écran, la feuille n'en a que 114 : les boutons se serrent, la fréquence
 * maximale s'écrit dans le bouton du chemin critique, et le temps simulé disparaît. Sans import Minecraft : un test
 * vérifie que rien ne déborde.
 *
 * @param compact vrai si la feuille est trop étroite pour la disposition entière
 * @param speed   place du texte de la vitesse, entre « − » et « + »
 * @param clock   place du temps simulé ; largeur nulle s'il n'y en a pas
 * @param path    bouton du chemin critique
 * @param limit   place de la fréquence maximale ; largeur nulle si elle est dans le bouton
 */
record SimBarLayout(boolean compact, Place play, Place step, Place slower, Place speed, Place faster, Place clock,
                    Place path, Place limit) {

    /** De quoi écrire « boucle, pas de f_max » à côté du bouton du chemin critique. */
    private static final int FULL_WIDTH = 190;
    private static final int MARGIN = 2;
    private static final int SMALL_BUTTON = 12;

    static SimBarLayout of(int sheetWidth) {
        if (sheetWidth >= FULL_WIDTH) {
            return new SimBarLayout(false, new Place(3, 18), new Place(23, 18), new Place(45, SMALL_BUTTON),
                    new Place(58, 56), new Place(115, SMALL_BUTTON), new Place(130, sheetWidth - 132),
                    new Place(3, 70), new Place(78, sheetWidth - 80));
        }
        int faster = sheetWidth - MARGIN - SMALL_BUTTON;
        return new SimBarLayout(true, new Place(MARGIN, 16), new Place(19, 16), new Place(36, SMALL_BUTTON),
                new Place(49, faster - 50), new Place(faster, SMALL_BUTTON), new Place(sheetWidth, 0),
                new Place(MARGIN, sheetWidth - 2 * MARGIN), new Place(sheetWidth, 0));
    }
}
