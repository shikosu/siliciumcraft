package eu.teovidal.siliciumcraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Chasse fixe avec la police du jeu : chaque caractère est dessiné seul, centré dans sa case. Aucune
 * police ni texture à ajouter, et les colonnes restent alignées. Les traits de cadre simples sont tracés à la
 * main pour se raccorder d'une case à l'autre.
 */
final class MonoText {

    static final int CELL_WIDTH = 6;
    static final int CELL_HEIGHT = 9;

    /** Cadres simples d'Unicode, et les branches de chacun : gauche, droite, haut, bas. */
    private static final String FRAMES = "─│┌┐└┘├┤┬┴┼";
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int UP = 4;
    private static final int DOWN = 8;
    private static final int[] ARMS = {LEFT | RIGHT, UP | DOWN, RIGHT | DOWN, LEFT | DOWN, RIGHT | UP, LEFT | UP,
            UP | DOWN | RIGHT, UP | DOWN | LEFT, LEFT | RIGHT | DOWN, LEFT | RIGHT | UP, LEFT | RIGHT | UP | DOWN};
    /** Point où les branches se croisent, dans la case. */
    private static final int MIDDLE_X = 2;
    private static final int MIDDLE_Y = 4;

    private MonoText() {
        // Classe utilitaire : pas d'instance.
    }

    static void draw(GuiGraphics graphics, Font font, char c, int x, int y, int color) {
        int frame = FRAMES.indexOf(c);
        if (frame >= 0) {
            frame(graphics, ARMS[frame], x, y, color);
        } else if (c != ' ') {
            // Sans passer par une String mise en forme : « § » s'affiche au lieu d'être un code.
            FormattedCharSequence glyph = FormattedCharSequence.forward(String.valueOf(c), Style.EMPTY);
            int margin = Math.max(0, (CELL_WIDTH - font.width(glyph) + 1) / 2);
            graphics.drawString(font, glyph, x + margin, y, color, false);
        }
    }

    private static void frame(GuiGraphics graphics, int arms, int x, int y, int color) {
        int middleX = x + MIDDLE_X;
        int middleY = y + MIDDLE_Y;
        if ((arms & (LEFT | RIGHT)) != 0) {
            graphics.fill((arms & LEFT) != 0 ? x : middleX, middleY,
                    (arms & RIGHT) != 0 ? x + CELL_WIDTH : middleX + 1, middleY + 1, color);
        }
        if ((arms & (UP | DOWN)) != 0) {
            graphics.fill(middleX, (arms & UP) != 0 ? y : middleY,
                    middleX + 1, (arms & DOWN) != 0 ? y + CELL_HEIGHT : middleY + 1, color);
        }
    }

    static void draw(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        for (int i = 0; i < text.length(); i++) {
            draw(graphics, font, text.charAt(i), x + i * CELL_WIDTH, y, color);
        }
    }
}
