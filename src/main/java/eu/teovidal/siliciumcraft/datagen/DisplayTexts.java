package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

import eu.teovidal.siliciumcraft.recipe.ItemGuide;

/** Textes des afficheurs. */
final class DisplayTexts {

    static final List<ScreenTexts.Text> ALL = List.of(
            new ScreenTexts.Text("block.siliciumcraft.seven_segment", "7-Segment Display", "Afficheur 7 segments"),
            new ScreenTexts.Text("block.siliciumcraft.led_matrix", "8×8 LED Matrix", "Matrice de DEL 8×8"),
            new ScreenTexts.Text("message.siliciumcraft.seven_segment.offset", "Reads conductors %s to %s",
                    "Lit les conducteurs %s à %s"),
            new ScreenTexts.Text("message.siliciumcraft.led_matrix.address", "Matrix number %s",
                    "Matrice numéro %s"),
            new ScreenTexts.Text(ItemGuide.PREFIX + "displays",
                    "Power and bus reach any face but the front; adjacent displays share them. 7-segment: conductors "
                            + "a b c d e f g, point, from 0, 8, 16 or 24 (click to change), no built-in decoder. "
                            + "Matrix: 0-7 row data, 8-10 row, 11 write, 12-15 matrix number (click to set).",
                    "Le courant et le bus arrivent par toute face sauf la façade ; des afficheurs accolés les "
                            + "partagent. 7 segments : conducteurs a b c d e f g, point, à partir de 0, 8, 16 ou 24 "
                            + "(clic pour changer), sans décodeur. Matrice : 0-7 données, 8-10 ligne, 11 écriture, "
                            + "12-15 numéro de la matrice (clic pour régler)."));

    private DisplayTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
