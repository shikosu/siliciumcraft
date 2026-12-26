package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Liste des programmes livrés avec le mod : un clic remplace le texte de l'éditeur (Ctrl+Z l'annule). */
class ProgramExamplesScreen extends TerminalChildScreen {

    private static final int ROW = 24;
    private static final int TOP = 28;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int TITLE = 0xFFFFD54A;

    private final ProgramEditorScreen editor;

    ProgramExamplesScreen(ProgramEditorScreen editor) {
        super(Component.translatable("screen.siliciumcraft.programs.title"), editor.terminal());
        this.editor = editor;
    }

    private static String key(ExampleProgram example) {
        return "screen.siliciumcraft.programs." + example.name().toLowerCase(Locale.ROOT);
    }

    @Override
    protected void init() {
        ExampleProgram[] examples = ExampleProgram.values();
        for (int i = 0; i < examples.length; i++) {
            ExampleProgram example = examples[i];
            addRenderableWidget(Button.builder(Component.translatable(key(example)), button -> {
                editor.open(example);
                onClose();
            }).bounds(8, TOP + i * ROW, 100, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(width / 2 - 50, height - 24, 100, 18).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(editor);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, TITLE);
        ExampleProgram[] examples = ExampleProgram.values();
        for (int i = 0; i < examples.length; i++) {
            List<FormattedCharSequence> lines =
                    font.split(Component.translatable(key(examples[i]) + ".help"), width - 124);
            for (int line = 0; line < Math.min(2, lines.size()); line++) {
                graphics.drawString(font, lines.get(line), 116, TOP + i * ROW + 1 + line * 10,
                        line == 0 ? TEXT : DIM_TEXT, false);
            }
        }
    }
}
