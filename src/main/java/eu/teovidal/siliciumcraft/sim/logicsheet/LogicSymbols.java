package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.sheet.Stroke.line;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;

/**
 * Broches et dessin des éléments logiques. Les portes ont la forme américaine, celle de Quartus et
 * de Logisim. Les entrées sont à gauche et les sorties à droite.
 */
public final class LogicSymbols {

    /** Abscisse des broches d'une porte ou d'une puce, en pas de grille. */
    private static final int PIN_X = 3;
    /** Écart entre deux broches d'un même côté. */
    private static final int PIN_PITCH = 2;
    private static final int CURVE_SIDES = 10;
    /** Abscisse des broches des tranches d'un éclateur. */
    private static final int SLICE_X = 5;
    /** Place d'une lettre dans un fanion d'étiquette, en pas de grille. */
    private static final double LABEL_LETTER = 0.55;

    private LogicSymbols() {
    }

    /**
     * Broches d'un élément. Les entrées viennent d'abord, puis la ou les sorties ; pour un
     * éclateur : le bus, puis le fil de chaque bit.
     *
     * @return une liste vide si l'élément désigne une porte ou un sous-circuit absent du plan
     */
    public static List<LogicPin> pins(LogicElement element, LogicDesign design) {
        List<LogicPin> pins = basePins(element, design);
        Repeat repeat = element.repeat();
        if (repeat.copies() == 1) {
            return pins;
        }
        List<LogicPin> wide = new ArrayList<>(pins.size());
        for (int i = 0; i < pins.size(); i++) {
            LogicPin pin = pins.get(i);
            wide.add(isCommon(repeat, pin, i) ? pin
                    : new LogicPin(pin.name(), pin.position(), pin.width() * repeat.copies()));
        }
        return wide;
    }

    /** @return les broches d'une seule copie */
    public static List<LogicPin> basePins(LogicElement element, LogicDesign design) {
        return switch (element) {
            case LogicElement.Gate gate -> design.gateModel(gate.modelId())
                    .map(LogicSymbols::gatePins).orElse(List.of());
            case LogicElement.Input input -> List.of(new LogicPin("", 0, 0, input.width()));
            case LogicElement.Output output -> List.of(new LogicPin("", 0, 0, output.width()));
            case LogicElement.Constant constant -> List.of(new LogicPin("", 0, 0, constant.width()));
            case LogicElement.Clock clock -> List.of(new LogicPin("", 0, 0, 1));
            case LogicElement.Splitter splitter -> splitterPins(splitter.width());
            case LogicElement.Slicer slicer -> slicerPins(slicer);
            case LogicElement.Label label -> List.of(new LogicPin("", 0, 0, label.width()));
            case LogicElement.Chip chip -> design.chip(chip.sheetName())
                    .map(LogicSymbols::chipPins).orElse(List.of());
        };
    }

    /** @return le nom qui désigne la broche n° {@code index} dans {@link Repeat#common} */
    public static String pinKey(LogicPin pin, int index) {
        return pin.name().isEmpty() ? Integer.toString(index + 1) : pin.name();
    }

    /** @return {@code true} si la broche est une entrée marquée commune à toutes les copies */
    public static boolean isCommon(Repeat repeat, LogicPin pin, int index) {
        return isInput(pin) && repeat.common().contains(pinKey(pin, index));
    }

    /** Sur une porte ou un sous-circuit, les entrées sont à gauche. */
    public static boolean isInput(LogicPin pin) {
        return pin.position().x() < 0;
    }

    private static List<LogicPin> gatePins(GateModel model) {
        List<String> names = switch (model.type()) {
            case SR_LATCH -> List.of("S", "R");
            case D_LATCH -> List.of("D", "E");
            case D_FLIP_FLOP -> List.of("D", "CLK");
            case TRI_STATE -> List.of("", "E");
            default -> List.of("", "", "", "");
        };
        List<LogicPin> pins = new ArrayList<>();
        for (int i = 0; i < model.inputCount(); i++) {
            pins.add(new LogicPin(names.get(i), -PIN_X, pinY(i, model.inputCount()), 1));
        }
        pins.add(new LogicPin(model.type().isMemory() ? "Q" : "", PIN_X, 0, 1));
        return pins;
    }

    private static List<LogicPin> splitterPins(int width) {
        List<LogicPin> pins = new ArrayList<>();
        pins.add(new LogicPin("", 0, 0, width));
        for (int bit = 0; bit < width; bit++) {
            pins.add(new LogicPin(Integer.toString(bit), 2, bit, 1));
        }
        return pins;
    }

    /** Le bus à l'origine, puis une broche par tranche, assez espacées pour écrire leurs bits. */
    private static List<LogicPin> slicerPins(LogicElement.Slicer slicer) {
        List<LogicPin> pins = new ArrayList<>();
        pins.add(new LogicPin("", 0, 0, slicer.width()));
        for (int i = 0; i < slicer.slices().size(); i++) {
            Slice slice = slicer.slices().get(i);
            pins.add(new LogicPin(slice.text(), SLICE_X, PIN_PITCH * i, slice.pinWidth()));
        }
        return pins;
    }

    private static List<Stroke> slicerSymbol(LogicElement.Slicer slicer) {
        List<Stroke> strokes = new ArrayList<>();
        strokes.add(line(0, 0, 1, 0));
        strokes.add(line(1, -0.4, 1, PIN_PITCH * (slicer.slices().size() - 1) + 0.4));
        for (int i = 0; i < slicer.slices().size(); i++) {
            double y = PIN_PITCH * i;
            strokes.add(line(1, y, SLICE_X, y));
            strokes.add(new Stroke.Text((1 + SLICE_X) / 2.0, y - 0.6, slicer.slices().get(i).text()));
        }
        return strokes;
    }

    private static List<LogicPin> chipPins(LogicSheet sheet) {
        List<LogicPin> pins = new ArrayList<>();
        addPorts(pins, sheet.inputs(), -PIN_X);
        addPorts(pins, sheet.outputs(), PIN_X);
        return pins;
    }

    private static void addPorts(List<LogicPin> pins, List<LogicPart> ports, int x) {
        for (int i = 0; i < ports.size(); i++) {
            int width = switch (ports.get(i).element()) {
                case LogicElement.Input input -> input.width();
                case LogicElement.Output output -> output.width();
                default -> throw new IllegalStateException("Pas un port : " + ports.get(i));
            };
            pins.add(new LogicPin(ports.get(i).ref(), x, PIN_PITCH * i, width));
        }
    }

    /** Broches centrées sur l'axe : 0 ; −1 et 1 ; −2, 0 et 2 ; −3, −1, 1 et 3. */
    private static int pinY(int index, int count) {
        return PIN_PITCH * index - (count - 1);
    }

    // ---- Dessin --------------------------------------------------------------------

    /** @return les traits du symbole ; un élément inconnu est un carré barré d'un « ? » */
    public static List<Stroke> symbol(LogicPart part, LogicDesign design) {
        return switch (part.element()) {
            case LogicElement.Gate gate -> design.gateModel(gate.modelId())
                    .map(model -> gateSymbol(model, gate.repeat().copies())).orElseGet(LogicSymbols::unknown);
            case LogicElement.Input input -> List.of(
                    line(0, 0, -0.6, -0.6, -2.4, -0.6, -2.4, 0.6, -0.6, 0.6, 0, 0),
                    new Stroke.Text(-1.4, 0, part.ref()));
            case LogicElement.Output output -> List.of(
                    line(0, 0, 0.6, -0.6, 2.4, -0.6, 2.4, 0.6, 0.6, 0.6, 0, 0),
                    new Stroke.Text(1.4, 0, part.ref()));
            case LogicElement.Constant constant -> List.of(
                    line(0, 0, -0.4, 0), box(-2.4, -0.6, -0.4, 0.6),
                    new Stroke.Text(-1.4, 0, Integer.toUnsignedString(constant.value())));
            // Quartz : la lame entre ses deux électrodes.
            case LogicElement.Clock clock when clock.quartz() -> List.of(
                    line(0, 0, -0.4, 0), box(-2.4, -0.8, -0.4, 0.8), box(-1.6, -0.5, -1.2, 0.5),
                    line(-1.95, -0.35, -1.95, 0.35), line(-0.85, -0.35, -0.85, 0.35));
            case LogicElement.Clock clock -> List.of(
                    line(0, 0, -0.4, 0), box(-2.4, -0.8, -0.4, 0.8),
                    line(-2.1, 0.4, -1.75, 0.4, -1.75, -0.4, -1.05, -0.4, -1.05, 0.4, -0.7, 0.4));
            case LogicElement.Splitter splitter -> splitterSymbol(splitter.width());
            case LogicElement.Slicer slicer -> slicerSymbol(slicer);
            case LogicElement.Label label -> labelSymbol(label);
            case LogicElement.Chip chip -> design.chip(chip.sheetName())
                    .map(sheet -> chipSymbol(sheet, chip.repeat().copies())).orElseGet(LogicSymbols::unknown);
        };
    }

    /** Fanion portant le nom du net, et sa largeur pour un bus : « addr/5 ». */
    private static List<Stroke> labelSymbol(LogicElement.Label label) {
        String text = label.width() == 1 ? label.name() : label.name() + "/" + label.width();
        double right = 1.4 + LABEL_LETTER * text.length();
        return List.of(line(0, 0, 0.6, -0.7, right, -0.7, right, 0.7, 0.6, 0.7, 0, 0),
                new Stroke.Text((0.6 + right) / 2, 0, text));
    }

    private static List<Stroke> unknown() {
        return List.of(box(-1.5, -1.5, 1.5, 1.5), new Stroke.Text(0, 0, "?"));
    }

    private static Stroke box(double left, double top, double right, double bottom) {
        return line(left, top, right, top, right, bottom, left, bottom, left, top);
    }

    private static List<Stroke> gateSymbol(GateModel model, int copies) {
        GateType type = model.type();
        int inputs = model.inputCount();
        double half = Math.max(1.5, inputs); // demi-hauteur du corps
        List<Stroke> strokes = new ArrayList<>();
        double bodyLeft = -2;
        double bodyRight = 1.6;
        switch (type) {
            case BUFFER, NOT, TRI_STATE -> strokes.add(line(-2, -1.5, 1.6, 0, -2, 1.5, -2, -1.5));
            case AND, NAND -> strokes.add(andBody(half));
            case OR, NOR, XOR, XNOR -> {
                strokes.add(orBody(half));
                if (type == GateType.XOR || type == GateType.XNOR) {
                    strokes.add(orBack(-2.5, half));
                }
                bodyLeft = -1.6; // le dos est creux : les broches vont un peu plus loin
            }
            case SR_LATCH, D_LATCH, D_FLIP_FLOP -> {
                half = 2;
                strokes.add(box(-2, -half, 1.6, half));
                strokes.add(new Stroke.Text(1, 0, "Q"));
            }
        }

        boolean inverted = switch (type) {
            case NOT, NAND, NOR, XNOR -> true;
            default -> false;
        };
        if (inverted) {
            strokes.add(new Stroke.Circle(bodyRight + 0.3, 0, 0.3));
            bodyRight += 0.6;
        }
        strokes.add(line(bodyRight, 0, PIN_X, 0));
        List<LogicPin> pins = gatePins(model);
        for (int i = 0; i < inputs; i++) {
            LogicPin pin = pins.get(i);
            double y = pin.position().y();
            if (type == GateType.TRI_STATE) { // triangle : ses bords sont obliques
                bodyLeft = -2;
            }
            strokes.add(line(-PIN_X, y, bodyLeft, y));
            if (type == GateType.D_FLIP_FLOP && i == 1) {
                strokes.add(line(-2, y - 0.4, -1.4, y, -2, y + 0.4)); // front montant
            } else if (type.isMemory()) {
                strokes.add(new Stroke.Text(-1.4, y, pin.name()));
            }
        }
        if (copies > 1) {
            strokes.add(new Stroke.Text(0, half + 0.8, "×" + copies));
        }
        return strokes;
    }

    /** Corps en D : côté gauche droit, côté droit arrondi. */
    private static Stroke andBody(double half) {
        List<Stroke.Vertex> vertices = new ArrayList<>();
        vertices.add(new Stroke.Vertex(-2, -half));
        for (int i = 0; i <= CURVE_SIDES; i++) {
            double angle = Math.PI * i / CURVE_SIDES - Math.PI / 2;
            vertices.add(new Stroke.Vertex(0.1 + 1.5 * Math.cos(angle), half * Math.sin(angle)));
        }
        vertices.add(new Stroke.Vertex(-2, half));
        vertices.add(new Stroke.Vertex(-2, -half));
        return new Stroke.Polyline(vertices);
    }

    /** Corps en ogive : deux courbes qui se rejoignent à droite, et un dos creux. */
    private static Stroke orBody(double half) {
        List<Stroke.Vertex> vertices = new ArrayList<>();
        for (int i = 0; i <= CURVE_SIDES; i++) { // du coin haut gauche à la pointe
            double t = (double) i / CURVE_SIDES;
            vertices.add(new Stroke.Vertex(-2 + 3.6 * t, -half * (1 - t * t)));
        }
        for (int i = CURVE_SIDES - 1; i >= 0; i--) { // de la pointe au coin bas gauche
            double t = (double) i / CURVE_SIDES;
            vertices.add(new Stroke.Vertex(-2 + 3.6 * t, half * (1 - t * t)));
        }
        List<Stroke.Vertex> back = ((Stroke.Polyline) orBack(-2, half)).vertices();
        vertices.addAll(back.subList(1, back.size()));
        return new Stroke.Polyline(vertices);
    }

    /** Dos creux d'une porte OU, de bas en haut. */
    private static Stroke orBack(double x, double half) {
        List<Stroke.Vertex> vertices = new ArrayList<>();
        for (int i = 0; i <= CURVE_SIDES; i++) {
            double t = 2.0 * i / CURVE_SIDES - 1; // de −1 à 1
            vertices.add(new Stroke.Vertex(x + 0.5 * (1 - t * t), -half * t));
        }
        return new Stroke.Polyline(vertices);
    }

    private static List<Stroke> splitterSymbol(int width) {
        List<Stroke> strokes = new ArrayList<>();
        strokes.add(line(0, 0, 1, 0));
        strokes.add(line(1, -0.4, 1, width - 0.6));
        for (int bit = 0; bit < width; bit++) {
            strokes.add(line(1, bit, 2, bit));
        }
        return strokes;
    }

    private static List<Stroke> chipSymbol(LogicSheet sheet, int copies) {
        int rows = Math.max(1, Math.max(sheet.inputs().size(), sheet.outputs().size()));
        double bottom = PIN_PITCH * (rows - 1) + 1;
        List<Stroke> strokes = new ArrayList<>();
        strokes.add(box(-2, -1, 2, bottom));
        strokes.add(new Stroke.Text(0, -1.6, copies > 1 ? sheet.name() + " ×" + copies : sheet.name()));
        for (LogicPin pin : chipPins(sheet)) {
            double side = Math.signum(pin.position().x());
            double y = pin.position().y();
            strokes.add(line(side * PIN_X, y, side * 2, y));
            strokes.add(new Stroke.Text(side * 1.2, y, pin.name()));
        }
        return strokes;
    }
}
