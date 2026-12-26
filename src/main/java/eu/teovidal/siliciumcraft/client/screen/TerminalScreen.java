package eu.teovidal.siliciumcraft.client.screen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.HostDebugger;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.client.ProgramDraft;
import eu.teovidal.siliciumcraft.client.ProgramFolder;
import eu.teovidal.siliciumcraft.client.UploadFiles;
import eu.teovidal.siliciumcraft.client.UploadSender;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.network.ComputerControlPayload;
import eu.teovidal.siliciumcraft.network.ComputerStatusPayload;
import eu.teovidal.siliciumcraft.network.DebugNoticePayload;
import eu.teovidal.siliciumcraft.network.RequestSourcePayload;
import eu.teovidal.siliciumcraft.network.SourceTextPayload;
import eu.teovidal.siliciumcraft.network.TerminalInputPayload;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.network.UploadResultPayload;
import eu.teovidal.siliciumcraft.network.WatchTerminalPayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Écran d'un terminal série : l'écran de 80 × 24, l'état de l'ordinateur, ses registres et les commandes.
 * Tout ce qu'on tape part vers l'ordinateur ; seul Échap reste au jeu.
 */
public class TerminalScreen extends Screen {

    private static final int MAX_QUEUED_KEYS = 4096;
    /** Sans réponse au bout de 10 s après le dernier morceau, l'envoi est tenu pour perdu. */
    private static final int ANSWER_TICKS = 200;
    private static final long BELL_MS = 250;
    private static final long NOTICE_MS = 3000;
    private static final long BLINK_MS = 500;

    private static final int TERM_WIDTH = TerminalBuffer.COLUMNS * MonoText.CELL_WIDTH;
    private static final int TERM_HEIGHT = TerminalBuffer.ROWS * MonoText.CELL_HEIGHT;
    private static final int TITLE_HEIGHT = 16;
    /** Trois lignes d'état et une rangée de boutons. */
    private static final int BOTTOM_HEIGHT = 56;
    private static final int LINE = 10;
    /** Nom sur 4 cases, une espace, 8 chiffres, et une case entre les colonnes. */
    private static final int REGISTER_COLUMN = 14 * MonoText.CELL_WIDTH;
    /** Assez étroit pour tenir à côté de l'écran texte dans une fenêtre de 854 × 480. */
    private static final int REGISTER_PANEL = 2 * REGISTER_COLUMN - 2;
    private static final int MARGIN = 4;
    private static final int GAP = 2;

    /** Le phosphore vert de l'écran du modèle. */
    private static final int BACKGROUND = 0xFF06170F;
    private static final int EDGE = 0xFF3A414D;
    private static final int TITLE = 0xFFFFD54A;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int OK = 0xFF7FD08A;
    private static final int WARNING = 0xFFFFA726;
    private static final int ERROR = 0xFFFF5A52;
    private static final int DEFAULT_INK = 0xFF8CF0A8;
    /** Les huit couleurs ANSI puis la couleur par défaut ; le noir est éclairci pour rester lisible. */
    private static final int[] INKS = {0xFF606060, 0xFFD04040, 0xFF20B060, 0xFFC8B020, 0xFF4080E0,
            0xFFB858B8, 0xFF20A8C0, 0xFFD0D0D0, DEFAULT_INK};
    private static final int[] BRIGHT_INKS = {0xFF909090, 0xFFFF6E6E, 0xFF55F090, 0xFFFFF060, 0xFF70AAFF,
            0xFFFF80FF, 0xFF60E8FF, 0xFFFFFFFF, 0xFFFFFFFF};

    static final List<String> REGISTER_NAMES = List.of("zero", "ra", "sp", "gp", "tp", "t0", "t1",
            "t2", "s0", "s1", "a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7", "s2", "s3", "s4", "s5", "s6",
            "s7", "s8", "s9", "s10", "s11", "t3", "t4", "t5", "t6");

    /** Le choix du joueur, gardé d'une ouverture à l'autre ; {@code null} tant qu'il n'a rien demandé. */
    private static Boolean registersChoice;

    private final BlockPos pos;
    private TerminalBuffer screen = new TerminalBuffer();
    private ComputerStatusPayload status;
    /** Registres que le dernier changement d'état a modifiés : un bit par registre. */
    private int changedRegisters;
    private Monitor lastMonitor;
    private HostDebugger.Snapshot debugState;
    private Button debuggerButton;
    /** Dernier refus du débogueur, et quand il est arrivé. */
    private DebugNoticePayload.Notice debugNotice;
    private long debugNoticeAt;
    private final ArrayDeque<Byte> keys = new ArrayDeque<>();
    private UploadSender upload;
    private int unanswered;
    /** Dernier message sur la bande, et le sort du dernier envoi. */
    private Component message = Component.empty();
    private int messageColor = DIM_TEXT;
    private Optional<UploadResultPayload.Status> lastResult = Optional.empty();
    private int results;
    private long lastBell;

    private List<Button> computerButtons = List.of();
    private List<Button> tapeButtons = List.of();

    public TerminalScreen(BlockPos pos) {
        super(Component.translatable("screen.siliciumcraft.terminal.title"));
        this.pos = pos;
    }

    public BlockPos pos() {
        return pos;
    }

    // ---- Ce que le serveur envoie ----------------------------------------------------

    public void load(byte[] saved) {
        screen = TerminalBuffer.load(saved);
    }

    public void output(byte[] data) {
        int bells = screen.bells();
        screen.write(data);
        if (screen.bells() != bells && Util.getMillis() - lastBell > BELL_MS) {
            lastBell = Util.getMillis();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 2.0F));
        }
    }

    public void status(ComputerStatusPayload received) {
        status = received;
        received.monitor().ifPresent(this::compare);
    }

    /** Un état répété ne change rien : après un pas, la mise en évidence reste. */
    private void compare(Monitor monitor) {
        if (lastMonitor != null && (monitor.pc() != lastMonitor.pc()
                || !monitor.registers().equals(lastMonitor.registers()))) {
            changedRegisters = 0;
            for (int i = 0; i < REGISTER_NAMES.size(); i++) {
                if (!monitor.registers().get(i).equals(lastMonitor.registers().get(i))) {
                    changedRegisters |= 1 << i;
                }
            }
        }
        lastMonitor = monitor;
    }

    boolean changed(int register) {
        return (changedRegisters & 1 << register) != 0;
    }

    Optional<Monitor> monitor() {
        return status == null ? Optional.empty() : status.monitor();
    }

    public void debugNotice(DebugNoticePayload.Notice received) {
        debugNotice = received;
        debugNoticeAt = Util.getMillis();
    }

    /** @return le refus à montrer encore */
    Optional<DebugNoticePayload.Notice> debugNotice() {
        return Util.getMillis() - debugNoticeAt < NOTICE_MS ? Optional.ofNullable(debugNotice) : Optional.empty();
    }

    Optional<ChassisStatus> chassisStatus() {
        return status == null ? Optional.empty() : status.status();
    }

    public void debugState(HostDebugger.Snapshot received) {
        debugState = received;
    }

    /** @return ce que montre le débogueur ; vide tant que rien n'est arrivé, ou sans ordinateur */
    Optional<HostDebugger.Snapshot> debugState() {
        return monitor().isPresent() ? Optional.ofNullable(debugState) : Optional.empty();
    }

    public void openEditor(SourceTextPayload source) {
        // Une seconde réponse (double clic) ne doit pas remplacer un éditeur déjà ouvert.
        if (minecraft.screen != this) {
            return;
        }
        String text = new String(source.utf8(), StandardCharsets.UTF_8);
        if (source.missing()) {
            show(Component.translatable("screen.siliciumcraft.program.missing"), ERROR);
        }
        Optional<ProgramDraft> draft = ProgramFolder.readDraft();
        if (draft.isPresent() && !draft.get().text().equals(text)) {
            minecraft.setScreen(new ProgramDraftScreen(this, source.hand(), source.name(), text, draft.get()));
        } else {
            ProgramFolder.deleteDraft();
            minecraft.setScreen(new ProgramEditorScreen(this, source.hand(), source.name(), text));
        }
    }

    public void uploadResult(UploadResultPayload result) {
        upload = null;
        lastResult = Optional.of(result.status());
        results++;
        String key = "screen.siliciumcraft.upload." + result.status().name().toLowerCase(Locale.ROOT);
        Component text = switch (result.status()) {
            case OK -> Component.translatable(key, result.bytes());
            case SOURCE_ERRORS -> Component.translatable(key, result.errors());
            default -> Component.translatable(key);
        };
        if (!result.reason().isEmpty()) {
            text = Component.translatable("screen.siliciumcraft.program_file." + result.reason());
        }
        show(text, result.status() == UploadResultPayload.Status.OK ? OK : ERROR);
    }

    void show(Component text, int color) {
        message = text;
        messageColor = color;
    }

    Component message() {
        return message;
    }

    int messageColor() {
        return messageColor;
    }

    /** @return le nombre de réponses reçues : un écran enfant y voit qu'il vient d'en arriver une */
    int results() {
        return results;
    }

    Optional<UploadResultPayload.Status> lastResult() {
        return lastResult;
    }

    // ---- Envois ------------------------------------------------------------------------

    /** @return la main qui tient une bande */
    private Optional<InteractionHand> tapeHand() {
        return TerminalPayloadHandlers.tapeHand(minecraft.player);
    }

    boolean uploading() {
        return upload != null;
    }

    /** @return {@code false} si un envoi est déjà en cours */
    boolean send(InteractionHand hand, String name, boolean source, byte[] data) {
        if (upload != null) {
            return false;
        }
        upload = new UploadSender(pos, hand, TerminalPayloadHandlers.cleanName(name), source, data);
        unanswered = 0;
        show(Component.translatable("screen.siliciumcraft.terminal.sending"), DIM_TEXT);
        return true;
    }

    /** Lit un fichier du joueur et l'envoie pour l'écrire sur la bande tenue en main. */
    void importFile(Path file) {
        Optional<InteractionHand> hand = tapeHand();
        if (hand.isEmpty()) {
            show(Component.translatable("screen.siliciumcraft.upload.no_tape"), ERROR);
            return;
        }
        if (upload != null) {
            show(Component.translatable("screen.siliciumcraft.upload.busy"), ERROR);
            return;
        }
        boolean source = ProgramFolder.isSource(file);
        Optional<byte[]> data = read(file, source);
        if (data.isEmpty()) {
            return;
        }
        byte[] sent = data.get();
        if (!source) {
            // Le serveur relira ce qu'il reçoit ; refuser ici évite un envoi inutile.
            try {
                sent = UploadFiles.binary(sent);
            } catch (ProgramFileException refused) {
                show(Component.translatable("screen.siliciumcraft.program_file."
                        + refused.reason().name().toLowerCase(Locale.ROOT)), ERROR);
                return;
            }
        }
        send(hand.get(), file.getFileName().toString(), source, sent);
    }

    /** @return le contenu ; vide, avec un message, s'il est illisible, vide ou trop gros */
    Optional<byte[]> read(Path file, boolean source) {
        try {
            // Le début et la taille d'abord : un fichier énorme n'est pas chargé en mémoire.
            int max = Assembler.MAX_SOURCE_BYTES;
            if (!source && Files.isRegularFile(file)) {
                try (InputStream start = Files.newInputStream(file)) {
                    max = UploadFiles.maxFileBytes(start.readNBytes(4));
                }
            }
            if (!Files.isRegularFile(file) || Files.size(file) == 0 || Files.size(file) > max) {
                show(Component.translatable("screen.siliciumcraft.import.bad_size", max / 1024), ERROR);
                return Optional.empty();
            }
            byte[] data = Files.readAllBytes(file);
            if (source) {
                // Refuse ce qui n'est pas de l'UTF-8 (le décodeur lève au lieu de remplacer).
                StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data));
            }
            return Optional.of(data);
        } catch (IOException unreadable) {
            show(Component.translatable("screen.siliciumcraft.import.unreadable"), ERROR);
            return Optional.empty();
        }
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (!files.isEmpty()) {
            importFile(files.getFirst());
        }
    }

    /**
     * Travail d'un tick, aussi appelé par les écrans enfants.
     *
     * @return {@code false} si le terminal n'est plus là ou trop loin : tout est alors fermé
     */
    boolean pump() {
        if (!minecraft.level.getBlockState(pos).is(ModBlocks.TERMINAL)
                || !minecraft.player.canInteractWithBlock(pos, TerminalBlockEntity.REACH_MARGIN)) {
            leave();
            minecraft.setScreen(null);
            return false;
        }
        if (!keys.isEmpty()) {
            byte[] packet = new byte[Math.min(keys.size(), TerminalInputPayload.MAX_KEYS)];
            for (int i = 0; i < packet.length; i++) {
                packet[i] = keys.poll();
            }
            PacketDistributor.sendToServer(new TerminalInputPayload(pos, packet));
        }
        if (upload != null) {
            if (!upload.sent()) {
                upload.pump();
            } else if (++unanswered > ANSWER_TICKS) {
                upload = null;
                show(Component.translatable("screen.siliciumcraft.upload.refused"), ERROR);
            }
        }
        return true;
    }

    private void leave() {
        PacketDistributor.sendToServer(new WatchTerminalPayload(pos, false));
    }

    @Override
    public void tick() {
        if (pump()) {
            updateButtons();
        }
    }

    @Override
    public void onClose() {
        leave();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Clavier -----------------------------------------------------------------------

    private void queue(int value) {
        if (keys.size() < MAX_QUEUED_KEYS) {
            keys.add((byte) value);
        }
    }

    private void queue(String sequence) {
        sequence.chars().forEach(this::queue);
    }

    /** @return {@code true} pour un caractère affichable du plan de base */
    private static boolean typable(int c) {
        return c >= 0x20 && c < 0x7F || c >= 0xA0 && c <= Character.MAX_VALUE && !Character.isSurrogate((char) c);
    }

    /** Envoie un caractère en UTF-8, entier ou pas du tout. */
    private void type(int character) {
        byte[] utf8 = Character.toString(character).getBytes(StandardCharsets.UTF_8);
        if (keys.size() + utf8.length <= MAX_QUEUED_KEYS) {
            for (byte value : utf8) {
                keys.add(value);
            }
        }
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (typable(codePoint)) {
            type(codePoint);
        }
        return true;
    }

    /** Lettre de la touche selon la disposition du clavier : en AZERTY, Ctrl+A reste Ctrl+A. */
    static char letter(int keyCode, int scanCode) {
        String name = GLFW.glfwGetKeyName(keyCode, scanCode);
        return name != null && name.length() == 1 ? Character.toLowerCase(name.charAt(0)) : 0;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (Screen.isPaste(keyCode)) {
            minecraft.keyboardHandler.getClipboard().replace("\r\n", "\n").codePoints()
                    .filter(c -> c == '\n' || c == '\t' || typable(c)).forEach(this::type);
            return true;
        }
        // AltGr arrive comme Ctrl+Alt : ce n'est pas un caractère de contrôle.
        if (hasControlDown() && !hasAltDown()) {
            char letter = letter(keyCode, scanCode);
            if (letter >= 'a' && letter <= 'z') {
                queue(letter - 'a' + 1);
                return true;
            }
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> queue('\n');
            case GLFW.GLFW_KEY_BACKSPACE -> queue('\b');
            case GLFW.GLFW_KEY_TAB -> queue('\t');
            case GLFW.GLFW_KEY_UP -> queue("\u001B[A");
            case GLFW.GLFW_KEY_DOWN -> queue("\u001B[B");
            case GLFW.GLFW_KEY_RIGHT -> queue("\u001B[C");
            case GLFW.GLFW_KEY_LEFT -> queue("\u001B[D");
            case GLFW.GLFW_KEY_HOME -> queue("\u001B[H");
            case GLFW.GLFW_KEY_END -> queue("\u001B[F");
            case GLFW.GLFW_KEY_DELETE -> queue("\u001B[3~");
            default -> {
                // Les autres touches ne font rien : aucune ne doit fermer l'écran pendant la frappe.
            }
        }
        return true;
    }

    // ---- Boutons -------------------------------------------------------------------------

    @Override
    protected void init() {
        Computer.Control[] controls = {Computer.Control.RESET, Computer.Control.RUN, Computer.Control.PAUSE,
                Computer.Control.STEP};
        List<Component> labels = new ArrayList<>();
        for (Computer.Control control : controls) {
            labels.add(Component.translatable(
                    "screen.siliciumcraft.terminal." + control.name().toLowerCase(Locale.ROOT)));
        }
        labels.add(Component.translatable("screen.siliciumcraft.terminal.registers"));
        labels.add(Component.translatable("screen.siliciumcraft.terminal.editor"));
        labels.add(Component.translatable("screen.siliciumcraft.terminal.import"));
        // Chacun selon son texte, plus une marge commune : sept boutons doivent tenir dans 320 pixels.
        int texts = labels.stream().mapToInt(font::width).sum();
        int margin = Math.clamp((width - 2 * MARGIN - texts - (labels.size() - 1) * GAP) / labels.size(), 2, 16);
        int x = (width - texts - labels.size() * margin - (labels.size() - 1) * GAP) / 2;
        List<Button> buttons = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            int buttonWidth = font.width(labels.get(i)) + margin;
            buttons.add(addRenderableWidget(Button.builder(labels.get(i), button -> {
                if (index < controls.length) {
                    PacketDistributor.sendToServer(new ComputerControlPayload(pos, controls[index]));
                } else if (index == controls.length) {
                    registersChoice = !registersShown();
                } else if (index == controls.length + 1) {
                    tapeHand().ifPresent(hand -> {
                        show(Component.empty(), DIM_TEXT);
                        PacketDistributor.sendToServer(new RequestSourcePayload(pos, hand));
                    });
                } else {
                    minecraft.setScreen(new ProgramImportScreen(this));
                }
                setFocused(null);
            }).bounds(x, height - 20, buttonWidth, 18).build()));
            x += buttonWidth + GAP;
        }
        Component debug = Component.translatable("screen.siliciumcraft.terminal.debugger");
        int debugWidth = font.width(debug) + 8;
        debuggerButton = addRenderableWidget(Button.builder(debug, button -> {
            debugState = null;
            minecraft.setScreen(new DebuggerScreen(this));
        }).bounds(width - MARGIN - debugWidth, 1, debugWidth, 13).build());
        computerButtons = buttons.subList(0, controls.length);
        tapeButtons = buttons.subList(controls.length + 1, buttons.size());
        updateButtons();
    }

    private void updateButtons() {
        debuggerButton.active = status != null && status.connected();
        for (Button button : computerButtons) {
            button.active = status != null && status.connected();
        }
        for (Button button : tapeButtons) {
            button.active = tapeHand().isPresent();
        }
    }

    // ---- Dessin ----------------------------------------------------------------------

    /**
     * Place de l'écran texte. Un point de la police y couvre un nombre <b>entier</b> de pixels réels, quelle
     * que soit l'échelle de l'interface : les lettres restent nettes et les colonnes alignées.
     */
    private record Layout(float x, float y, float scale) {
    }

    /** @return la largeur laissée à l'écran texte, registres affichés à côté ou non */
    private int textWidth(boolean registers) {
        return registers ? width - 3 * MARGIN - REGISTER_PANEL : width - 2 * MARGIN;
    }

    /** @return pixels réels par point de police ; entier dès qu'il y en a au moins un */
    private double pixelsPerDot(boolean registers) {
        double gui = minecraft.getWindow().getGuiScale();
        double fit = Math.min(textWidth(registers) * gui / TERM_WIDTH,
                (height - TITLE_HEIGHT - BOTTOM_HEIGHT) * gui / TERM_HEIGHT);
        return fit >= 1 ? Math.floor(fit) : fit;
    }

    /**
     * Tant que le joueur n'a rien demandé, le panneau n'est déplié que s'il ne coûte rien : écran texte à côté
     * aussi grand et net que sans lui.
     */
    private boolean registersShown() {
        if (registersChoice != null) {
            return registersChoice;
        }
        double beside = pixelsPerDot(true);
        return beside >= 1 && beside >= pixelsPerDot(false);
    }

    private Layout layout() {
        double gui = minecraft.getWindow().getGuiScale();
        boolean registers = registersShown();
        float scale = (float) (pixelsPerDot(registers) / gui);
        double x = (registers ? MARGIN : width / 2.0 - textWidth(false) / 2.0)
                + (textWidth(registers) - TERM_WIDTH * scale) / 2.0;
        double y = TITLE_HEIGHT + (height - TITLE_HEIGHT - BOTTOM_HEIGHT - TERM_HEIGHT * scale) / 2.0;
        // Sur un pixel réel entier.
        return new Layout((float) (Math.round(x * gui) / gui), (float) (Math.round(y * gui) / gui), scale);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, 0xC0101216);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, MARGIN, 4, TITLE, false);
        int messageEnd = debuggerButton.getX() - MARGIN;
        if (upload != null) {
            String percent = upload.percent() + " %";
            messageEnd -= font.width(percent);
            graphics.drawString(font, percent, messageEnd, 4, DIM_TEXT, false);
            messageEnd -= MARGIN;
        }
        drawMessage(graphics, MARGIN + font.width(title) + 10, messageEnd, mouseX, mouseY);
        Layout layout = layout();
        drawTerminal(graphics, layout);
        drawStatus(graphics);
        if (registersShown()) {
            drawRegisters(graphics);
        }
    }

    /** Le message du titre, coupé avant ce qui le suit ; en entier sous la souris. */
    private void drawMessage(GuiGraphics graphics, int x, int end, int mouseX, int mouseY) {
        if (font.width(message) <= end - x) {
            graphics.drawString(font, message, x, 4, messageColor, false);
            return;
        }
        String cut = font.plainSubstrByWidth(message.getString(), Math.max(0, end - x - font.width("…"))) + "…";
        graphics.drawString(font, cut, x, 4, messageColor, false);
        if (mouseX >= x && mouseX < end && mouseY < TITLE_HEIGHT) {
            graphics.renderTooltip(font, font.split(message, width / 2), mouseX, mouseY);
        }
    }

    private void drawTerminal(GuiGraphics graphics, Layout layout) {
        graphics.pose().pushPose();
        graphics.pose().translate(layout.x(), layout.y(), 0);
        graphics.pose().scale(layout.scale(), layout.scale(), 1);
        graphics.fill(-3, -3, TERM_WIDTH + 3, TERM_HEIGHT + 3, EDGE);
        graphics.fill(-2, -2, TERM_WIDTH + 2, TERM_HEIGHT + 2, BACKGROUND);
        boolean blink = Util.getMillis() / BLINK_MS % 2 == 0;
        // drawManaged : un seul envoi à la carte graphique pour les 1920 cases.
        graphics.drawManaged(() -> {
            for (int row = 0; row < TerminalBuffer.ROWS; row++) {
                for (int column = 0; column < TerminalBuffer.COLUMNS; column++) {
                    int attribute = screen.attributeAt(row, column);
                    int[] inks = (attribute & TerminalBuffer.BOLD) != 0 ? BRIGHT_INKS : INKS;
                    int ink = inks[Math.min(attribute & TerminalBuffer.COLOR_MASK, TerminalBuffer.DEFAULT_COLOR)];
                    boolean cursor = blink && row == screen.cursorRow() && column == screen.cursorColumn();
                    boolean inverse = (attribute & TerminalBuffer.INVERSE) != 0 ^ cursor;
                    int x = column * MonoText.CELL_WIDTH;
                    int y = row * MonoText.CELL_HEIGHT;
                    if (inverse) {
                        graphics.fill(x, y, x + MonoText.CELL_WIDTH, y + MonoText.CELL_HEIGHT, ink);
                    }
                    MonoText.draw(graphics, font, screen.charAt(row, column), x, y, inverse ? BACKGROUND : ink);
                }
            }
        });
        graphics.pose().popPose();
    }

    private void drawStatus(GuiGraphics graphics) {
        int y = height - BOTTOM_HEIGHT + 4;
        if (status == null) {
            line(graphics, Component.translatable("screen.siliciumcraft.terminal.waiting"), y, DIM_TEXT);
        } else if (!status.connected()) {
            line(graphics, Component.translatable("screen.siliciumcraft.terminal.no_computer"), y, WARNING);
        } else if (status.monitor().isEmpty()) {
            line(graphics, Component.translatable("screen.siliciumcraft.terminal.not_working"), y, ERROR);
        } else {
            Monitor monitor = status.monitor().get();
            Locale locale = InventionReportScreen.locale();
            line(graphics, Component.translatable("screen.siliciumcraft.terminal.status", hex(monitor.pc()),
                    EngineeringFormat.format(monitor.frequencyHz(), "Hz", locale),
                    (int) Math.floor(status.speed() * 100.0),
                    EngineeringFormat.format(status.powerW(), "W", locale)), y, TEXT);
            ChassisStatus state = status.status().orElseThrow(); // présent : connected() l'a vérifié
            if (state == ChassisStatus.NO_POWER || state == ChassisStatus.WAITING) {
                // Les registres restent affichés, mais rien ne tourne : le dire comme l'écran du châssis.
                line(graphics, Component.translatable("screen.siliciumcraft.chassis.status."
                        + state.name().toLowerCase(Locale.ROOT)), y + LINE,
                        state == ChassisStatus.NO_POWER ? ERROR : WARNING);
            } else if (monitor.stop().isPresent()) {
                String cause = monitor.stop().get().name().toLowerCase(Locale.ROOT);
                Component reason = Component.translatable("screen.siliciumcraft.terminal.stopped",
                        Component.translatable("screen.siliciumcraft.terminal.stop." + cause),
                        hex(monitor.stopValue()));
                Component explained = reason.copy().append(" ")
                        .append(Component.translatable("screen.siliciumcraft.terminal.explain." + cause));
                List<FormattedCharSequence> lines = font.split(explained, width - 2 * MARGIN);
                for (int i = 0; i < Math.min(2, lines.size()); i++) {
                    graphics.drawString(font, lines.get(i), MARGIN, y + (i + 1) * LINE, ERROR, false);
                }
            } else {
                line(graphics, Component.translatable(monitor.paused()
                                ? "screen.siliciumcraft.terminal.paused" : "screen.siliciumcraft.terminal.running"),
                        y + LINE, monitor.paused() ? WARNING : OK);
            }
        }
    }

    private void line(GuiGraphics graphics, Component content, int y, int color) {
        graphics.drawString(font, content, MARGIN, y, color, false);
    }

    static String hex(int value) {
        return String.format(Locale.ROOT, "%08X", value);
    }

    /** Toujours à côté de l'écran texte, qui rétrécit s'il le faut. */
    private void drawRegisters(GuiGraphics graphics) {
        int x = width - REGISTER_PANEL - MARGIN;
        int rows = REGISTER_NAMES.size() / 2;
        int rowHeight = Math.min(MonoText.CELL_HEIGHT, (height - TITLE_HEIGHT - BOTTOM_HEIGHT - 4) / rows);
        int y = TITLE_HEIGHT + 2;
        Optional<Monitor> monitor = status == null ? Optional.empty() : status.monitor();
        graphics.fill(x - 2, y - 2, x + REGISTER_PANEL + 2, y + rows * rowHeight + 1, BACKGROUND);
        graphics.drawManaged(() -> {
            for (int i = 0; i < REGISTER_NAMES.size(); i++) {
                int left = x + i / rows * REGISTER_COLUMN;
                int top = y + i % rows * rowHeight;
                MonoText.draw(graphics, font, REGISTER_NAMES.get(i), left, top, DIM_TEXT);
                String value = monitor.isPresent() ? hex(monitor.get().registers().get(i)) : "--------";
                MonoText.draw(graphics, font, value, left + 5 * MonoText.CELL_WIDTH, top,
                        changed(i) ? WARNING : TEXT);
            }
        });
    }
}
