package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

/** Fenêtre, emplacements et barre de progression, dessinés par code et communs à plusieurs écrans. */
final class WindowStyle {

    static final int SHADOW = 0xFF555555;
    static final int OUTPUT_BORDER = 0xFFB87333;
    static final int TEXT = 0x404040;
    static final int ERROR_TEXT = 0xA01010;

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int BAR_BACKGROUND = 0xFF373737;
    private static final int BAR_FILL = 0xFF3FA34D;

    private WindowStyle() {
        // Classe utilitaire : pas d'instance.
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, SHADOW);
        graphics.fill(x, y, x + width - 2, y + height - 2, LIGHT);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL);
    }

    /**
     * @param firstOutput rang de la première sortie, dessinée avec un bord de cuivre
     * @param endOutput   rang qui suit la dernière sortie
     */
    static void slots(GuiGraphics graphics, List<Slot> slots, int left, int top, int firstOutput, int endOutput) {
        for (int i = 0; i < slots.size(); i++) {
            int x = left + slots.get(i).x;
            int y = top + slots.get(i).y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, i >= firstOutput && i < endOutput ? OUTPUT_BORDER : SHADOW);
            graphics.fill(x, y, x + 17, y + 17, LIGHT);
            graphics.fill(x, y, x + 16, y + 16, SLOT_BACKGROUND);
        }
    }

    /** @param progress de 0 à 1 */
    static void bar(GuiGraphics graphics, int x, int y, int width, int height, float progress) {
        graphics.fill(x, y, x + width, y + height, BAR_BACKGROUND);
        int filled = Math.round(Math.clamp(progress, 0.0F, 1.0F) * (width - 2));
        graphics.fill(x + 1, y + 1, x + 1 + filled, y + height - 1, BAR_FILL);
    }
}
