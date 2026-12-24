package eu.teovidal.siliciumcraft.client.screen;

import javax.annotation.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Fiche sur papier : titre, bandeau du verdict, et retour à l'écran précédent. */
abstract class PaperReportScreen extends Screen {

    static final int INK = 0xFF1E2430;
    static final int RULE = 0xFFB9B29A;
    static final int PADDING = 8;
    private static final int PAPER = 0xFFF2EEDF;
    private static final int PASS = 0xFF1E7A3C;
    private static final int FAIL = 0xFFB3261E;
    /** Bas du bandeau, depuis le haut de la fiche. */
    static final int BANNER_BOTTOM = 27;

    @Nullable
    private final Screen parent;
    private final String designName;

    /** @param parent écran à retrouver à la fermeture ; {@code null} pour revenir au jeu */
    PaperReportScreen(@Nullable Screen parent, String designName) {
        super(Component.translatable("screen.siliciumcraft.report.title"));
        this.parent = parent;
        this.designName = designName;
    }

    void addDoneButton(int y, int height) {
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 50, y, 100, height).build());
    }

    /** Fond, papier, titre et bandeau. */
    void renderCard(GuiGraphics graphics, int left, int top, int cardWidth, int cardHeight, Component verdict,
                    boolean accepted) {
        graphics.fill(0, 0, width, height, 0xD0101418);
        graphics.fill(left, top, left + cardWidth, top + cardHeight, PAPER);
        graphics.renderOutline(left + 2, top + 2, cardWidth - 4, cardHeight - 4, RULE);
        Component heading = Component.translatable("screen.siliciumcraft.report.heading",
                designName.isBlank()
                        ? Component.translatable("screen.siliciumcraft.report.unnamed")
                        : Component.literal(designName));
        graphics.drawString(font, font.plainSubstrByWidth(heading.getString(), cardWidth - 2 * PADDING),
                left + PADDING, top + 5, INK, false);
        graphics.fill(left + PADDING, top + 15, left + cardWidth - PADDING, top + BANNER_BOTTOM,
                accepted ? PASS : FAIL);
        drawFitted(graphics, verdict, left + PADDING + 4, top + 17, cardWidth - 2 * PADDING - 8, 0xFFFFFFFF);
    }

    /** Écrit un texte, resserré en largeur s'il dépasse : jamais coupé ni à cheval sur son voisin. */
    void drawFitted(GuiGraphics graphics, Component text, int x, int y, int maxWidth, int color) {
        int textWidth = font.width(text);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (textWidth > maxWidth) {
            graphics.pose().scale((float) maxWidth / textWidth, 1.0f, 1.0f);
        }
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
