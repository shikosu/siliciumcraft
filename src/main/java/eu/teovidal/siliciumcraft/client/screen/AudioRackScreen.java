package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.rack.Box;
import eu.teovidal.siliciumcraft.client.rack.CableCurve;
import eu.teovidal.siliciumcraft.client.rack.CableDrag;
import eu.teovidal.siliciumcraft.client.rack.Control;
import eu.teovidal.siliciumcraft.client.rack.EditThrottle;
import eu.teovidal.siliciumcraft.client.rack.GatePushes;
import eu.teovidal.siliciumcraft.client.rack.Knobs;
import eu.teovidal.siliciumcraft.client.rack.Note;
import eu.teovidal.siliciumcraft.client.rack.RackLayout;
import eu.teovidal.siliciumcraft.client.rack.RackPalette;
import eu.teovidal.siliciumcraft.client.rack.Selectors;
import eu.teovidal.siliciumcraft.client.sound.RackSoundscape;
import eu.teovidal.siliciumcraft.item.AudioSummary;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackStatus;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Façade d'un rack de synthé : on y tire les cordons et on tourne les boutons. L'écran dessine et transmet ; la
 * disposition et les gestes sont dans le paquetage {@code client.rack}, les règles dans {@link RackState}.
 */
public class AudioRackScreen extends Screen {

    private static final String PREFIX = "screen.siliciumcraft.rack.";

    /** Marge ajoutée à la portée d'interaction, comme pour le terminal. */
    private static final double REACH_MARGIN = 4.0;
    private static final long DOUBLE_CLICK_MS = 250;
    /** Durée d'affichage d'une valeur après un cran de molette ou de clavier. */
    private static final long VALUE_SHOWN_MS = 1500;
    private static final int TOOLTIP_WIDTH = 190;
    private static final float SMALL_TEXT = 0.75f;

    // ---- Couleurs, celles des écrans voisins -------------------------------------
    private static final int BACKGROUND = 0xF0101418;
    private static final int PANEL = 0xFF23272F;
    private static final int EDGE = 0xFF3A414D;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int WARNING = 0xFFFFD54A;
    private static final int ERROR = 0xFFFF5A52;
    private static final int VALID = 0xFF7FD08A;
    private static final int MEASURING = 0xFF1F5FBF;
    private static final int REFUSED = 0xFFB3261E;
    private static final int HIGHLIGHT = 0xFFFFD54A;

    // ---- Cordons ----------------------------------------------------------------
    private static final double CABLE_WIDTH = 2.0;
    private static final double CABLE_OUTLINE = 3.6;
    private static final double CABLE_REACH = 3.0;
    private static final int ALPHA_NORMAL = 0xB4;
    private static final int ALPHA_FRONT = 0xFF;
    private static final int ALPHA_BACK = 0x48;

    /** Course d'un bouton rond : de −135° à +135°, 0 en haut. */
    private static final double KNOB_SWEEP_RAD = Math.toRadians(270);
    /** Pleine hauteur de la jauge : ±10 V après le volume, là où la sortie écrête. */
    private static final double METER_MAX_V = 10.0;
    private static final double METER_HALF_V = 5.0;

    private final BlockPos pos;
    private final RackHost host;
    private final EditThrottle throttle;
    private final GatePushes pushes = new GatePushes(this::closeGate);
    private final Map<Control, ControlWidget> widgets = new HashMap<>();

    private RackState state = RackState.empty();
    private RackSignals signals = RackSignals.NONE;
    private boolean keyboardLinked;
    /** Lu une fois par image : un autre fil le change à tout moment. */
    private Optional<RackStatus> sound = Optional.empty();
    private RackLayout layout;
    private Map<Control, Box> controls = Map.of();

    private CableDrag cable;
    private boolean cableByKeyboard;
    private Knobs.Drag knob;
    private double lastMouseY;
    /** Porte tenue à la souris, ou au clavier. */
    private Control.Level mouseGate;
    private Control.Level keyGate;

    private Control lastClicked;
    private long lastClickMs;
    private Control shownValue;
    private long shownValueUntilMs;

    public AudioRackScreen(BlockPos pos, RackHost host) {
        super(Component.translatable(PREFIX + "title"));
        this.pos = pos;
        this.host = host;
        this.throttle = new EditThrottle(host::send);
    }

    /** Ouvre la façade du rack posé à cette position, s'il y en a un. */
    public static void open(BlockPos pos) {
        RackHost host = worldHost(pos);
        if (host.view().isPresent()) {
            Minecraft.getInstance().setScreen(new AudioRackScreen(pos, host));
        }
    }

    private static RackHost worldHost(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        return new RackHost() {
            @Override
            public Optional<AudioRackView> view() {
                return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof AudioRackView rack
                        ? Optional.of(rack) : Optional.empty();
            }

            @Override
            public Optional<RackStatus> sound() {
                return RackSoundscape.status(pos);
            }

            @Override
            public void send(RackEdit edit) {
                if (view().orElse(null) instanceof AudioRackBlockEntity rack) {
                    PacketDistributor.sendToServer(rack.request(edit));
                }
            }

            @Override
            public boolean inReach() {
                return minecraft.player != null && minecraft.player.canInteractWithBlock(pos, REACH_MARGIN);
            }

            @Override
            public boolean mouseHeld() {
                return GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT)
                        == GLFW.GLFW_PRESS;
            }

            @Override
            public boolean windowActive() {
                return minecraft.isWindowActive();
            }
        };
    }

    // ---- Vie de l'écran -----------------------------------------------------------------------------------

    @Override
    protected void init() {
        cancel();
        widgets.clear();
        layout = null;
        sync();
    }

    /** Suit le rack : un nouvel objet à chaque changement, chez nous ou chez un autre joueur. */
    private void sync() {
        sound = host.sound();
        RackState current = host.view().map(AudioRackView::state).orElse(state);
        RackSignals received = host.view().map(AudioRackView::signals).orElse(signals);
        boolean linked = host.view().flatMap(AudioRackView::keyboard).isPresent();
        if (layout != null && current == state && received.equals(signals) && linked == keyboardLinked) {
            return;
        }
        state = current;
        signals = received;
        keyboardLinked = linked;
        layout = RackLayout.of(width, height,
                state.modules().stream().map(module -> module.map(RackLayout.Shape::of)).toList());
        controls = layout.controls(state);
        if (!widgets.keySet().equals(controls.keySet())) {
            Control focused = focusedControl().orElse(null);
            clearWidgets();
            setFocused(null); // clearWidgets ne le fait pas
            widgets.clear();
            controls.forEach((control, box) -> widgets.put(control, addWidget(new ControlWidget(control, box))));
            if (widgets.containsKey(focused)) {
                setFocused(widgets.get(focused));
            }
        }
        widgets.forEach((control, widget) -> widget.setMessage(describe(control)));
        // Un module retiré emporte les gestes qui le visaient.
        if (knob != null && !controls.containsKey(knob.knob())) {
            knob = null;
        }
        if (cable != null && !controls.containsKey(cable.anchor())) {
            cable = null;
        }
    }

    @Override
    public void tick() {
        if (host.view().isEmpty() || !host.inReach()) {
            onClose();
            return;
        }
        sync();
        boolean mouseGesture = knob != null || mouseGate != null || cable != null && !cableByKeyboard;
        if (!host.windowActive() || mouseGesture && !host.mouseHeld()) {
            cancel(); // le relâchement ne nous parviendra pas
        }
        pushes.tick();
        throttle.flush();
    }

    /** Envoie tout de suite les réglages qui attendaient la fin du tick. */
    public void flush() {
        throttle.flush();
    }

    @Override
    public void removed() {
        cancel();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Abandonne les gestes en cours : les portes se ferment, le cordon tenu reste où il était. */
    private void cancel() {
        pushes.releaseAll();
        mouseGate = null;
        keyGate = null;
        knob = null;
        cable = null;
        throttle.flush();
    }

    // ---- Gestes -------------------------------------------------------------------------------------------

    /** Applique ici puis envoie ; un geste impossible n'est pas envoyé. */
    private void apply(RackEdit edit, boolean continuous) {
        Optional<AudioRackView> view = host.view();
        if (view.isEmpty() || view.get().state().edit(edit).isEmpty()) {
            return;
        }
        view.get().apply(edit);
        if (continuous) {
            throttle.later(edit);
        } else {
            throttle.now(edit);
        }
    }

    private Control.Level pressGate(Control.Level gate) {
        apply(new RackEdit.SetLevel(gate.slot(), gate.signal(), RackState.GATE_OPEN_V), false);
        pushes.press(gate);
        sync();
        return gate;
    }

    private void closeGate(Control.Level gate) {
        // Envoyé même si un cordon vient d'arriver dans cette entrée : le serveur, lui, peut encore tenir la porte.
        RackEdit release = new RackEdit.SetLevel(gate.slot(), gate.signal(), 0.0);
        host.view().ifPresent(view -> {
            view.apply(release);
            throttle.now(release);
        });
    }

    private void select(Control selector, int notches) {
        apply(Selectors.step(state, selector, notches), true);
        sync();
    }

    private void turn(Control control, double notches, boolean fine) {
        double value = Knobs.value(state, control);
        double next = Knobs.stepped(Knobs.range(state, control), control, value, notches, fine);
        if (next != value) {
            apply(Knobs.edit(control, next), true);
            sync();
        }
        showValue(control);
    }

    private void reset(Control control) {
        apply(Knobs.edit(control, Knobs.range(state, control).initial()), false);
        sync();
        showValue(control);
    }

    private void showValue(Control control) {
        shownValue = control;
        shownValueUntilMs = Util.getMillis() + VALUE_SHOWN_MS;
    }

    private void dropCable(Optional<Control> target) {
        CableDrag dropped = cable;
        cable = null;
        dropped.drop(target).forEach(edit -> apply(edit, false));
        sync();
    }

    private void unplug(Control jack) {
        if (CableDrag.source(jack, state.settings()).isPresent()) {
            apply(CableDrag.unplug(jack), false);
            sync();
        }
    }

    private void openReport(int slot) {
        RackModule module = state.modules().get(slot).orElseThrow();
        minecraft.setScreen(new AudioReportScreen(this, module.design().name(),
                new AudioReport.Accepted(module.module(), 0)));
    }

    // ---- Souris -------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        sync();
        setFocused(null);
        Control control = RackLayout.hit(controls, mouseX, mouseY).orElse(null);
        if (control == null) {
            return false;
        }
        // Avant cancel(), qui envoie ce qui attend : des clics rapides ne font qu'un geste par tick.
        if (control.isSelector()
                && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
            select(control, button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? 1 : -1);
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            unplug(control);
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        cancel();
        boolean twice = control.equals(lastClicked) && Util.getMillis() - lastClickMs < DOUBLE_CLICK_MS;
        lastClicked = control;
        lastClickMs = Util.getMillis();
        if (control instanceof Control.Name name) {
            openReport(name.slot());
        } else if (control.isGate()) {
            mouseGate = pressGate((Control.Level) control);
        } else if (control.isKnob() && twice) {
            reset(control);
        } else if (control.isKnob()) {
            knob = new Knobs.Drag(control, Knobs.range(state, control), Knobs.value(state, control));
            lastMouseY = mouseY;
        } else {
            cable = CableDrag.grab(control, state.settings()).orElse(null);
            cableByKeyboard = false;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (knob != null) {
            if (knob.move(lastMouseY - mouseY, hasShiftDown())) {
                apply(Knobs.edit(knob.knob(), knob.value()), true);
                sync();
            }
            lastMouseY = mouseY;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        boolean gesture = knob != null || mouseGate != null || cable != null;
        if (knob != null) {
            showValue(knob.knob());
            knob = null;
        }
        if (mouseGate != null) {
            pushes.release(mouseGate);
            mouseGate = null;
        }
        if (cable != null && !cableByKeyboard) {
            sync();
            if (cable != null) {
                dropCable(RackLayout.hit(controls, mouseX, mouseY));
            }
        }
        if (gesture) {
            throttle.flush();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        sync();
        Optional<Control> control = RackLayout.hit(controls, mouseX, mouseY)
                .filter(found -> found.isKnob() || found.isSelector());
        // Avec Maj, certains systèmes changent la molette en défilement horizontal.
        double notches = Math.signum(scrollY != 0 ? scrollY : scrollX);
        control.ifPresent(found -> {
            if (found.isSelector()) {
                select(found, (int) notches);
            } else {
                turn(found, notches, hasShiftDown());
            }
        });
        return control.isPresent();
    }

    // ---- Clavier ------------------------------------------------------------------------------------------

    private Optional<Control> focusedControl() {
        return getFocused() instanceof ControlWidget widget ? Optional.of(widget.control) : Optional.empty();
    }

    private static boolean isPressKey(int keyCode) {
        return keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER
                || keyCode == GLFW.GLFW_KEY_KP_ENTER;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        sync();
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && cable != null) {
            cable = null;
            return true;
        }
        Control control = focusedControl().orElse(null);
        if (control == null) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        boolean delete = keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE;
        int arrow = switch (keyCode) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT -> -1;
            default -> 0;
        };
        if (control.isSelector()) {
            int notches = isPressKey(keyCode) ? 1 : arrow;
            if (notches != 0) {
                select(control, notches);
                return true;
            }
        } else if (control.isKnob()) {
            if (arrow != 0) {
                turn(control, arrow, hasShiftDown());
                return true;
            }
            if (delete) {
                reset(control);
                return true;
            }
        } else if (isPressKey(keyCode)) {
            if (control instanceof Control.Name name) {
                openReport(name.slot());
            } else if (control.isGate()) {
                if (keyGate == null) {
                    keyGate = pressGate((Control.Level) control);
                }
            } else if (cable == null) {
                cable = CableDrag.grab(control, state.settings()).orElse(null);
                cableByKeyboard = true;
            } else {
                dropCable(Optional.of(control));
            }
            return true;
        } else if (delete && control.isJack()) {
            unplug(control);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyGate != null && isPressKey(keyCode)) {
            pushes.release(keyGate);
            keyGate = null;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    // ---- Textes -------------------------------------------------------------------------------------------

    private static MutableComponent text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /** @return « Do3 » ou « C4 » pour le do du milieu, avec l'écart en centièmes s'il y en a un */
    static MutableComponent noteName(Note note) {
        MutableComponent name = text("note." + note.degree())
                .append(Integer.toString(middleOctave() + note.octave()));
        if (note.cents() != 0) {
            name.append(String.format(Locale.ROOT, " %+d c", note.cents()));
        }
        return name;
    }

    private static Component signalName(JackSignal signal) {
        return text("jack." + signal.name().toLowerCase(Locale.ROOT));
    }

    private RackModule module(int slot) {
        return state.modules().get(slot).orElseThrow();
    }

    private Component moduleName(int slot) {
        String name = module(slot).design().name();
        return name.isBlank() ? Component.translatable("screen.siliciumcraft.report.unnamed")
                : Component.literal(name);
    }

    private static Component shortKind(RackModule module) {
        return text("kind." + ModuleType.of(module.module()).id());
    }

    /** @return « VCO Sirène (2) » : la sorte, le nom et l'emplacement */
    private Component moduleLabel(int slot) {
        return text("module_label", shortKind(module(slot)), moduleName(slot), slot + 1);
    }

    private static String percent(double share) {
        return String.format(InventionReportScreen.locale(), "%.0f %%", 100.0 * share);
    }

    private static String volts(double value) {
        return EngineeringFormat.format(value, "V", InventionReportScreen.locale());
    }

    /** @return l'octave du do du milieu dans cette langue ; 4, l'usage anglais, si la traduction est fautive */
    private static int middleOctave() {
        String octave = text("note.middle_octave").getString();
        return octave.matches("\\d") ? Integer.parseInt(octave) : 4;
    }

    private Component valueText(Control control) {
        double value = Knobs.value(state, control);
        if (!(control instanceof Control.Level level)) {
            return Component.literal(percent(value));
        }
        if (level.signal() != JackSignal.PITCH) {
            return Component.literal(volts(value));
        }
        return text("pitch_value", volts(value), noteName(Note.of(value)));
    }

    private Component sinkSource(Control jack) {
        OptionalInt source = CableDrag.source(jack, state.settings());
        return source.isPresent() ? text("plugged", originLabel(source.getAsInt())) : text("unplugged");
    }

    private static Component sourceName(RackSource source) {
        return text("source." + source.name().toLowerCase(Locale.ROOT));
    }

    /** @return le nom de ce qui part d'ici : un module ou une prise du panneau */
    private Component originLabel(int origin) {
        return RackSource.of(origin).map(AudioRackScreen::sourceName).orElseGet(() -> moduleLabel(origin));
    }

    private Signal gateLevel(int gate) {
        return signals.bus().signal(state.settings().taps().gates().get(gate));
    }

    /** @return le nombre de conducteurs que lit le convertisseur de cet emplacement */
    private int busWidth(int slot) {
        return ((AudioModule.Converter) module(slot).module()).bitV().size();
    }

    private Component busRange(int slot) {
        int first = state.settings().taps().converters().get(slot);
        return text("bus_range", first, first + busWidth(slot) - 1);
    }

    private String busValue(int slot) {
        return signals.bus().text(state.settings().taps().converters().get(slot), busWidth(slot));
    }

    /** Ce que lit le narrateur, et la bulle d'une prise ou d'un bouton. */
    private Component describe(Control control) {
        return switch (control) {
            case Control.Name name -> text("narrate.name", moduleLabel(name.slot()));
            case Control.Output output when output.isPanel() -> explanation(output);
            case Control.Output output -> text("narrate.output", moduleLabel(output.origin()),
                    signalName(module(output.origin()).output()));
            case Control.ConverterTap tap -> text("narrate.converter_tap", moduleLabel(tap.slot()), busRange(tap.slot()),
                    busValue(tap.slot()));
            case Control.GateTap tap -> text("narrate.gate_tap", sourceName(gateSource(tap.gate())),
                    state.settings().taps().gates().get(tap.gate()), gateLevel(tap.gate()).toString());
            case Control.Input input -> text("narrate.input", moduleLabel(input.slot()), signalName(input.signal()),
                    sinkSource(input));
            case Control.Speaker speaker -> text("narrate.speaker", sinkSource(speaker));
            case Control.Level level when level.signal() == JackSignal.GATE -> text("narrate.gate",
                    moduleLabel(level.slot()), text(state.settings().levelV(level.slot(), level.signal()) > 0
                            ? "gate_open" : "gate_closed"));
            case Control.Level level -> text("narrate.level", moduleLabel(level.slot()), signalName(level.signal()),
                    valueText(level));
            case Control.Pot pot -> text("narrate.pot", moduleLabel(pot.slot()),
                    module(pot.slot()).pots().get(pot.index()).ref(), valueText(pot));
            case Control.Volume volume -> text("narrate.volume", valueText(volume));
        };
    }

    private Component bubble(Control control) {
        return switch (control) {
            case Control.Pot pot -> text("bubble", module(pot.slot()).pots().get(pot.index()).ref(), valueText(pot));
            case Control.Volume volume -> text("bubble", text("volume"), valueText(volume));
            case Control.Level level when level.signal() != JackSignal.GATE -> valueText(level);
            case Control.Level level -> text("gate_hint");
            case Control.Input input -> {
                OptionalInt source = CableDrag.source(input, state.settings());
                yield source.isPresent() ? text("from", signalName(input.signal()), originName(source.getAsInt()))
                        : text("input", signalName(input.signal()));
            }
            case Control.Output output when output.isPanel() -> originName(output.origin());
            case Control.Output output -> text("output", signalName(module(output.origin()).output()));
            default -> text("speaker_jack");
        };
    }

    private Component originName(int origin) {
        return RackSource.of(origin).map(AudioRackScreen::sourceName).orElseGet(() -> moduleName(origin));
    }

    private static RackSource gateSource(int gate) {
        return gate == 0 ? RackSource.GATE_A : RackSource.GATE_B;
    }

    /** Les prises du panneau et les sélecteurs ont une infobulle sur plusieurs lignes, pas une bulle. */
    private static boolean isExplained(Control control) {
        return control.isSelector() || control instanceof Control.Output output && output.isPanel();
    }

    private Component explanation(Control control) {
        return switch (control) {
            case Control.Output output -> {
                RackSource source = RackSource.of(output.origin()).orElseThrow();
                yield switch (source) {
                    case KEYBOARD_PITCH, KEYBOARD_GATE -> !keyboardLinked ? text("no_keyboard", sourceName(source))
                            : text(source == RackSource.KEYBOARD_PITCH ? "explain.pitch" : "explain.key_gate",
                                    noteName(Note.of(signals.key().pitchV())),
                                    text(signals.key().open() ? "gate_open" : "gate_closed"));
                    case GATE_A, GATE_B -> {
                        int gate = source == RackSource.GATE_A ? 0 : 1;
                        yield text("explain.bus_gate", sourceName(source),
                                state.settings().taps().gates().get(gate), gateLevel(gate).toString());
                    }
                };
            }
            case Control.GateTap tap -> text("explain.gate_tap", sourceName(gateSource(tap.gate())),
                    state.settings().taps().gates().get(tap.gate()), gateLevel(tap.gate()).toString());
            case Control.ConverterTap tap -> text("explain.converter_tap", busRange(tap.slot()), busValue(tap.slot()));
            default -> throw new IllegalArgumentException("Sans explication : " + control);
        };
    }

    private record Message(Component text, int color) {
    }

    /** Ce qui empêche un module de jouer comme ses boutons le demandent. */
    private enum Trouble {
        MEASURING, REFUSED, UNREADABLE
    }

    /** @return vide si l'emplacement est libre, si son module joue, ou si le rack ne s'entend pas d'ici */
    private Optional<Trouble> trouble(int slot) {
        if (state.modules().get(slot).isEmpty()) {
            return Optional.empty();
        }
        return sound.map(status -> status.slots().get(slot)).map(found -> found.measuring() ? Trouble.MEASURING
                : found.rejected().isPresent() ? Trouble.REFUSED : found.playing() ? null : Trouble.UNREADABLE);
    }

    /** Pourquoi le banc refuse le module à cette position de ses boutons. */
    private Optional<AudioReport.Rejected> rejection(int slot) {
        return trouble(slot).filter(Trouble.REFUSED::equals)
                .flatMap(refused -> sound.orElseThrow().slots().get(slot).rejected());
    }

    private Component refusal(int slot, AudioReport.Rejected reason) {
        return text("refused_detail", moduleLabel(slot), AudioReportScreen.sentence(reason));
    }

    /** Du plus grave au plus anodin ; la ligne d'état montre le premier, son infobulle les montre tous. */
    private List<Message> messages() {
        List<Message> messages = new ArrayList<>();
        Locale locale = InventionReportScreen.locale();
        Optional<AudioRackView> view = host.view();
        if (state.isOverloaded()) {
            messages.add(new Message(text("overload", EngineeringFormat.format(state.powerW(), "W", locale),
                    EngineeringFormat.format(RackState.MAX_POWER_W, "W", locale)), ERROR));
        } else if (view.isPresent() && !view.get().isPlaying()) {
            messages.add(new Message(text("no_power"), ERROR));
        }
        boolean measuring = false;
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            Optional<Trouble> trouble = trouble(slot);
            if (trouble.equals(Optional.of(Trouble.REFUSED))) {
                messages.add(new Message(refusal(slot, rejection(slot).orElseThrow()), ERROR));
            } else if (trouble.equals(Optional.of(Trouble.UNREADABLE))) {
                messages.add(new Message(text("unreadable", moduleLabel(slot)), ERROR));
            }
            measuring |= trouble.equals(Optional.of(Trouble.MEASURING));
        }
        if (measuring) {
            messages.add(new Message(text("measuring"), TEXT));
        }
        if (view.isPresent() && view.get().speakers().isEmpty()) {
            messages.add(new Message(text("no_speaker"), WARNING));
        }
        if (state.settings().outputSlot() == RackSettings.NO_OUTPUT
                && state.modules().stream().anyMatch(Optional::isPresent)) {
            messages.add(new Message(text("no_output"), WARNING));
        }
        if (messages.isEmpty()) {
            messages.add(new Message(text("help"), DIM_TEXT));
        }
        return messages;
    }

    // ---- Dessin -------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        sync();
        super.render(graphics, mouseX, mouseY, partialTick);
        Optional<Control> hovered = RackLayout.hit(controls, mouseX, mouseY);
        // Les cordons, puis les bulles, passent devant tout ce qui précède.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 50);
        drawCables(graphics, hovered, mouseX, mouseY);
        graphics.pose().translate(0, 0, 50);
        focusedControl().ifPresent(control -> {
            Box box = controls.get(control).inflated(2);
            graphics.renderOutline(box.x(), box.y(), box.width(), box.height(), 0xFFFFFFFF);
        });
        Control shown = knob != null ? knob.knob() : mouseGate != null ? null
                : Util.getMillis() < shownValueUntilMs ? shownValue
                : cable != null ? hovered.filter(cable::accepts).orElse(null)
                : hovered.filter(control -> !(control instanceof Control.Name))
                        .or(() -> focusedControl().filter(control -> !(control instanceof Control.Name)))
                        .filter(control -> !control.isSelector() && !(hovered.equals(Optional.of(control))
                                && isExplained(control)))
                        .orElse(null);
        if (shown != null && controls.containsKey(shown)) {
            drawBubble(graphics, controls.get(shown), bubble(shown));
        }
        graphics.pose().popPose();
        if (knob == null && cable == null && mouseGate == null) {
            drawTooltip(graphics, hovered.orElse(null), mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, BACKGROUND);
        drawHeader(graphics);
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            drawPanel(graphics, slot);
        }
        drawOutputPanel(graphics);
        drawSourcePanel(graphics);
        CanvasPainter painter = new CanvasPainter(graphics, font, minecraft.getWindow().getGuiScale());
        double scale = minecraft.getWindow().getGuiScale();
        painter.draw(() -> controls.forEach((control, box) -> drawControl(painter, scale, control, box)));
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            drawLabels(graphics, slot);
        }
        drawSourceLabels(graphics);
        drawStatus(graphics);
    }

    private void drawHeader(GuiGraphics graphics) {
        Box bar = layout.title();
        Locale locale = InventionReportScreen.locale();
        Component power = text("power", EngineeringFormat.format(state.powerW(), "W", locale),
                EngineeringFormat.format(RackState.MAX_POWER_W, "W", locale));
        int powerWidth = font.width(power);
        graphics.drawString(font, clipped(title, bar.width() - powerWidth - 8), bar.x() + 1, bar.y() + 2, TEXT,
                false);
        graphics.drawString(font, power, bar.right() - powerWidth - 1, bar.y() + 2,
                state.isOverloaded() ? ERROR : DIM_TEXT, false);
    }

    private void drawStatus(GuiGraphics graphics) {
        Message first = messages().getFirst();
        Box bar = layout.status();
        graphics.drawString(font, clipped(first.text(), bar.width() - 2), bar.x() + 1, bar.y() + 3, first.color(),
                false);
    }

    /** @return le texte, coupé avec « … » s'il dépasse */
    private String clipped(Component text, int maxWidth) {
        String full = text.getString();
        return font.width(full) <= maxWidth ? full
                : font.plainSubstrByWidth(full, maxWidth - font.width("…")) + "…";
    }

    private void centered(GuiGraphics graphics, Component text, Box box, int color) {
        String shown = clipped(text, box.width());
        graphics.drawString(font, shown, box.x() + (box.width() - font.width(shown) + 1) / 2, box.y(), color,
                false);
    }

    /** Écrit un repère centré, réduit aux trois quarts s'il ne tient pas : « RV1 » sous quatre boutons serrés. */
    private void small(GuiGraphics graphics, String label, Box box, int color) {
        float scale = font.width(label) < box.width() ? 1.0f : SMALL_TEXT;
        String shown = scale == 1.0f ? label : clipped(Component.literal(label), (int) (box.width() / scale));
        graphics.pose().pushPose();
        graphics.pose().translate(box.centerX() - font.width(shown) * scale / 2, box.y() + (1 - scale) * 4, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, shown, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void fill(GuiGraphics graphics, Box box, int color) {
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), color);
    }

    /** Fond d'un emplacement, bandeau du nom et ligne de la sorte. */
    private void drawPanel(GuiGraphics graphics, int slot) {
        RackLayout.ModuleBoxes boxes = layout.modules().get(slot);
        Box frame = boxes.frame();
        Optional<RackModule> module = state.modules().get(slot);
        if (module.isEmpty()) {
            fill(graphics, frame, RackPalette.HOLE);
            graphics.renderOutline(frame.x(), frame.y(), frame.width(), frame.height(), EDGE);
            centered(graphics, text("empty"),
                    new Box(frame.x(), frame.y() + frame.height() / 2 - 4, frame.width(), 8), DIM_TEXT);
            return;
        }
        fill(graphics, frame, RackPalette.ALUMINIUM);
        graphics.renderOutline(frame.x(), frame.y(), frame.width(), frame.height(), RackPalette.ALUMINIUM_EDGE);
        Box name = boxes.name();
        fill(graphics, name, RackPalette.module(ModuleType.of(module.get().module())));
        centered(graphics, moduleName(slot), new Box(name.x() + 1, name.y() + 1, name.width() - 2, 8), 0xFFFFFFFF);

        Box kind = boxes.kind();
        Optional<Trouble> trouble = trouble(slot);
        if (trouble.isEmpty()) {
            Component full = AudioSummary.moduleName(module.get().module());
            centered(graphics, layout.large() && font.width(full) <= kind.width() ? full : shortKind(module.get()),
                    kind, RackPalette.INK);
        } else {
            fill(graphics, kind, trouble.get() == Trouble.MEASURING ? MEASURING : REFUSED);
            centered(graphics, text(switch (trouble.get()) {
                case MEASURING -> "badge.measuring";
                case REFUSED -> "badge.refused";
                case UNREADABLE -> "badge.unreadable";
            }), kind, 0xFFFFFFFF);
        }
        // Filet au-dessus de la sortie.
        boxes.outJack().ifPresent(jack -> graphics.fill(frame.x() + 2, jack.y() - 2, frame.right() - 2,
                jack.y() - 1, RackPalette.ALUMINIUM_EDGE));
    }

    private void drawLabels(GuiGraphics graphics, int slot) {
        if (state.modules().get(slot).isEmpty()) {
            return;
        }
        RackModule module = module(slot);
        RackLayout.ModuleBoxes boxes = layout.modules().get(slot);
        for (int pot = 0; pot < boxes.potLabels().size(); pot++) {
            small(graphics, module.pots().get(pot).ref(), boxes.potLabels().get(pot), RackPalette.INK);
        }
        for (RackLayout.InputBoxes input : boxes.inputs()) {
            centered(graphics, signalName(input.signal()), input.label(), RackPalette.INK);
        }
        if (boxes.tap().isPresent()) {
            selector(graphics, boxes.tap().get(), busRange(slot));
            String value = busValue(slot);
            centered(graphics, Component.literal(value), boxes.tapValue().orElseThrow(),
                    value.contains("X") ? REFUSED : RackPalette.INK);
        }
        Box out = boxes.outLabel().orElseThrow();
        String label = clipped(signalName(module.output()), out.width() - 8);
        graphics.drawString(font, label, out.right() - 8 - font.width(label), out.y(), RackPalette.INK, false);
        graphics.drawString(font, "→", out.right() - 7, out.y(), RackPalette.INK, false);
    }

    private void selector(GuiGraphics graphics, Box box, Component value) {
        fill(graphics, box, RackPalette.HOLE);
        graphics.renderOutline(box.x(), box.y(), box.width(), box.height(), RackPalette.ALUMINIUM_EDGE);
        small(graphics, value.getString(), new Box(box.x() + 1, box.y() + 2, box.width() - 2, 8), TEXT);
    }

    private void drawSourcePanel(GuiGraphics graphics) {
        RackLayout.PanelBoxes boxes = layout.panel();
        Box frame = boxes.frame();
        fill(graphics, frame, PANEL);
        graphics.renderOutline(frame.x(), frame.y(), frame.width(), frame.height(), EDGE);
        centered(graphics, text("in"), boxes.title(), TEXT);
        centered(graphics, text("keys"), boxes.keys(), keyboardLinked ? TEXT : DIM_TEXT);
        centered(graphics, text("bus"), boxes.bus(), TEXT);
    }

    /** Noms, voyants et sélecteurs du panneau d'entrée. */
    private void drawSourceLabels(GuiGraphics graphics) {
        RackLayout.PanelBoxes boxes = layout.panel();
        for (RackSource source : RackSource.values()) {
            Component name = switch (source) {
                case KEYBOARD_PITCH, KEYBOARD_GATE -> signalName(source.signal());
                case GATE_A -> text("gate_a");
                case GATE_B -> text("gate_b");
            };
            boolean dim = isUnlinked(source.origin());
            centered(graphics, name, boxes.jackNames().get(source.ordinal()), dim ? DIM_TEXT : TEXT);
        }
        lamp(graphics, boxes.lamps().get(0), keyboardLinked && signals.key().open() ? Signal.HIGH : Signal.LOW);
        if (keyboardLinked) {
            small(graphics, noteName(Note.of(signals.key().pitchV())).getString(), boxes.note(), TEXT);
        }
        for (int gate = 0; gate < BusTaps.GATES; gate++) {
            lamp(graphics, boxes.lamps().get(gate + 1), gateLevel(gate));
            selector(graphics, boxes.gateTaps().get(gate),
                    Component.literal(Integer.toString(state.settings().taps().gates().get(gate))));
        }
    }

    private boolean isUnlinked(int origin) {
        return !keyboardLinked && RackSource.of(origin)
                .filter(source -> source == RackSource.KEYBOARD_PITCH || source == RackSource.KEYBOARD_GATE)
                .isPresent();
    }

    /** Le niveau s'écrit dans le voyant : la couleur seule ne dirait pas Z ni X. */
    private void lamp(GuiGraphics graphics, Box box, Signal level) {
        fill(graphics, box, switch (level) {
            case HIGH -> RackPalette.signal(JackSignal.GATE);
            case X -> WARNING;
            case LOW, Z -> RackPalette.HOLE;
        });
        graphics.renderOutline(box.x(), box.y(), box.width(), box.height(), EDGE);
        centered(graphics, Component.literal(level.toString()),
                new Box(box.x(), box.y() + (box.height() - 7) / 2, box.width(), 8),
                level == Signal.X ? RackPalette.INK : TEXT);
    }

    private void drawOutputPanel(GuiGraphics graphics) {
        RackLayout.OutputBoxes boxes = layout.output();
        Box frame = boxes.frame();
        fill(graphics, frame, PANEL);
        graphics.renderOutline(frame.x(), frame.y(), frame.width(), frame.height(), EDGE);
        centered(graphics, text("out"), boxes.title(), TEXT);
        centered(graphics, text("jack.audio"), boxes.jackLabel(), DIM_TEXT);
        centered(graphics, text("volume_short"), boxes.volumeLabel(), DIM_TEXT);

        Box meter = boxes.meter();
        fill(graphics, meter, RackPalette.HOLE);
        double peak = METER_MAX_V * sound.map(RackStatus::level).orElse(0.0);
        int lit = (int) Math.round(Math.clamp(peak / METER_MAX_V, 0.0, 1.0) * (meter.height() - 2));
        int color = peak >= METER_MAX_V ? ERROR : peak > METER_HALF_V ? WARNING : VALID;
        graphics.fill(meter.x() + 1, meter.bottom() - 1 - lit, meter.right() - 1, meter.bottom() - 1, color);
    }

    /** Boutons, poussoirs et prises, en pixels physiques. */
    private void drawControl(CanvasPainter painter, double scale, Control control, Box box) {
        double x = box.centerX() * scale;
        double y = box.centerY() * scale;
        double radius = box.width() / 2.0 * scale;
        switch (control) {
            case Control.Name name -> {
            }
            case Control.ConverterTap tap -> {
            }
            case Control.GateTap tap -> {
            }
            case Control.Output output -> {
                painter.disc(x, y, radius, RackPalette.INK);
                painter.disc(x, y, radius - scale, isUnlinked(output.origin()) ? EDGE
                        : RackPalette.signal(state.signalFrom(output.origin())));
                painter.disc(x, y, radius * 0.3, RackPalette.INK);
            }
            case Control.Input input -> socket(painter, scale, x, y, radius, RackPalette.signal(input.signal()));
            case Control.Speaker speaker -> socket(painter, scale, x, y, radius,
                    RackPalette.signal(JackSignal.AUDIO));
            case Control.Level level when level.signal() == JackSignal.GATE -> {
                boolean open = state.settings().levelV(level.slot(), level.signal()) > 0;
                painter.disc(x, y, radius, RackPalette.INK);
                painter.disc(x, y, radius - scale * (open ? 1 : 2),
                        open ? RackPalette.signal(JackSignal.GATE) : RackPalette.ALUMINIUM_EDGE);
            }
            default -> {
                double share = Knobs.range(state, control).share(Knobs.value(state, control));
                double angle = (share - 0.5) * KNOB_SWEEP_RAD;
                painter.disc(x, y, radius, control instanceof Control.Volume ? EDGE : RackPalette.KNOB);
                painter.circle(x, y, radius - scale / 2, scale, RackPalette.INK);
                painter.line(x + Math.sin(angle) * radius * 0.25, y - Math.cos(angle) * radius * 0.25,
                        x + Math.sin(angle) * radius * 0.85, y - Math.cos(angle) * radius * 0.85, 1.5 * scale,
                        RackPalette.POINTER);
            }
        }
    }

    private static void socket(CanvasPainter painter, double scale, double x, double y, double radius, int color) {
        painter.disc(x, y, radius, RackPalette.INK);
        painter.disc(x, y, radius - scale / 2, color);
        painter.disc(x, y, radius - 2 * scale, RackPalette.HOLE);
    }

    private record Cord(double[][] curve, int color, Control from, Control to) {
    }

    private double[][] curve(double x0, double y0, double x1, double y1) {
        double sag = Math.min(layout.large() ? 40 : 24, 6 + Math.hypot(x1 - x0, y1 - y0) * 0.18);
        return CableCurve.points(x0, y0, x1, y1, sag, Math.max(layout.status().y() - 1, Math.max(y0, y1)));
    }

    private Cord cord(int from, Control sink) {
        Control source = new Control.Output(from);
        Box start = controls.get(source);
        Box end = controls.get(sink);
        return new Cord(curve(start.centerX(), start.centerY(), end.centerX(), end.centerY()),
                RackPalette.signal(state.signalFrom(from)), source, sink);
    }

    /** Les cordons posés, sauf celui qu'on tient. */
    private List<Cord> cords() {
        List<Cord> cords = new ArrayList<>();
        Control held = cable == null ? null : cable.pulled().orElse(null);
        for (RackSettings.Cable plugged : state.settings().cables()) {
            Control sink = new Control.Input(plugged.to(), plugged.input());
            if (!sink.equals(held)) {
                cords.add(cord(plugged.from(), sink));
            }
        }
        Control speaker = new Control.Speaker();
        if (state.settings().outputSlot() != RackSettings.NO_OUTPUT && !speaker.equals(held)) {
            cords.add(cord(state.settings().outputSlot(), speaker));
        }
        return cords;
    }

    private void drawCables(GuiGraphics graphics, Optional<Control> hovered, int mouseX, int mouseY) {
        List<Cord> cords = cords();
        // Sur une prise, ses cordons ; ailleurs, le cordon sous la souris. Sur un bouton, tous s'effacent.
        List<Cord> front = hovered.filter(Control::isJack)
                .map(jack -> cords.stream().filter(c -> c.from().equals(jack) || c.to().equals(jack)).toList())
                .orElseGet(() -> hovered.isPresent() ? List.of() : cords.stream()
                        .filter(c -> CableCurve.distance(c.curve(), mouseX, mouseY) <= CABLE_REACH)
                        .limit(1).toList());
        boolean overKnob = knob != null || mouseGate != null
                || hovered.filter(control -> control.isKnob() || control.isGate()).isPresent();
        double scale = minecraft.getWindow().getGuiScale();
        CanvasPainter painter = new CanvasPainter(graphics, font, scale);
        painter.draw(() -> {
            for (Cord cord : cords) {
                if (!front.contains(cord)) {
                    drawCord(painter, scale, cord.curve(), cord.color(),
                            overKnob || cable != null || !front.isEmpty() ? ALPHA_BACK : ALPHA_NORMAL);
                }
            }
            front.forEach(cord -> drawCord(painter, scale, cord.curve(), cord.color(), ALPHA_FRONT));
            if (cable != null) {
                drawHeldCord(painter, scale, hovered, mouseX, mouseY);
            }
        });
    }

    private void drawHeldCord(CanvasPainter painter, double scale, Optional<Control> hovered, int mouseX,
                              int mouseY) {
        controls.forEach((control, box) -> {
            if (cable.accepts(control)) {
                painter.circle(box.centerX() * scale, box.centerY() * scale, (box.width() / 2.0 + 2) * scale,
                        scale, HIGHLIGHT);
            }
        });
        Box anchor = controls.get(cable.anchor());
        // Au clavier, le bout libre suit la prise choisie ; à la souris, le pointeur.
        Box aimed = cableByKeyboard ? focusedControl().map(controls::get).orElse(anchor) : null;
        double x = aimed == null ? mouseX : aimed.centerX();
        double y = aimed == null ? mouseY : aimed.centerY();
        int color = switch (cable.anchor()) {
            case Control.Output output -> RackPalette.signal(state.signalFrom(output.origin()));
            case Control.Input input -> RackPalette.signal(input.signal());
            default -> RackPalette.signal(JackSignal.AUDIO);
        };
        drawCord(painter, scale, curve(anchor.centerX(), anchor.centerY(), x, y), color, ALPHA_FRONT);
    }

    private static void drawCord(CanvasPainter painter, double scale, double[][] curve, int color, int alpha) {
        double[] xs = new double[curve[0].length];
        double[] ys = new double[curve[1].length];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = curve[0][i] * scale;
            ys[i] = curve[1][i] * scale;
        }
        int opacity = alpha << 24;
        painter.polyline(xs, ys, CABLE_OUTLINE * scale, opacity | RackPalette.INK & 0xFFFFFF);
        painter.polyline(xs, ys, CABLE_WIDTH * scale, opacity | color & 0xFFFFFF);
        for (int end : new int[] {0, xs.length - 1}) {
            painter.disc(xs[end], ys[end], 3 * scale, opacity | RackPalette.INK & 0xFFFFFF);
            painter.disc(xs[end], ys[end], 2 * scale, opacity | color & 0xFFFFFF);
        }
    }

    /** Petite étiquette au-dessus de la cible, gardée dans l'écran. */
    private void drawBubble(GuiGraphics graphics, Box target, Component content) {
        int bubbleWidth = font.width(content) + 6;
        int x = Math.clamp((int) target.centerX() - bubbleWidth / 2, 0, Math.max(0, width - bubbleWidth));
        int y = target.y() >= 16 ? target.y() - 15 : target.bottom() + 3;
        graphics.fill(x, y, x + bubbleWidth, y + 12, 0xF0101418);
        graphics.renderOutline(x, y, bubbleWidth, 12, EDGE);
        graphics.drawString(font, content, x + 3, y + 2, 0xFFFFFFFF, false);
    }

    /** Mesures d'un module survolé ailleurs que sur une prise ou un bouton ; messages de la ligne d'état. */
    private void drawTooltip(GuiGraphics graphics, Control hovered, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (layout.status().contains(mouseX, mouseY)) {
            messages().forEach(message -> lines.add(message.text()));
        } else if (hovered != null && isExplained(hovered)) {
            lines.add(explanation(hovered));
        } else if (hovered == null || hovered instanceof Control.Name) {
            for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
                if (state.modules().get(slot).isPresent()
                        && layout.modules().get(slot).frame().contains(mouseX, mouseY)) {
                    describeModule(lines, slot);
                }
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        int wrapWidth = Math.min(TOOLTIP_WIDTH, width - 24);
        lines.forEach(line -> wrapped.addAll(font.split(line, wrapWidth)));
        graphics.renderTooltip(font, wrapped, mouseX, mouseY);
    }

    private void describeModule(List<Component> lines, int slot) {
        RackModule module = module(slot);
        lines.add(moduleName(slot));
        lines.add(AudioSummary.moduleName(module.module()).copy().withColor(DIM_TEXT));
        new AudioSummary(InventionReportScreen.locale(), InventionReportScreen::quantity).rows(module.module())
                .stream().limit(AudioSummary.TOOLTIP_ROWS)
                .forEach(row -> lines.add(Component.translatable(AudioSummary.LINE_KEY,
                        Component.translatable(row.key()), row.value())));
        rejection(slot).ifPresent(reason -> lines.add(
                text("refused_detail", shortKind(module), AudioReportScreen.sentence(reason)).withColor(ERROR)));
        lines.add(text("name_hint").withColor(DIM_TEXT));
    }

    /**
     * Cible invisible pour le clavier et le narrateur ; la souris est gérée par l'écran, et le dessin aussi.
     */
    private static final class ControlWidget extends AbstractWidget {

        private final Control control;

        private ControlWidget(Control control, Box box) {
            super(box.x(), box.y(), box.width(), box.height(), Component.empty());
            this.control = control;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, getMessage());
        }
    }
}
