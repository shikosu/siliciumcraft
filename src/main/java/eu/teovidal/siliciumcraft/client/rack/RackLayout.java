package eu.teovidal.siliciumcraft.client.rack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Disposition de la façade à l'écran, en pixels d'interface. Deux tailles : serrée (dès 320 × 240) et large
 * (dès 570 × 306 environ). Dans les deux, tous les modules sont visibles à la fois.
 *
 * @param large   vrai pour les grands boutons et les noms de sortes en entier
 * @param title   bandeau du haut
 * @param status  ligne d'état du bas
 * @param panel   panneau d'entrée, à gauche
 * @param modules une case par emplacement, dans l'ordre de {@link RackGeometry}
 * @param output  panneau de sortie, à droite
 */
public record RackLayout(boolean large, Box title, Box status, PanelBoxes panel, List<ModuleBoxes> modules,
                         OutputBoxes output) {

    /**
     * Ce qui compte d'un module pour le placer.
     *
     * @param inputs ses entrées, trois au plus
     * @param pots   nombre de potentiomètres en façade
     * @param bus    vrai pour un convertisseur, qui a un sélecteur de conducteurs
     */
    public record Shape(List<JackSignal> inputs, int pots, boolean bus) {

        public static Shape of(RackModule module) {
            return new Shape(module.inputs(), module.pots().size(),
                    module.module() instanceof AudioModule.Converter);
        }
    }

    /** @param knob place du bouton ou du poussoir, pour les signaux qui en ont un */
    public record InputBoxes(JackSignal signal, Optional<Box> knob, Box jack, Box label) {
    }

    /**
     * Un emplacement ; les listes sont vides et les prises absentes s'il est libre.
     *
     * @param tap      sélecteur de conducteurs d'un convertisseur
     * @param tapValue ce qu'il lit
     */
    public record ModuleBoxes(Box frame, Box name, Box kind, List<Box> pots, List<Box> potLabels,
                              List<InputBoxes> inputs, Optional<Box> tap, Optional<Box> tapValue,
                              Optional<Box> outJack, Optional<Box> outLabel) {
    }

    /**
     * @param keys      titre des prises du clavier
     * @param jacks     prises, dans l'ordre de {@link RackSource}
     * @param jackNames leurs noms, dans le même ordre
     * @param lamps     voyants des trois portes : clavier, A, B
     * @param note      note du clavier
     * @param bus       titre des portes du bus
     * @param gateTaps  sélecteurs des portes A et B
     */
    public record PanelBoxes(Box frame, Box title, Box keys, List<Box> jacks, List<Box> jackNames, List<Box> lamps,
                             Box note, Box bus, List<Box> gateTaps) {
    }

    public record OutputBoxes(Box frame, Box title, Box jack, Box jackLabel, Box volume, Box volumeLabel,
                              Box meter) {
    }

    private static final int MARGIN = 2;
    private static final int GAP = 2;
    private static final int BAR = 12;
    private static final int TEXT_HEIGHT = 8;
    private static final int NAME_HEIGHT = 10;
    /** Entrées d'un module, au plus : celles d'une percussion. */
    private static final int MAX_INPUTS = 3;
    private static final int MAX_CELL_WIDTH = 132;
    private static final int MAX_CELL_HEIGHT = 168;
    /** En dessous, la façade est dessinée serrée. */
    private static final int LARGE_CELL_WIDTH = 108;
    private static final int LARGE_CELL_HEIGHT = 140;

    private static final int SMALL_KNOB = 14;
    private static final int LARGE_KNOB = 22;
    private static final int SMALL_JACK = 10;
    private static final int LARGE_JACK = 12;
    private static final int SMALL_OUTPUT_WIDTH = 36;
    private static final int LARGE_OUTPUT_WIDTH = 68;
    private static final int METER_WIDTH = 8;
    /** Laisse « porte » (28 pixels dans la police du jeu) en entier. */
    private static final int SMALL_PANEL_WIDTH = 30;
    private static final int LARGE_PANEL_WIDTH = 48;
    private static final int TAP_HEIGHT = 11;
    private static final int MAX_TAP_WIDTH = 44;

    public static RackLayout of(int width, int height, List<Optional<Shape>> shapes) {
        int cellHeight = Math.min(MAX_CELL_HEIGHT, (height - 2 * BAR - GAP) / RackGeometry.ROWS);
        boolean large = cellHeight >= LARGE_CELL_HEIGHT
                && cellWidth(width, LARGE_PANEL_WIDTH + LARGE_OUTPUT_WIDTH) >= LARGE_CELL_WIDTH;
        int panelWidth = large ? LARGE_PANEL_WIDTH : SMALL_PANEL_WIDTH;
        int outputWidth = large ? LARGE_OUTPUT_WIDTH : SMALL_OUTPUT_WIDTH;
        int cellWidth = Math.min(MAX_CELL_WIDTH, cellWidth(width, panelWidth + outputWidth));
        int totalWidth = panelWidth + GAP + RackGeometry.COLUMNS * (cellWidth + GAP) + outputWidth;
        int rowsHeight = RackGeometry.ROWS * (cellHeight + GAP) - GAP;
        int left = (width - totalWidth) / 2;
        int top = (height - rowsHeight - 2 * BAR) / 2;

        List<ModuleBoxes> modules = new ArrayList<>();
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            Box frame = new Box(left + panelWidth + GAP + slot % RackGeometry.COLUMNS * (cellWidth + GAP),
                    top + BAR + slot / RackGeometry.COLUMNS * (cellHeight + GAP), cellWidth, cellHeight);
            modules.add(module(frame, shapes.get(slot), large));
        }
        Box sources = new Box(left, top + BAR, panelWidth, rowsHeight);
        Box sinks = new Box(left + totalWidth - outputWidth, top + BAR, outputWidth, rowsHeight);
        return new RackLayout(large, new Box(left, top, totalWidth, BAR),
                new Box(left, top + BAR + rowsHeight, totalWidth, BAR), panel(sources, large), List.copyOf(modules),
                output(sinks, large));
    }

    private static int cellWidth(int width, int sidesWidth) {
        return (width - 2 * MARGIN - sidesWidth - (RackGeometry.COLUMNS + 1) * GAP) / RackGeometry.COLUMNS;
    }

    private static ModuleBoxes module(Box frame, Optional<Shape> shape, boolean large) {
        Box name = new Box(frame.x() + 1, frame.y() + 1, frame.width() - 2, NAME_HEIGHT);
        Box kind = new Box(frame.x() + 1, name.bottom() + 1, frame.width() - 2, TEXT_HEIGHT);
        if (shape.isEmpty()) {
            return new ModuleBoxes(frame, name, kind, List.of(), List.of(), List.of(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty());
        }
        int knob = large ? LARGE_KNOB : SMALL_KNOB;
        int jack = large ? LARGE_JACK : SMALL_JACK;
        int centerX = frame.x() + frame.width() / 2;

        int count = shape.get().pots();
        List<Box> pots = new ArrayList<>();
        List<Box> potLabels = new ArrayList<>();
        if (count > 0) {
            int step = Math.min(knob + (large ? 8 : 6), (frame.width() - 2) / count);
            int first = centerX - count * step / 2;
            int potTop = kind.bottom() + (large ? 6 : 2);
            for (int i = 0; i < count; i++) {
                pots.add(Box.centered(first + i * step + step / 2, potTop, knob, knob));
                potLabels.add(new Box(first + i * step, potTop + knob + 1, step, TEXT_HEIGHT));
            }
        }

        // Le bas se place en remontant : sortie, puis libellés, prises et boutons des entrées.
        int outTop = frame.bottom() - jack - 3;
        int labelTop = outTop - TEXT_HEIGHT - 4;
        List<InputBoxes> inputs = new ArrayList<>();
        int columns = shape.get().inputs().size();
        // Trois noms ne tiennent pas côte à côte : celui du milieu descend d'une ligne.
        boolean staggered = columns == MAX_INPUTS;
        int upperLabelTop = staggered ? labelTop - TEXT_HEIGHT - 1 : labelTop;
        int jackTop = upperLabelTop - jack;
        for (int i = 0; i < columns; i++) {
            JackSignal signal = shape.get().inputs().get(i);
            int column = frame.width() / columns;
            int middle = frame.x() + i * column + column / 2;
            int half = (frame.width() - 2) / 2;
            Box label = !staggered ? Box.centered(middle, labelTop, column - 2, TEXT_HEIGHT)
                    : i == 1 ? Box.centered(middle, labelTop, frame.width() - 2, TEXT_HEIGHT)
                    : new Box(i == 0 ? frame.x() + 1 : frame.right() - 1 - half, upperLabelTop, half, TEXT_HEIGHT);
            inputs.add(new InputBoxes(signal,
                    RackState.hasKnob(signal) ? Optional.of(Box.centered(middle, jackTop - knob - 2, knob, knob))
                            : Optional.empty(),
                    Box.centered(middle, jackTop, jack, jack), label));
        }
        Box outJack = new Box(frame.right() - jack - 4, outTop, jack, jack);
        Box outLabel = new Box(frame.x() + 3, outTop + (jack - TEXT_HEIGHT) / 2,
                outJack.x() - frame.x() - 6, TEXT_HEIGHT);
        Optional<Box> tap = Optional.empty();
        Optional<Box> tapValue = Optional.empty();
        if (shape.get().bus()) {
            tapValue = Optional.of(Box.centered(centerX, labelTop, frame.width() - 2, TEXT_HEIGHT));
            tap = Optional.of(Box.centered(centerX, labelTop - TAP_HEIGHT - 2,
                    Math.min(MAX_TAP_WIDTH, frame.width() - 6), TAP_HEIGHT));
        }
        return new ModuleBoxes(frame, name, kind, List.copyOf(pots), List.copyOf(potLabels), List.copyOf(inputs),
                tap, tapValue, Optional.of(outJack), Optional.of(outLabel));
    }

    private static PanelBoxes panel(Box frame, boolean large) {
        int jack = large ? LARGE_JACK : SMALL_JACK;
        int centerX = frame.x() + frame.width() / 2;
        int textWidth = frame.width() - 2;
        List<Box> jacks = new ArrayList<>();
        List<Box> names = new ArrayList<>();
        List<Box> lamps = new ArrayList<>();
        List<Box> taps = new ArrayList<>();
        Box title = new Box(frame.x() + 1, frame.y() + 2, textWidth, TEXT_HEIGHT);
        Box keys = new Box(frame.x() + 1, title.bottom() + 4, textWidth, TEXT_HEIGHT);
        jacks.add(Box.centered(centerX, keys.bottom() + 3, jack, jack));
        names.add(new Box(frame.x() + 1, jacks.get(0).bottom() + 1, textWidth, TEXT_HEIGHT));
        // Les portes ont la prise à gauche et le voyant à droite.
        int gateTop = names.get(0).bottom() + 4;
        jacks.add(new Box(centerX - jack - 1, gateTop, jack, jack));
        lamps.add(new Box(centerX + 1, gateTop, jack, jack));
        names.add(new Box(frame.x() + 1, gateTop + jack + 1, textWidth, TEXT_HEIGHT));
        Box note = new Box(frame.x() + 1, names.get(1).bottom() + 1, textWidth, TEXT_HEIGHT);
        Box bus = new Box(frame.x() + 1, note.bottom() + 6, textWidth, TEXT_HEIGHT);
        int top = bus.bottom() + 3;
        for (int gate = 0; gate < BusTaps.GATES; gate++) {
            jacks.add(new Box(centerX - jack - 1, top, jack, jack));
            lamps.add(new Box(centerX + 1, top, jack, jack));
            names.add(new Box(frame.x() + 1, top + jack + 1, textWidth, TEXT_HEIGHT));
            taps.add(Box.centered(centerX, names.getLast().bottom() + 1, textWidth - 2, TAP_HEIGHT));
            top = taps.getLast().bottom() + 5;
        }
        return new PanelBoxes(frame, title, keys, List.copyOf(jacks), List.copyOf(names), List.copyOf(lamps), note,
                bus, List.copyOf(taps));
    }

    private static OutputBoxes output(Box frame, boolean large) {
        int knob = large ? LARGE_KNOB : SMALL_KNOB;
        int jack = large ? LARGE_JACK : SMALL_JACK;
        int centerX = frame.x() + frame.width() / 2;
        int textWidth = frame.width() - 2;
        Box title = new Box(frame.x() + 1, frame.y() + 2, textWidth, TEXT_HEIGHT);
        Box jackBox = Box.centered(centerX, title.bottom() + 8, jack, jack);
        Box jackLabel = Box.centered(centerX, jackBox.bottom() + 1, textWidth, TEXT_HEIGHT);
        Box volume = Box.centered(centerX, jackLabel.bottom() + 12, knob, knob);
        Box volumeLabel = Box.centered(centerX, volume.bottom() + 1, textWidth, TEXT_HEIGHT);
        Box meter = Box.centered(centerX, volumeLabel.bottom() + 10, METER_WIDTH,
                frame.bottom() - volumeLabel.bottom() - 14);
        return new OutputBoxes(frame, title, jackBox, jackLabel, volume, volumeLabel, meter);
    }

    /**
     * @return ce qu'on peut viser dans cet état du rack, avec sa place, dans l'ordre de lecture. Une entrée branchée
     *         n'a pas de bouton
     */
    public Map<Control, Box> controls(RackState state) {
        Map<Control, Box> controls = new LinkedHashMap<>();
        for (RackSource source : RackSource.values()) {
            controls.put(new Control.Output(source.origin()), panel.jacks().get(source.ordinal()));
        }
        for (int gate = 0; gate < BusTaps.GATES; gate++) {
            controls.put(new Control.GateTap(gate), panel.gateTaps().get(gate));
        }
        for (int slot = 0; slot < modules.size(); slot++) {
            ModuleBoxes module = modules.get(slot);
            if (module.outJack().isEmpty()) {
                continue;
            }
            controls.put(new Control.Name(slot), module.name());
            for (int pot = 0; pot < module.pots().size(); pot++) {
                controls.put(new Control.Pot(slot, pot), module.pots().get(pot));
            }
            for (InputBoxes input : module.inputs()) {
                if (input.knob().isPresent() && state.settings().source(slot, input.signal()).isEmpty()) {
                    controls.put(new Control.Level(slot, input.signal()), input.knob().get());
                }
                controls.put(new Control.Input(slot, input.signal()), input.jack());
            }
            if (module.tap().isPresent()) {
                controls.put(new Control.ConverterTap(slot), module.tap().get());
            }
            controls.put(new Control.Output(slot), module.outJack().get());
        }
        controls.put(new Control.Speaker(), output.jack());
        controls.put(new Control.Volume(), output.volume());
        return controls;
    }

    /** Marge autour d'une cible : une prise de 10 pixels reste facile à viser. */
    private static final int HIT_MARGIN = 2;

    /** @return ce qui est sous la souris ; entre deux cibles voisines, la plus proche */
    public static Optional<Control> hit(Map<Control, Box> controls, double x, double y) {
        return controls.entrySet().stream()
                .filter(entry -> (entry.getKey() instanceof Control.Name ? entry.getValue()
                        : entry.getValue().inflated(HIT_MARGIN)).contains(x, y))
                .min((a, b) -> Double.compare(distance(a.getValue(), x, y), distance(b.getValue(), x, y)))
                .map(Map.Entry::getKey);
    }

    private static double distance(Box box, double x, double y) {
        return Math.hypot(box.centerX() - x, box.centerY() - y);
    }
}
