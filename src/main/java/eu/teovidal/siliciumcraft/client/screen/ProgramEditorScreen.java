package eu.teovidal.siliciumcraft.client.screen;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.client.ProgramDraft;
import eu.teovidal.siliciumcraft.client.ProgramFolder;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.network.UploadResultPayload;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SourceBuffer;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SourceBuffer.Move;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

/**
 * Éditeur du programme d'une bande. L'assemblage affiché ici n'est qu'un aperçu : « Assembler et
 * enregistrer » envoie le texte, et le serveur l'assemble lui-même.
 */
public class ProgramEditorScreen extends TerminalChildScreen {

    /** Demi-seconde de calme avant l'aperçu : un assemblage peut prendre 35 ms. */
    private static final int PREVIEW_TICKS = 10;
    private static final int LINE = 10;
    private static final int TOP = 26;
    private static final int ERROR_ROWS = 4;
    /** Les erreurs, la réponse du serveur et la position. */
    private static final int BOTTOM = ERROR_ROWS * LINE + 28;
    private static final int GUTTER = 6 * MonoText.CELL_WIDTH;
    private static final int SCROLLBAR = 6;
    private static final int WHEEL_LINES = 3;
    /** Constante de temps du défilement, en millisecondes. */
    private static final double SCROLL_MS = 45.0;
    /** Un brouillon toutes les 3 s au plus tant que le texte change. */
    private static final int DRAFT_TICKS = 60;

    private static final int BACKGROUND = 0xFF15181D;
    private static final int GUTTER_FILL = 0xFF1E222A;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int COMMENT = 0xFF7F9A7F;
    private static final int DIM_TEXT = 0xFF7A828E;
    private static final int TITLE = 0xFFFFD54A;
    private static final int SELECTION = 0x804070C0;
    private static final int CARET = 0xFFFFFFFF;
    private static final int ERROR = 0xFFFF5A52;
    private static final int ERROR_LINE = 0x40FF3030;
    private static final int OK = 0xFF7FD08A;

    private final InteractionHand hand;
    private final SourceBuffer buffer = new SourceBuffer();

    private List<String> lines = List.of("");
    private int longest;
    private AsmResult preview;
    private int quietTicks;
    private String savedText;
    private String savedName;
    /** Texte envoyé et pas encore confirmé. */
    private String sentText;
    private int knownResults;
    private boolean confirmDiscard;
    /** Ce que cet éditeur a écrit dans le brouillon ; {@code null} s'il n'y a rien écrit. */
    private ProgramDraft drafted;
    private String draftName;
    private int draftTicks;

    private EditBox nameBox;
    private Button saveButton;
    /** Bord gauche du bouton des exemples : le titre et le nom s'arrêtent avant. */
    private int examplesX;
    private double scroll;
    private double targetScroll;
    private long lastFrame = Util.getMillis();
    private int scrollColumn;
    private int errorScroll;
    private boolean draggingText;
    private boolean draggingBar;

    ProgramEditorScreen(TerminalScreen terminal, InteractionHand hand, String name, String text) {
        super(Component.translatable("screen.siliciumcraft.program.title"), terminal);
        this.hand = hand;
        buffer.setText(text);
        savedText = buffer.text();
        savedName = name;
        draftName = name;
        knownResults = terminal.results();
        changed();
        preview = Assembler.assemble(buffer.text());
        quietTicks = PREVIEW_TICKS;
    }

    /** Remplace le texte de la bande par celui du brouillon, qui reste à enregistrer. */
    void resume(ProgramDraft draft) {
        buffer.setText(draft.text());
        draftName = draft.name();
        drafted = draft;
        changed();
        preview = Assembler.assemble(buffer.text());
        quietTicks = PREVIEW_TICKS;
    }

    /** Garde sur le disque ce qui n'est pas sur la bande, et l'oublie une fois que ça y est. */
    private void keepDraft() {
        if (!unsaved()) {
            if (drafted != null) {
                ProgramFolder.deleteDraft();
                drafted = null;
            }
            return;
        }
        ProgramDraft draft = new ProgramDraft(nameBox == null ? draftName : nameBox.getValue(), buffer.text());
        if (draft.equals(drafted)) {
            return;
        }
        if (ProgramFolder.writeDraft(draft)) {
            drafted = draft;
        } else {
            terminal().show(Component.translatable("screen.siliciumcraft.draft.failed"), ERROR);
        }
    }

    /** Appelée par le jeu dès que l'écran disparaît, quelle qu'en soit la raison, déconnexion comprise. */
    @Override
    public void removed() {
        keepDraft();
    }

    @Override
    protected void init() {
        String name = nameBox == null ? draftName : nameBox.getValue();
        // Dans une fenêtre étroite, le bouton d'enregistrement et le nom se serrent.
        int saveWidth = width >= 420 ? 150 : 110;
        int saveX = width - 64 - saveWidth;
        examplesX = saveX - 64;
        nameBox = new EditBox(font, 4, 4, Math.clamp(examplesX - 8, 40, 110), 16, Component.translatable("screen.siliciumcraft.program.name"));
        nameBox.setMaxLength(BlobRef.MAX_NAME_LENGTH);
        nameBox.setValue(name);
        nameBox.setHint(Component.translatable("screen.siliciumcraft.program.name"));
        addRenderableWidget(nameBox);
        saveButton = addRenderableWidget(Button.builder(
                Component.translatable("screen.siliciumcraft.program.save"), b -> save())
                .bounds(saveX, 3, saveWidth, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.program.examples"), b -> {
            setFocused(null);
            minecraft.setScreen(new ProgramExamplesScreen(this));
        }).bounds(examplesX, 3, 60, 18).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
                .bounds(width - 60, 3, 56, 18).build());
    }

    private boolean unsaved() {
        String name = nameBox == null ? draftName : nameBox.getValue();
        return !buffer.text().equals(savedText) || !name.equals(savedName);
    }

    private void save() {
        setFocused(null);
        String text = buffer.text();
        if (text.isBlank()) {
            terminal().show(Component.translatable("screen.siliciumcraft.program.empty"), ERROR);
            return;
        }
        if (terminal().send(hand, nameBox.getValue(), true, text.getBytes(StandardCharsets.UTF_8))) {
            sentText = text;
            savedName = nameBox.getValue();
        }
    }

    /** Sans avertissement la première fois, on perdrait une heure de travail sur une touche. */
    @Override
    public void onClose() {
        if (unsaved() && !confirmDiscard) {
            confirmDiscard = true;
            terminal().show(Component.translatable("screen.siliciumcraft.program.unsaved"), ERROR);
            return;
        }
        terminal().show(Component.empty(), DIM_TEXT);
        back();
    }

    @Override
    protected void childTick() {
        if (++quietTicks == PREVIEW_TICKS) {
            preview = Assembler.assemble(buffer.text());
            errorScroll = 0;
        }
        saveButton.active = !terminal().uploading();
        if (terminal().results() != knownResults) {
            knownResults = terminal().results();
            boolean kept = terminal().lastResult()
                    .filter(status -> status == UploadResultPayload.Status.OK
                            || status == UploadResultPayload.Status.SOURCE_ERRORS
                            || status == UploadResultPayload.Status.NO_PROGRAM)
                    .isPresent();
            if (kept && sentText != null) {
                savedText = sentText;
                keepDraft(); // efface le brouillon si rien n'a changé depuis l'envoi
            }
        }
        if (++draftTicks >= DRAFT_TICKS) {
            draftTicks = 0;
            keepDraft();
        }
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) {
            return;
        }
        Path file = files.getFirst();
        if (!ProgramFolder.isSource(file)) {
            terminal().show(Component.translatable("screen.siliciumcraft.program.drop_source"), ERROR);
            return;
        }
        // Remplace le texte sans l'enregistrer : Ctrl+Z revient en arrière.
        terminal().read(file, true).ifPresent(data ->
                replaceText(new String(data, StandardCharsets.UTF_8), file.getFileName().toString()));
    }

    /** Remplace le texte par un exemple, sans rien enregistrer : Ctrl+Z revient en arrière. */
    void open(ExampleProgram example) {
        replaceText(example.source(), example.fileName());
    }

    private void replaceText(String text, String name) {
        buffer.selectAll();
        buffer.insert(text);
        buffer.move(Move.TEXT_START, false);
        nameBox.setValue(name);
        targetScroll = 0;
        changed();
        revealCursor();
    }

    // ---- Disposition -----------------------------------------------------------------

    private int textBottom() {
        return height - BOTTOM;
    }

    private int viewHeight() {
        return textBottom() - TOP;
    }

    private int columns() {
        return Math.max(1, (width - GUTTER - SCROLLBAR - 6) / MonoText.CELL_WIDTH);
    }

    private double maxScroll() {
        return Math.max(0, lines.size() * LINE - viewHeight() + LINE);
    }

    private void changed() {
        lines = buffer.lines();
        longest = lines.stream().mapToInt(String::length).max().orElse(0);
        quietTicks = 0;
        confirmDiscard = false;
    }

    private void revealCursor() {
        int line = buffer.cursorLine();
        double top = line * LINE;
        if (top < targetScroll) {
            targetScroll = top;
        } else if (top + LINE > targetScroll + viewHeight()) {
            targetScroll = top + LINE - viewHeight();
        }
        targetScroll = Math.clamp(targetScroll, 0, maxScroll());
        int column = buffer.cursorColumn();
        if (column < scrollColumn) {
            scrollColumn = Math.max(0, column - 8);
        } else if (column >= scrollColumn + columns()) {
            scrollColumn = column - columns() + 8;
        }
    }

    private void jumpTo(AsmError error) {
        buffer.setCursor(error.line() - 1, error.column() - 1, false);
        targetScroll = Math.clamp((error.line() - 1) * LINE - viewHeight() / 2.0, 0, maxScroll());
        scroll = targetScroll;
        scrollColumn = 0;
        revealCursor();
        setFocused(null);
    }

    // ---- Clavier -----------------------------------------------------------------------

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (nameBox.isFocused()) {
            return super.charTyped(codePoint, modifiers);
        }
        if (!Character.isISOControl(codePoint)) {
            buffer.insert(String.valueOf(codePoint));
            changed();
            revealCursor();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean control = hasControlDown() && !hasAltDown();
        char letter = control ? TerminalScreen.letter(keyCode, scanCode) : 0;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (letter == 's') {
            save();
            return true;
        }
        if (nameBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_TAB) {
                setFocused(null);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        String before = buffer.text();
        if (!edit(keyCode, letter, control, hasShiftDown())) {
            return true;
        }
        if (!buffer.text().equals(before)) {
            changed();
        }
        revealCursor();
        return true;
    }

    /** @return {@code true} si la touche a agi sur le texte ou le curseur */
    private boolean edit(int keyCode, char letter, boolean control, boolean shift) {
        int page = Math.max(1, viewHeight() / LINE - 1);
        if (Screen.isPaste(keyCode)) {
            if (!buffer.insert(minecraft.keyboardHandler.getClipboard())) {
                terminal().show(Component.translatable("screen.siliciumcraft.program.too_large"), ERROR);
            }
            return true;
        }
        switch (letter) {
            case 'a' -> buffer.selectAll();
            case 'c' -> copy(buffer.copy());
            case 'x' -> copy(buffer.cut());
            case 'z' -> {
                if (shift) {
                    buffer.redo();
                } else {
                    buffer.undo();
                }
            }
            case 'y' -> buffer.redo();
            default -> {
                return key(keyCode, control, shift, page);
            }
        }
        return true;
    }

    private void copy(String selected) {
        if (!selected.isEmpty()) {
            minecraft.keyboardHandler.setClipboard(selected);
        }
    }

    private boolean key(int keyCode, boolean control, boolean shift, int page) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> buffer.move(control ? Move.WORD_LEFT : Move.LEFT, shift);
            case GLFW.GLFW_KEY_RIGHT -> buffer.move(control ? Move.WORD_RIGHT : Move.RIGHT, shift);
            case GLFW.GLFW_KEY_UP -> buffer.move(Move.UP, shift);
            case GLFW.GLFW_KEY_DOWN -> buffer.move(Move.DOWN, shift);
            case GLFW.GLFW_KEY_PAGE_UP -> buffer.moveLines(-page, shift);
            case GLFW.GLFW_KEY_PAGE_DOWN -> buffer.moveLines(page, shift);
            case GLFW.GLFW_KEY_HOME -> buffer.move(control ? Move.TEXT_START : Move.LINE_START, shift);
            case GLFW.GLFW_KEY_END -> buffer.move(control ? Move.TEXT_END : Move.LINE_END, shift);
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (control) {
                    buffer.deleteWordLeft();
                } else {
                    buffer.backspace();
                }
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (control) {
                    buffer.deleteWordRight();
                } else {
                    buffer.deleteForward();
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                // La nouvelle ligne reprend l'indentation de la précédente.
                String line = lines.get(buffer.cursorLine());
                int indent = 0;
                while (indent < Math.min(line.length(), buffer.cursorColumn()) && line.charAt(indent) == ' ') {
                    indent++;
                }
                buffer.insert("\n" + " ".repeat(indent));
            }
            case GLFW.GLFW_KEY_TAB -> {
                if (shift) {
                    buffer.unindent();
                } else {
                    buffer.tab();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---- Souris ------------------------------------------------------------------------

    private void placeCursor(double mouseX, double mouseY, boolean select) {
        int line = (int) Math.floor((mouseY - TOP + scroll) / LINE);
        int column = (int) Math.floor((mouseX - GUTTER - 2) / MonoText.CELL_WIDTH + 0.5) + scrollColumn;
        buffer.setCursor(line, Math.max(0, column), select);
    }

    /** @return le rang de l'erreur sous la souris, ou -1 */
    private int errorAt(double mouseY) {
        int row = (int) Math.floor((mouseY - textBottom() - 4) / LINE);
        int index = row + errorScroll;
        return row >= 0 && row < ERROR_ROWS && index < preview.errors().size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        setFocused(null);
        if (button != 0) {
            return false;
        }
        if (mouseY >= TOP && mouseY < textBottom()) {
            if (mouseX >= width - SCROLLBAR - 2) {
                draggingBar = true;
                dragBar(mouseY);
            } else {
                draggingText = true;
                placeCursor(mouseX, mouseY, hasShiftDown());
            }
            return true;
        }
        int error = errorAt(mouseY);
        if (error >= 0) {
            jumpTo(preview.errors().get(error));
            return true;
        }
        return false;
    }

    private void dragBar(double mouseY) {
        targetScroll = Math.clamp((mouseY - TOP) / viewHeight() * (lines.size() * LINE) - viewHeight() / 2.0,
                0, maxScroll());
        scroll = targetScroll;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingBar) {
            dragBar(mouseY);
            return true;
        }
        if (draggingText) {
            placeCursor(mouseX, mouseY, true);
            revealCursor();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingBar = false;
        draggingText = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= textBottom()) {
            errorScroll = Math.clamp(errorScroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, preview.errors().size() - ERROR_ROWS));
        } else if (hasShiftDown() || scrollX != 0) {
            double amount = scrollX != 0 ? scrollX : scrollY;
            scrollColumn = Math.clamp(scrollColumn - (int) Math.signum(amount) * 4, 0,
                    Math.max(0, longest - columns() + 8));
        } else {
            targetScroll = Math.clamp(targetScroll - scrollY * WHEEL_LINES * LINE, 0, maxScroll());
        }
        return true;
    }

    // ---- Dessin ------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, BACKGROUND);
        graphics.fill(0, TOP, GUTTER, textBottom(), GUTTER_FILL);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        long now = Util.getMillis();
        scroll += (targetScroll - scroll) * (1 - Math.exp(-(now - lastFrame) / SCROLL_MS));
        lastFrame = now;
        if (Math.abs(targetScroll - scroll) < 0.5) {
            scroll = targetScroll;
        }
        // Le titre seulement s'il tient entre le nom et le bouton.
        if (font.width(title) <= examplesX - 126) {
            graphics.drawString(font, title, 120, 8, TITLE, false);
        }
        drawText(graphics);
        drawScrollbar(graphics);
        drawErrors(graphics, mouseY);
        drawFooter(graphics);
    }

    private void drawText(GuiGraphics graphics) {
        int first = Math.max(0, (int) (scroll / LINE));
        int start = 0;
        for (int i = 0; i < first && i < lines.size(); i++) {
            start += lines.get(i).length() + 1;
        }
        int offset = start;
        int shift = (int) Math.round(scroll);
        List<AsmError> errors = preview.errors();
        graphics.enableScissor(0, TOP, width - SCROLLBAR - 2, textBottom());
        graphics.drawManaged(() -> {
            int at = offset;
            for (int i = first; i < lines.size() && i * LINE - shift < viewHeight(); i++) {
                String line = lines.get(i);
                int y = TOP + i * LINE - shift;
                int number = i + 1;
                boolean faulty = errors.stream().anyMatch(error -> error.line() == number);
                if (faulty) {
                    graphics.fill(0, y, width, y + LINE, ERROR_LINE);
                }
                String label = Integer.toString(number);
                MonoText.draw(graphics, font, label, GUTTER - 4 - label.length() * MonoText.CELL_WIDTH, y + 1,
                        faulty ? ERROR : DIM_TEXT);
                int from = Math.max(0, buffer.selectionStart() - at);
                int to = Math.min(line.length() + 1, buffer.selectionEnd() - at);
                if (from < to) {
                    graphics.fill(column(from), y, column(to), y + LINE, SELECTION);
                }
                int comment = line.indexOf('#');
                int end = Math.min(line.length(), scrollColumn + columns());
                for (int c = scrollColumn; c < end; c++) {
                    MonoText.draw(graphics, font, line.charAt(c), column(c), y + 1,
                            comment >= 0 && c >= comment ? COMMENT : TEXT);
                }
                at += line.length() + 1;
            }
        });
        int caretY = TOP + buffer.cursorLine() * LINE - shift;
        if (!nameBox.isFocused() && Util.getMillis() / 500 % 2 == 0) {
            int x = column(buffer.cursorColumn());
            graphics.fill(x, caretY, x + 1, caretY + LINE, CARET);
        }
        graphics.disableScissor();
    }

    private int column(int column) {
        return GUTTER + 2 + (column - scrollColumn) * MonoText.CELL_WIDTH;
    }

    private void drawScrollbar(GuiGraphics graphics) {
        int content = lines.size() * LINE;
        if (content <= viewHeight()) {
            return;
        }
        int size = Math.max(12, viewHeight() * viewHeight() / content);
        int y = TOP + (int) ((viewHeight() - size) * scroll / maxScroll());
        graphics.fill(width - SCROLLBAR - 1, TOP, width - 1, textBottom(), GUTTER_FILL);
        graphics.fill(width - SCROLLBAR - 1, y, width - 1, y + size, DIM_TEXT);
    }

    private void drawErrors(GuiGraphics graphics, int mouseY) {
        int y = textBottom() + 4;
        graphics.fill(0, textBottom() + 1, width, textBottom() + 2, GUTTER_FILL);
        if (preview.errors().isEmpty() && quietTicks < PREVIEW_TICKS) {
            graphics.drawString(font, "…", 4, y, DIM_TEXT, false);
            return;
        }
        if (preview.errors().isEmpty()) {
            graphics.drawString(font, Component.translatable("screen.siliciumcraft.program.ok",
                    preview.image().length), 4, y, OK, false);
            return;
        }
        int hovered = errorAt(mouseY);
        for (int row = 0; row < ERROR_ROWS && row + errorScroll < preview.errors().size(); row++) {
            AsmError error = preview.errors().get(row + errorScroll);
            Component sentence = Component.translatable("screen.siliciumcraft.asm."
                    + error.code().name().toLowerCase(Locale.ROOT));
            Component text = Component.translatable("screen.siliciumcraft.program.error_line", error.line(),
                    error.detail().isEmpty() ? sentence
                            : sentence.copy().append(" : " + font.plainSubstrByWidth(error.detail(), 120)));
            graphics.drawString(font, text, 4, y + row * LINE, row + errorScroll == hovered ? CARET : ERROR, false);
        }
        String count = preview.errors().size() + " ✖";
        graphics.drawString(font, count, width - 4 - font.width(count), y, ERROR, false);
    }

    private void drawFooter(GuiGraphics graphics) {
        Component position = Component.translatable("screen.siliciumcraft.program.position",
                buffer.cursorLine() + 1, buffer.cursorColumn() + 1, buffer.utf8Length(),
                Assembler.MAX_SOURCE_BYTES);
        graphics.drawString(font, position, width - 4 - font.width(position), height - 11, DIM_TEXT, false);
        graphics.drawString(font, terminal().message(), 4, height - 22, terminal().messageColor(), false);
    }
}
