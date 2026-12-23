package eu.teovidal.siliciumcraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Chasse fixe avec la police du jeu : chaque caractère est dessiné seul, centré dans sa case. Aucune
 * police ni texture à ajouter, et les colonnes restent alignées.
 */
final class MonoText {

    static final int CELL_WIDTH = 6;
    static final int CELL_HEIGHT = 9;

    private MonoText() {
        // Classe utilitaire : pas d'instance.
    }

    static void draw(GuiGraphics graphics, Font font, char c, int x, int y, int color) {
        if (c != ' ') {
            // Sans passer par une String mise en forme : « § » s'affiche au lieu d'être un code.
            FormattedCharSequence glyph = FormattedCharSequence.forward(String.valueOf(c), Style.EMPTY);
            int margin = Math.max(0, (CELL_WIDTH - font.width(glyph) + 1) / 2);
            graphics.drawString(font, glyph, x + margin, y, color, false);
        }
    }

    static void draw(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        for (int i = 0; i < text.length(); i++) {
            draw(graphics, font, text.charAt(i), x + i * CELL_WIDTH, y, color);
        }
    }
}
