package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.client.ProgramDraft;
import eu.teovidal.siliciumcraft.client.ProgramFolder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

/**
 * Posée avant l'éditeur quand un brouillon attend : le reprendre ou l'ignorer. Sortir sans choisir le garde.
 */
public class ProgramDraftScreen extends TerminalChildScreen {

    private static final int TEXT = 0xFFE0E4EA;
    private static final int TITLE = 0xFFFFD54A;

    private final InteractionHand hand;
    private final String tapeName;
    private final String tapeText;
    private final ProgramDraft draft;
    private MultiLineLabel explanation = MultiLineLabel.EMPTY;

    ProgramDraftScreen(TerminalScreen terminal, InteractionHand hand, String tapeName, String tapeText,
                       ProgramDraft draft) {
        super(Component.translatable("screen.siliciumcraft.draft.title"), terminal);
        this.hand = hand;
        this.tapeName = tapeName;
        this.tapeText = tapeText;
        this.draft = draft;
    }

    @Override
    protected void init() {
        explanation = MultiLineLabel.create(font, Component.translatable("screen.siliciumcraft.draft.found",
                draft.name().isBlank()
                        ? Component.translatable("screen.siliciumcraft.draft.unnamed") : draft.name(), draft.text().lines().count()),
                Math.min(300, width - 20));
        int y = height / 2 + 10;
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.draft.resume"),
                b -> open(draft)).bounds(width / 2 - 154, y, 150, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.draft.ignore"), b -> {
            ProgramFolder.deleteDraft();
            open(null);
        }).bounds(width / 2 + 4, y, 150, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> back())
                .bounds(width / 2 - 75, y + 24, 150, 20).build());
    }

    private void open(ProgramDraft resumed) {
        ProgramEditorScreen editor = new ProgramEditorScreen(terminal(), hand, tapeName, tapeText);
        if (resumed != null) {
            editor.resume(resumed);
        }
        minecraft.setScreen(editor);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 40, TITLE);
        explanation.renderCentered(graphics, width / 2, height / 2 - 24, 10, TEXT);
    }
}
