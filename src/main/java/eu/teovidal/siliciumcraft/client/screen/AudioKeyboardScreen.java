package eu.teovidal.siliciumcraft.client.screen;

import java.util.Optional;
import java.util.OptionalInt;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.client.rack.Box;
import eu.teovidal.siliciumcraft.client.rack.HeldKeys;
import eu.teovidal.siliciumcraft.client.rack.Knobs;
import eu.teovidal.siliciumcraft.client.rack.Note;
import eu.teovidal.siliciumcraft.client.rack.Piano;
import eu.teovidal.siliciumcraft.client.rack.RackPalette;
import eu.teovidal.siliciumcraft.client.sound.RackSoundscape;
import eu.teovidal.siliciumcraft.network.KeyboardKeyPayload;
import eu.teovidal.siliciumcraft.network.LeaveKeyboardPayload;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Écran du bloc clavier : on joue à la souris ou au clavier de l'ordinateur. Les notes sont dans {@link HeldKeys}, les
 * touches dans {@link Piano} ; l'écran dessine, fait entendre et transmet.
 */
public final class AudioKeyboardScreen extends Screen {

    private static final String PREFIX = "screen.siliciumcraft.rack.keyboard.";

    /** Marge ajoutée à la portée d'interaction, comme pour le rack. */
    private static final double REACH_MARGIN = 4.0;
    /** Source de la souris dans {@link HeldKeys} : aucun code de clavier n'a cette valeur. */
    private static final int MOUSE = Integer.MIN_VALUE;

    private static final int BACKGROUND = 0xF0101418;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int WARNING = 0xFFFFD54A;
    private static final int WHITE_KEY = 0xFFE8EAEE;
    private static final int BLACK_KEY = 0xFF20242C;
    private static final int PRESSED_KEY = 0xFF2F7DE1;
    private static final int DEAD_KEY = 0xFF6A707A;

    private static final int MARGIN = 6;
    private static final int LINE = 10;
    private static final int BUTTON = 20;
    private static final int MAX_WHITE_WIDTH = 28;
    private static final int MAX_WHITE_HEIGHT = 130;
    private static final int MIN_WHITE_HEIGHT = 60;
    /** Lignes réservées au texte d'état et à l'aide. */
    private static final int STATUS_LINES = 3;
    private static final int HELP_LINES = 2;

    private final BlockPos pos;
    private final Optional<BlockPos> rack;
    private final Block block;
    private final HeldKeys held = new HeldKeys();

    private RackSignals.Key sent = RackSignals.Key.INITIAL;
    /** Le rack tient ici une note de ce clavier : il faudra la lâcher, même détaché entre-temps. */
    private boolean isSounding;
    private int octave;
    /** Touche sous la souris tant que le bouton est enfoncé. */
    private OptionalInt mouseKey = OptionalInt.empty();
    private boolean mouseDown;
    private Piano.Board board;
    private int titleY;
    private int octaveY;

    private AudioKeyboardScreen(BlockPos pos, Optional<BlockPos> rack, Block block) {
        super(Component.translatable(PREFIX + "title"));
        this.pos = pos;
        this.rack = rack;
        this.block = block;
    }

    /** @param rack rack relié à ce clavier */
    public static void open(BlockPos keyboard, Optional<BlockPos> rack) {
        Minecraft minecraft = Minecraft.getInstance();
        // Un double clic demande deux écrans : le second fermerait le premier, qui rendrait la place.
        boolean isShown = minecraft.screen instanceof AudioKeyboardScreen shown && shown.pos.equals(keyboard);
        if (minecraft.level != null && !isShown) {
            minecraft.setScreen(new AudioKeyboardScreen(keyboard, rack,
                    minecraft.level.getBlockState(keyboard).getBlock()));
        }
    }

    // ---- Vie de l'écran -----------------------------------------------------------------------------------

    @Override
    protected void init() {
        int whiteWidth = Math.min(MAX_WHITE_WIDTH, (width - 2 * MARGIN) / Piano.WHITE_KEYS);
        int fixed = LINE * (1 + STATUS_LINES + HELP_LINES) + BUTTON + 4 * MARGIN;
        int whiteHeight = Math.clamp(height - fixed, MIN_WHITE_HEIGHT, MAX_WHITE_HEIGHT);
        titleY = Math.max(0, (height - fixed - whiteHeight) / 2) + MARGIN / 2;
        octaveY = titleY + LINE * (1 + STATUS_LINES) + MARGIN / 2;
        int keysWidth = whiteWidth * Piano.WHITE_KEYS;
        int left = (width - keysWidth) / 2;
        board = Piano.board(left, octaveY + BUTTON + MARGIN, whiteWidth, whiteHeight);
        addRenderableWidget(Button.builder(Component.literal("←"), button -> shift(-1))
                .bounds(left, octaveY, BUTTON, BUTTON)
                .createNarration(narration -> Component.translatable(PREFIX + "lower")).build());
        addRenderableWidget(Button.builder(Component.literal("→"), button -> shift(1))
                .bounds(left + keysWidth - BUTTON, octaveY, BUTTON, BUTTON)
                .createNarration(narration -> Component.translatable(PREFIX + "higher")).build());
    }

    @Override
    public void tick() {
        if (minecraft.level == null || minecraft.player == null || !minecraft.level.getBlockState(pos).is(block)
                || !minecraft.player.canInteractWithBlock(pos, REACH_MARGIN)) {
            onClose();
            return;
        }
        if (!minecraft.isWindowActive()) {
            releaseAll(); // les relâchements ne nous parviendront pas
        } else if (mouseDown && GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            releaseMouse();
        }
    }

    @Override
    public void removed() {
        releaseAll();
        if (minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new LeaveKeyboardPayload(pos));
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Jeu ----------------------------------------------------------------------------------------------

    /** @return le rack, tant qu'il est là et que personne n'en a détaché ce clavier */
    private Optional<AudioRackView> linkedRack() {
        return rackView().filter(view -> view.keyboard().filter(pos::equals).isPresent());
    }

    private Optional<AudioRackView> rackView() {
        return rack.flatMap(at -> minecraft.level != null
                && minecraft.level.getBlockEntity(at) instanceof AudioRackView view
                ? Optional.of(view) : Optional.empty());
    }

    /** Fait entendre et transmet la touche, si elle a changé. */
    private void publish() {
        RackSignals.Key key = held.key();
        if (key.equals(sent)) {
            return;
        }
        sent = key;
        if (linkedRack().isPresent() || isSounding && !key.open()) {
            isSounding = key.open();
            rack.ifPresent(at -> RackSoundscape.play(at, key));
            // La façade aussi : un flux rouvert repart de la touche qu'elle montre.
            rackView().ifPresent(view -> view.receive(view.signals().with(key)));
        }
        if (minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new KeyboardKeyPayload(pos, (int) Util.getMillis(), key));
        }
    }

    private void releaseAll() {
        mouseDown = false;
        mouseKey = OptionalInt.empty();
        held.releaseAll();
        publish();
    }

    private void releaseMouse() {
        mouseDown = false;
        mouseKey = OptionalInt.empty();
        held.release(MOUSE);
        publish();
    }

    private void shift(int steps) {
        octave = Math.clamp(octave + steps, Piano.LOWEST_OCTAVE, Piano.HIGHEST_OCTAVE);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        OptionalInt key = board.keyAt(mouseX, mouseY);
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || key.isEmpty()) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        setFocused(null);
        mouseDown = true;
        mouseKey = key;
        Piano.semitone(key.getAsInt(), octave).ifPresent(note -> held.press(MOUSE, note));
        publish();
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        OptionalInt key = board.keyAt(mouseX, mouseY);
        // Entre deux touches ou hors du piano, la dernière note reste.
        if (mouseDown && key.isPresent() && !key.equals(mouseKey)) {
            mouseKey = key;
            Piano.semitone(key.getAsInt(), octave).ifPresent(note -> held.slide(MOUSE, note));
            publish();
        }
        return mouseDown || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && mouseDown) {
            releaseMouse();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            shift(keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        OptionalInt key = Piano.keyOfCode(keyCode);
        if (key.isPresent()) {
            Piano.semitone(key.getAsInt(), octave).ifPresent(note -> held.press(keyCode, note));
            publish();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (Piano.keyOfCode(keyCode).isPresent()) {
            held.release(keyCode);
            publish();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    // ---- Dessin -------------------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, BACKGROUND);
        graphics.drawCenteredString(font, title, width / 2, titleY, TEXT);
        boolean linked = linkedRack().isPresent();
        Component status = Component.translatable(PREFIX + (linked ? "linked" : "unlinked"));
        wrapped(graphics, status, titleY + LINE + 2, STATUS_LINES, linked ? DIM_TEXT : WARNING);

        MutableComponent shown = Component.translatable(PREFIX + "octave", octave > 0 ? "+" + octave : "" + octave);
        RackSignals.Key key = held.key();
        if (key.open()) {
            shown.append(" · ").append(AudioRackScreen.noteName(Note.of(key.pitchV())));
        }
        graphics.drawCenteredString(font, shown, width / 2, octaveY + (BUTTON - 8) / 2, TEXT);

        for (boolean black : new boolean[] {false, true}) {
            for (int i = 0; i < Piano.KEYS; i++) {
                if (Piano.isBlack(i) == black) {
                    drawKey(graphics, i);
                }
            }
        }
        wrapped(graphics, Component.translatable(PREFIX + "help"), board.keys().getFirst().bottom() + MARGIN,
                HELP_LINES, DIM_TEXT);
    }

    private void wrapped(GuiGraphics graphics, Component text, int y, int most, int color) {
        int line = 0;
        for (FormattedCharSequence part : font.split(text, width - 2 * MARGIN)) {
            if (line < most) {
                graphics.drawString(font, part, (width - font.width(part)) / 2, y + line++ * LINE, color, false);
            }
        }
    }

    /** Une touche : sa couleur, les noms qu'elle porte sur le clavier du joueur, et la note des do. */
    private void drawKey(GuiGraphics graphics, int key) {
        Box box = board.keys().get(key);
        boolean black = Piano.isBlack(key);
        OptionalInt note = Piano.semitone(key, octave);
        int color = note.isEmpty() ? DEAD_KEY : held.holds(note.getAsInt()) ? PRESSED_KEY
                : black ? BLACK_KEY : WHITE_KEY;
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), color);
        graphics.renderOutline(box.x(), box.y(), box.width(), box.height(), RackPalette.INK);
        int ink = black ? TEXT : RackPalette.INK;
        int y = box.bottom() - LINE;
        if (!black && note.isPresent() && Math.floorMod(note.getAsInt(), Knobs.SEMITONES_PER_V) == 0) {
            fitted(graphics, AudioRackScreen.noteName(Note.of((double) note.getAsInt() / Knobs.SEMITONES_PER_V)).getString(), box, y, ink);
            y -= LINE + 2;
        }
        for (int code : Piano.codes(key).reversed()) {
            String name = InputConstants.getKey(code, GLFW.glfwGetKeyScancode(code)).getDisplayName().getString();
            fitted(graphics, name, box, y, ink);
            y -= LINE;
        }
    }

    /** Écrit un nom centré au bas d'une touche, réduit s'il ne tient pas. */
    private void fitted(GuiGraphics graphics, String label, Box box, int y, int color) {
        float scale = Math.min(1.0f, (box.width() - 2.0f) / Math.max(1, font.width(label)));
        graphics.pose().pushPose();
        graphics.pose().translate(box.centerX() - (font.width(label) - 1) * scale / 2, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, label, 0, 0, color, false);
        graphics.pose().popPose();
    }
}
