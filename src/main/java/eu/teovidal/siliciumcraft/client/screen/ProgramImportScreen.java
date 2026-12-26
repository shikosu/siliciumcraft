package eu.teovidal.siliciumcraft.client.screen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.client.CKit;
import eu.teovidal.siliciumcraft.client.ProgramFolder;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Liste des fichiers de {@code siliciumcraft/programs} : un clic écrit le fichier sur la bande. */
public class ProgramImportScreen extends TerminalChildScreen {

    private static final int ROW = 14;
    private static final int LIST_TOP = 40;
    private static final int LIST_WIDTH = 260;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int TITLE = 0xFFFFD54A;
    private static final int HOVER = 0x40FFFFFF;

    private List<Path> files = List.of();
    private int scroll;
    /** Résultat du dernier « Kit C », à la place de l'aide. */
    private Component report;

    public ProgramImportScreen(TerminalScreen terminal) {
        super(Component.translatable("screen.siliciumcraft.import.title"), terminal);
    }

    @Override
    protected void init() {
        files = ProgramFolder.list();
        int y = height - 24;
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.import.open_folder"),
                b -> Util.getPlatform().openPath(ProgramFolder.path()))
                .bounds(width / 2 - 158, y, 76, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.import.refresh"),
                b -> {
                    files = ProgramFolder.list();
                    scroll = 0;
                }).bounds(width / 2 - 79, y, 76, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.import.kit"),
                b -> writeKit()).bounds(width / 2, y, 76, 18).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> back())
                .bounds(width / 2 + 79, y, 76, 18).build());
    }

    /** Écrit le kit C dans le dossier des programmes, sans toucher à ce que le joueur y a modifié. */
    private void writeKit() {
        try {
            CKit.Result result = CKit.write(ProgramFolder.path());
            report = Component.translatable("screen.siliciumcraft.import.kit_written", result.written(),
                    result.kept(), CKit.FOLDER);
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Kit C non écrit", failure);
            report = Component.translatable("screen.siliciumcraft.import.kit_failed");
        }
    }

    private int rows() {
        return Math.max(1, (height - LIST_TOP - 30) / ROW);
    }

    /** @return le rang du fichier sous la souris, ou -1 */
    private int fileAt(double mouseX, double mouseY) {
        int left = (width - LIST_WIDTH) / 2;
        int row = (int) Math.floor((mouseY - LIST_TOP) / ROW);
        int index = row + scroll;
        return mouseX >= left && mouseX < left + LIST_WIDTH && row >= 0 && row < rows() && index < files.size()
                ? index : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int index = fileAt(mouseX, mouseY);
        if (button == 0 && index >= 0) {
            terminal().importFile(files.get(index));
            back();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY) * 3, 0, Math.max(0, files.size() - rows()));
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> dropped) {
        back();
        terminal().onFilesDrop(dropped);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, TITLE);
        Component help = report != null ? report : Component.translatable(files.isEmpty()
                ? "screen.siliciumcraft.import.empty" : "screen.siliciumcraft.import.help");
        graphics.drawCenteredString(font, help, width / 2, 24, DIM_TEXT);
        int left = (width - LIST_WIDTH) / 2;
        int hovered = fileAt(mouseX, mouseY);
        for (int row = 0; row < rows() && row + scroll < files.size(); row++) {
            Path file = files.get(row + scroll);
            int y = LIST_TOP + row * ROW;
            if (row + scroll == hovered) {
                graphics.fill(left, y, left + LIST_WIDTH, y + ROW, HOVER);
            }
            graphics.drawString(font, font.plainSubstrByWidth(file.getFileName().toString(), LIST_WIDTH - 60),
                    left + 4, y + 3, TEXT, false);
            String kind = ProgramFolder.isSource(file) ? "asm" : "bin";
            graphics.drawString(font, kind, left + LIST_WIDTH - 4 - font.width(kind), y + 3, DIM_TEXT, false);
        }
    }
}
