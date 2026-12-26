package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.HostDebugger;
import eu.teovidal.siliciumcraft.network.ComputerControlPayload;
import eu.teovidal.siliciumcraft.network.DebuggerPayload;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.DebugView;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Disassembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Débogueur : désassemblage autour de {@code pc} avec les registres, ou 256 octets de mémoire. Un clic sur
 * une instruction y pose un point d'arrêt ou le retire. Ce qu'on voit vient du serveur, quelques fois par
 * seconde.
 */
public class DebuggerScreen extends TerminalChildScreen {

    /** Largeur que demande le texte ; dans une fenêtre plus étroite, il est réduit. */
    private static final int DESIGN_WIDTH = 384;
    private static final int TOP = 24;
    private static final int ROW = MonoText.CELL_HEIGHT;
    /** Marqueurs, adresse ou étiquette (8 cases), instruction. */
    private static final int LABEL_CELLS = 8;
    private static final int CODE_CELLS = 34;
    private static final int REGISTER_X = CODE_CELLS * MonoText.CELL_WIDTH + 8;
    private static final int REGISTER_COLUMN = 14 * MonoText.CELL_WIDTH;
    private static final int STATUS_Y_FROM_BOTTOM = 54;
    /** Les points d'arrêt posés, ou le dernier refus, juste au-dessus de l'état. */
    private static final int POINTS_Y_FROM_BOTTOM = 65;
    private static final int POINT_GAP = 8;
    private static final int CONTROLS_Y_FROM_BOTTOM = 43;
    private static final int TARGET_Y_FROM_BOTTOM = 21;
    /** Lignes par cran de molette. */
    private static final int WHEEL_ROWS = 4;

    private static final int BACKGROUND = 0xFF06170F;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int TITLE = 0xFFFFD54A;
    private static final int LABEL = 0xFFFFD54A;
    private static final int PC_ROW = 0x604070C0;
    private static final int HOVER = 0x30FFFFFF;
    private static final int BREAKPOINT = 0xFFFF5A52;
    private static final int CHANGED = 0xFFFFA726;

    private boolean memoryTab;
    private EditBox target;
    private Button codeTab;
    private Button memoryTabButton;
    private Button followButton;
    private List<Button> controls = List.of();

    DebuggerScreen(TerminalScreen terminal) {
        super(Component.translatable("screen.siliciumcraft.debugger.title"), terminal);
    }

    private static Component text(String key) {
        return Component.translatable("screen.siliciumcraft.debugger." + key);
    }

    private void send(DebuggerPayload.Action action, int address, String typed) {
        PacketDistributor.sendToServer(new DebuggerPayload(terminal().pos(), action, address, typed));
    }

    @Override
    protected void init() {
        boolean first = target == null;
        String typed = first ? "" : target.getValue();
        codeTab = addRenderableWidget(Button.builder(text("code"), button -> memoryTab = false)
                .bounds(width - 194, 3, 58, 18).build());
        memoryTabButton = addRenderableWidget(Button.builder(text("memory"), button -> memoryTab = true)
                .bounds(width - 134, 3, 70, 18).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(width - 60, 3, 56, 18).build());

        List<Computer.Control> wanted = List.of(Computer.Control.RUN, Computer.Control.PAUSE,
                Computer.Control.STEP, Computer.Control.STEP_OVER, Computer.Control.RESET);
        List<String> keys = List.of("continue", "pause", "step", "step_over", "reset");
        int buttonWidth = Math.min(80, (width - 8 - 2 * (wanted.size() - 1)) / wanted.size());
        int left = (width - wanted.size() * (buttonWidth + 2) + 2) / 2;
        controls = new java.util.ArrayList<>();
        for (int i = 0; i < wanted.size(); i++) {
            Computer.Control control = wanted.get(i);
            controls.add(addRenderableWidget(Button.builder(text(keys.get(i)), button -> {
                PacketDistributor.sendToServer(new ComputerControlPayload(terminal().pos(), control));
                setFocused(null);
            }).bounds(left + i * (buttonWidth + 2), height - CONTROLS_Y_FROM_BOTTOM, buttonWidth, 18).build()));
        }

        int y = height - TARGET_Y_FROM_BOTTOM;
        target = new EditBox(font, 4, y + 1, width - 232, 16, text("target"));
        target.setMaxLength(DebuggerPayload.MAX_TARGET_LENGTH);
        target.setValue(typed);
        // Le jeu ne coupe pas une aide trop longue : elle déborderait sur le bouton voisin.
        String hint = text("target").getString();
        int room = target.getInnerWidth();
        target.setHint(Component.literal(font.width(hint) <= room ? hint
                : font.plainSubstrByWidth(hint, room - font.width("…")) + "…"));
        addRenderableWidget(target);
        addRenderableWidget(Button.builder(text("go"), button -> go()).bounds(width - 224, y, 54, 18).build());
        addRenderableWidget(Button.builder(text("breakpoint"), button -> toggleTyped())
                .bounds(width - 168, y, 100, 18).build());
        followButton = addRenderableWidget(Button.builder(text("follow"), button -> {
            memoryTab = false;
            send(DebuggerPayload.Action.FOLLOW, 0, "");
        }).bounds(width - 66, y, 62, 18).build());
        if (first) {
            send(DebuggerPayload.Action.OPEN, 0, "");
        }
    }

    private void go() {
        if (!target.getValue().isBlank()) {
            send(memoryTab ? DebuggerPayload.Action.MEMORY : DebuggerPayload.Action.CODE, 0, target.getValue());
        }
        setFocused(null);
    }

    /** Point d'arrêt à l'adresse ou à l'étiquette tapée ; sans rien de tapé, sur {@code pc}. */
    private void toggleTyped() {
        String typed = target.getValue().strip();
        Optional<Monitor> monitor = terminal().monitor();
        if (!typed.isEmpty()) {
            send(DebuggerPayload.Action.BREAKPOINT, 0, typed);
        } else if (monitor.isPresent()) {
            send(DebuggerPayload.Action.BREAKPOINT, monitor.get().pc(), "");
        }
        setFocused(null);
    }

    @Override
    public void onClose() {
        send(DebuggerPayload.Action.CLOSE, 0, "");
        back();
    }

    @Override
    protected void childTick() {
        codeTab.active = memoryTab;
        memoryTabButton.active = !memoryTab;
        followButton.active = memoryTab || terminal().debugState().map(state -> !state.followsPc()).orElse(false);
        controls.forEach(button -> button.active = terminal().monitor().isPresent());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (target.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            go();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- Souris ----------------------------------------------------------------------

    private float scale() {
        return Math.min(1.0F, width / (float) DESIGN_WIDTH);
    }

    /** @return le rang de l'instruction sous la souris, ou -1 */
    private int codeRow(double mouseX, double mouseY) {
        Optional<HostDebugger.Snapshot> state = terminal().debugState();
        double x = mouseX / scale();
        double y = (mouseY - TOP) / scale();
        int row = (int) Math.floor(y / ROW);
        return !memoryTab && state.isPresent() && x >= 0 && x < CODE_CELLS * MonoText.CELL_WIDTH && y >= 0
                && row < state.get().view().code().size() ? row : -1;
    }

    private List<Integer> breakpoints() {
        return terminal().debugState().map(state -> state.view().breakpoints()).orElse(List.of());
    }

    private int pointsStart() {
        return 4 + font.width(text("points")) + POINT_GAP;
    }

    /** @return le rang du point d'arrêt dont l'adresse est sous la souris, ou -1 */
    private int pointAt(double mouseX, double mouseY) {
        int y = height - POINTS_Y_FROM_BOTTOM;
        if (terminal().debugNotice().isPresent() || mouseY < y || mouseY >= y + font.lineHeight) {
            return -1;
        }
        List<Integer> points = breakpoints();
        int x = pointsStart();
        for (int i = 0; i < points.size(); i++) {
            int end = x + font.width(TerminalScreen.hex(points.get(i)));
            if (mouseX >= x && mouseX < end) {
                return i;
            }
            x = end + POINT_GAP;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int point = pointAt(mouseX, mouseY);
        if (button == 0 && point >= 0) {
            memoryTab = false;
            send(DebuggerPayload.Action.CODE,
                    DebugView.scrolled(breakpoints().get(point), -4 * DebugView.LINES_BEFORE_PC), "");
            return true;
        }
        int row = codeRow(mouseX, mouseY);
        if (button == 0 && row >= 0) {
            send(DebuggerPayload.Action.BREAKPOINT,
                    terminal().debugState().orElseThrow().view().codeStart() + 4 * row, "");
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Optional<HostDebugger.Snapshot> state = terminal().debugState();
        if (state.isEmpty() || scrollY == 0) {
            return false;
        }
        DebugView view = state.get().view();
        int rows = -(int) Math.signum(scrollY) * WHEEL_ROWS;
        if (memoryTab) {
            send(DebuggerPayload.Action.MEMORY,
                    DebugView.scrolled(view.memoryStart(), rows * DebugView.MEMORY_ROW_BYTES), "");
        } else {
            send(DebuggerPayload.Action.CODE, DebugView.scrolled(view.codeStart(), rows * 4), "");
        }
        return true;
    }

    // ---- Dessin ----------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, BACKGROUND);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (font.width(title) < width - 204) {
            graphics.drawString(font, title, 4, 8, TITLE, false);
        }
        drawState(graphics);
        drawBreakpoints(graphics, mouseX, mouseY);
        Optional<HostDebugger.Snapshot> state = terminal().debugState();
        graphics.pose().pushPose();
        graphics.pose().translate(0, TOP, 0);
        graphics.pose().scale(scale(), scale(), 1);
        if (state.isEmpty()) {
            graphics.drawString(font, text("waiting"), 4, 0, DIM_TEXT, false);
        } else if (memoryTab) {
            drawMemory(graphics, state.get().view());
        } else if (state.get().view().code().isEmpty()) {
            drawUnmapped(graphics, state.get().view().codeStart());
        } else {
            int hovered = codeRow(mouseX, mouseY);
            graphics.drawManaged(() -> {
                drawCode(graphics, state.get(), hovered);
                drawRegisters(graphics);
            });
        }
        graphics.pose().popPose();
    }

    private void drawState(GuiGraphics graphics) {
        int y = height - STATUS_Y_FROM_BOTTOM;
        Optional<Monitor> monitor = terminal().monitor();
        if (monitor.isEmpty()) {
            graphics.drawString(font, text("no_computer"), 4, y, CHANGED, false);
            return;
        }
        Monitor state = monitor.get();
        Component line;
        int color = TEXT;
        Optional<ChassisStatus> chassis = terminal().chassisStatus()
                .filter(status -> status == ChassisStatus.NO_POWER || status == ChassisStatus.WAITING);
        if (chassis.isPresent()) {
            // Les registres restent affichés, mais rien ne tourne : comme sur le terminal.
            line = Component.translatable("screen.siliciumcraft.chassis.status."
                    + chassis.get().name().toLowerCase(Locale.ROOT));
            color = chassis.get() == ChassisStatus.NO_POWER ? BREAKPOINT : CHANGED;
        } else if (state.stop().isPresent()) {
            line = Component.translatable("screen.siliciumcraft.terminal.stop."
                    + state.stop().get().name().toLowerCase(Locale.ROOT));
            color = BREAKPOINT;
        } else {
            line = Component.translatable(state.paused() ? "screen.siliciumcraft.terminal.paused"
                    : "screen.siliciumcraft.terminal.running");
        }
        String pc = "pc " + TerminalScreen.hex(state.pc()) + "  ";
        graphics.drawString(font, pc, 4, y, TEXT, false);
        graphics.drawString(font, line, 4 + font.width(pc), y, color, false);
    }

    /** « Points d'arrêt : » puis les adresses, cliquables ; un refus prend leur place trois secondes. */
    private void drawBreakpoints(GuiGraphics graphics, int mouseX, int mouseY) {
        int y = height - POINTS_Y_FROM_BOTTOM;
        var notice = terminal().debugNotice();
        if (notice.isPresent()) {
            graphics.drawString(font, text(notice.get().name().toLowerCase(Locale.ROOT)), 4, y, CHANGED, false);
            return;
        }
        List<Integer> points = breakpoints();
        graphics.drawString(font, text("points"), 4, y, DIM_TEXT, false);
        int hovered = pointAt(mouseX, mouseY);
        int x = pointsStart();
        for (int i = 0; i < points.size(); i++) {
            String address = TerminalScreen.hex(points.get(i));
            graphics.drawString(font, address, x, y, i == hovered ? TEXT : BREAKPOINT, false);
            x += font.width(address) + POINT_GAP;
        }
        if (points.isEmpty()) {
            graphics.drawString(font, "-", x, y, DIM_TEXT, false);
        }
    }

    private void drawUnmapped(GuiGraphics graphics, int address) {
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.debugger.unmapped",
                TerminalScreen.hex(address)), 4, 0, CHANGED, false);
    }

    private void drawCode(GuiGraphics graphics, HostDebugger.Snapshot state, int hovered) {
        DebugView view = state.view();
        SymbolTable labels = new SymbolTable(state.labels());
        int pc = terminal().monitor().map(Monitor::pc).orElse(-1);
        for (int row = 0; row < view.code().size(); row++) {
            int address = view.codeStart() + 4 * row;
            int word = view.code().get(row);
            int y = row * ROW;
            if (address == pc) {
                graphics.fill(0, y, CODE_CELLS * MonoText.CELL_WIDTH, y + ROW, PC_ROW);
            } else if (row == hovered) {
                graphics.fill(0, y, CODE_CELLS * MonoText.CELL_WIDTH, y + ROW, HOVER);
            }
            if (view.breakpoints().contains(address)) {
                MonoText.draw(graphics, font, '●', 0, y, BREAKPOINT);
            }
            if (address == pc) {
                MonoText.draw(graphics, font, '>', MonoText.CELL_WIDTH, y, TEXT);
            }
            Optional<String> label = labels.nameAt(address);
            String where = label.map(name -> name.substring(0, Math.min(name.length(), LABEL_CELLS)))
                    .orElseGet(() -> TerminalScreen.hex(address));
            MonoText.draw(graphics, font, where, 2 * MonoText.CELL_WIDTH, y,
                    label.isPresent() ? LABEL : DIM_TEXT);
            String instruction = instruction(word, address, labels);
            int room = CODE_CELLS - LABEL_CELLS - 3;
            MonoText.draw(graphics, font, instruction.substring(0, Math.min(instruction.length(), room)),
                    (LABEL_CELLS + 3) * MonoText.CELL_WIDTH, y, TEXT);
        }
    }

    /** Le désassemblage, où la cible d'un saut prend son nom quand on le connaît. */
    private static String instruction(int word, int address, SymbolTable labels) {
        String text = Disassembler.text(word, address);
        var target = Rv32Encoding.target(word, address);
        if (target.isPresent()) {
            Optional<String> name = labels.nameAt(target.getAsInt());
            if (name.isPresent()) {
                text = text.replace("0x" + Integer.toHexString(target.getAsInt()), name.get());
            }
        }
        return text;
    }

    private void drawRegisters(GuiGraphics graphics) {
        Optional<Monitor> monitor = terminal().monitor();
        int rows = TerminalScreen.REGISTER_NAMES.size() / 2;
        for (int i = 0; i < TerminalScreen.REGISTER_NAMES.size(); i++) {
            int left = REGISTER_X + i / rows * REGISTER_COLUMN;
            int top = i % rows * ROW;
            boolean changed = terminal().changed(i);
            MonoText.draw(graphics, font, TerminalScreen.REGISTER_NAMES.get(i), left, top,
                    changed ? CHANGED : DIM_TEXT);
            String value = monitor.isPresent() ? TerminalScreen.hex(monitor.get().registers().get(i)) : "--------";
            MonoText.draw(graphics, font, value, left + 5 * MonoText.CELL_WIDTH, top, changed ? CHANGED : TEXT);
        }
    }

    /** Seize octets par ligne, par groupes de quatre dans l'ordre des adresses, puis leur texte. */
    private void drawMemory(GuiGraphics graphics, DebugView view) {
        byte[] memory = view.memory();
        if (memory.length == 0) {
            drawUnmapped(graphics, view.memoryStart());
            return;
        }
        graphics.drawManaged(() -> {
            for (int from = 0, y = 0; from < memory.length; from += DebugView.MEMORY_ROW_BYTES, y += ROW) {
                StringBuilder hex = new StringBuilder();
                StringBuilder ascii = new StringBuilder();
                for (int i = from; i < Math.min(memory.length, from + DebugView.MEMORY_ROW_BYTES); i++) {
                    hex.append(String.format(Locale.ROOT, "%02X", memory[i] & 0xFF));
                    hex.append(i % 4 == 3 ? " " : "");
                    ascii.append(memory[i] >= 0x20 && memory[i] < 0x7F ? (char) memory[i] : '.');
                }
                MonoText.draw(graphics, font, TerminalScreen.hex(view.memoryStart() + from), 2, y, DIM_TEXT);
                MonoText.draw(graphics, font, hex.toString(), 2 + 9 * MonoText.CELL_WIDTH, y, TEXT);
                MonoText.draw(graphics, font, ascii.toString(), 2 + 46 * MonoText.CELL_WIDTH, y, LABEL);
            }
        });
    }
}
