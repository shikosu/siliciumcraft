package eu.teovidal.siliciumcraft.client.rack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Disposition de la façade à l'écran, en pixels d'interface. Deux tailles : serrée (dès 320 × 240) et large
 * (dès 520 × 306 environ). Dans les deux, tous les modules sont visibles à la fois.
 *
 * @param large   vrai pour les grands boutons et les noms de sortes en entier
 * @param title   bandeau du haut
 * @param status  ligne d'état du bas
 * @param modules une case par emplacement, dans l'ordre de {@link RackGeometry}
 * @param output  panneau de sortie, à droite
 */
public record RackLayout(boolean large, Box title, Box status, List<ModuleBoxes> modules, OutputBoxes output) {

    /**
     * Ce qui compte d'un module pour le placer.
     *
     * @param inputs ses entrées, deux au plus
     * @param pots   nombre de potentiomètres en façade
     */
    public record Shape(List<JackSignal> inputs, int pots) {

        public static Shape of(RackModule module) {
            return new Shape(module.inputs(), module.pots().size());
        }
    }

    /** @param knob place du bouton ou du poussoir, pour les signaux qui en ont un */
    public record InputBoxes(JackSignal signal, Optional<Box> knob, Box jack, Box label) {
    }

    /** Un emplacement ; les listes sont vides et les prises absentes s'il est libre. */
    public record ModuleBoxes(Box frame, Box name, Box kind, List<Box> pots, List<Box> potLabels,
                              List<InputBoxes> inputs, Optional<Box> outJack, Optional<Box> outLabel) {
    }

    public record OutputBoxes(Box frame, Box title, Box jack, Box jackLabel, Box volume, Box volumeLabel,
                              Box meter) {
    }

    private static final int MARGIN = 2;
    private static final int GAP = 2;
    private static final int BAR = 12;
    private static final int TEXT_HEIGHT = 8;
    private static final int NAME_HEIGHT = 10;
    private static final int MAX_CELL_WIDTH = 132;
    private static final int MAX_CELL_HEIGHT = 168;
    /** En dessous, la façade est dessinée serrée. */
    private static final int LARGE_CELL_WIDTH = 108;
    private static final int LARGE_CELL_HEIGHT = 140;

    private static final int SMALL_KNOB = 14;
    private static final int LARGE_KNOB = 22;
    private static final int SMALL_JACK = 10;
    private static final int LARGE_JACK = 12;
    private static final int SMALL_OUTPUT_WIDTH = 40;
    private static final int LARGE_OUTPUT_WIDTH = 76;
    private static final int METER_WIDTH = 8;

    public static RackLayout of(int width, int height, List<Optional<Shape>> shapes) {
        int cellHeight = Math.min(MAX_CELL_HEIGHT, (height - 2 * BAR - GAP) / RackGeometry.ROWS);
        boolean large = cellHeight >= LARGE_CELL_HEIGHT
                && cellWidth(width, LARGE_OUTPUT_WIDTH) >= LARGE_CELL_WIDTH;
        int outputWidth = large ? LARGE_OUTPUT_WIDTH : SMALL_OUTPUT_WIDTH;
        int cellWidth = Math.min(MAX_CELL_WIDTH, cellWidth(width, outputWidth));
        int totalWidth = RackGeometry.COLUMNS * (cellWidth + GAP) + outputWidth;
        int rowsHeight = RackGeometry.ROWS * (cellHeight + GAP) - GAP;
        int left = (width - totalWidth) / 2;
        int top = (height - rowsHeight - 2 * BAR) / 2;

        List<ModuleBoxes> modules = new ArrayList<>();
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            Box frame = new Box(left + slot % RackGeometry.COLUMNS * (cellWidth + GAP),
                    top + BAR + slot / RackGeometry.COLUMNS * (cellHeight + GAP), cellWidth, cellHeight);
            modules.add(module(frame, shapes.get(slot), large));
        }
        Box panel = new Box(left + totalWidth - outputWidth, top + BAR, outputWidth, rowsHeight);
        return new RackLayout(large, new Box(left, top, totalWidth, BAR),
                new Box(left, top + BAR + rowsHeight, totalWidth, BAR), List.copyOf(modules), output(panel, large));
    }

    private static int cellWidth(int width, int outputWidth) {
        return (width - 2 * MARGIN - outputWidth - RackGeometry.COLUMNS * GAP) / RackGeometry.COLUMNS;
    }

    private static ModuleBoxes module(Box frame, Optional<Shape> shape, boolean large) {
        Box name = new Box(frame.x() + 1, frame.y() + 1, frame.width() - 2, NAME_HEIGHT);
        Box kind = new Box(frame.x() + 1, name.bottom() + 1, frame.width() - 2, TEXT_HEIGHT);
        if (shape.isEmpty()) {
            return new ModuleBoxes(frame, name, kind, List.of(), List.of(), List.of(), Optional.empty(),
                    Optional.empty());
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
        int jackTop = labelTop - jack;
        List<InputBoxes> inputs = new ArrayList<>();
        int columns = shape.get().inputs().size();
        for (int i = 0; i < columns; i++) {
            JackSignal signal = shape.get().inputs().get(i);
            int column = frame.width() / columns;
            int middle = frame.x() + i * column + column / 2;
            inputs.add(new InputBoxes(signal,
                    RackState.hasKnob(signal) ? Optional.of(Box.centered(middle, jackTop - knob - 2, knob, knob))
                            : Optional.empty(),
                    Box.centered(middle, jackTop, jack, jack),
                    Box.centered(middle, labelTop, column - 2, TEXT_HEIGHT)));
        }
        Box outJack = new Box(frame.right() - jack - 4, outTop, jack, jack);
        Box outLabel = new Box(frame.x() + 3, outTop + (jack - TEXT_HEIGHT) / 2,
                outJack.x() - frame.x() - 6, TEXT_HEIGHT);
        return new ModuleBoxes(frame, name, kind, List.copyOf(pots), List.copyOf(potLabels), List.copyOf(inputs),
                Optional.of(outJack), Optional.of(outLabel));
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
