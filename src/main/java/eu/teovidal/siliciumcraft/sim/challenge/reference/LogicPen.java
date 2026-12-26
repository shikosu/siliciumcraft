package eu.teovidal.siliciumcraft.sim.challenge.reference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Dessine une feuille logique par le code. Les pièces sont empilées en colonnes et aucune n'a de fil : chaque
 * broche porte l'étiquette de son net, comme sur un schéma KiCad tout en « labels ».
 */
public final class LogicPen {

    private static final int COLUMN_WIDTH = 24;
    /** Lignes libres entre deux pièces : deux broches ne se touchent jamais. */
    private static final int GAP = 4;

    /** Un net : son étiquette et sa largeur en bits. */
    public record Net(String label, int width) {
    }

    private LogicDesign library;
    private final List<LogicPart> parts = new ArrayList<>();
    private int nets;
    private int column = -LogicLimits.MAX_COORDINATE + COLUMN_WIDTH;
    private int row = -LogicLimits.MAX_COORDINATE + COLUMN_WIDTH;

    /** @param chips feuilles utilisables comme sous-circuits */
    public LogicPen(LogicSheet... chips) {
        library = LogicDesign.EMPTY.withChips(List.of(chips)).withGateModels(ReferenceGates.ALL);
    }

    /** Permet aussi cette porte, en plus de celles de {@link ReferenceGates}. */
    public LogicPen with(GateModel model) {
        List<GateModel> models = new ArrayList<>(library.gateModels());
        models.add(model);
        library = library.withGateModels(models);
        return this;
    }

    public Net net(int width) {
        return new Net("n" + nets++, width);
    }

    public Net[] bits(int count) {
        Net[] bits = new Net[count];
        for (int i = 0; i < count; i++) {
            bits[i] = net(1);
        }
        return bits;
    }

    public Net in(String name) {
        return place(new LogicElement.Input(1), name, net(1));
    }

    /** @return les fils d'un bus d'entrée, bit de poids faible d'abord */
    public Net[] in(String name, int width) {
        Net bus = place(new LogicElement.Input(width), name, net(width));
        Net[] bits = bits(width);
        wire(bus, bits);
        return bits;
    }

    /** Horloge d'essai : dans l'éditeur elle bat, au banc c'est l'entrée du même nom. */
    public Net clock(String name, long halfPeriodPs) {
        return place(new LogicElement.Clock(halfPeriodPs), name, net(1));
    }

    public void out(String name, Net... bits) {
        if (bits.length == 1) {
            place(new LogicElement.Output(1), name, bits[0]);
            return;
        }
        Net bus = net(bits.length);
        wire(bus, bits);
        place(new LogicElement.Output(bits.length), name, bus);
    }

    private void wire(Net bus, Net[] bits) {
        List<Net> pins = new ArrayList<>(List.of(bus));
        pins.addAll(List.of(bits));
        put(new LogicElement.Splitter(bits.length), "SP" + parts.size(), pins);
    }

    private Net place(LogicElement element, String ref, Net net) {
        put(element, ref, List.of(net));
        return net;
    }

    public Net constant(int value) {
        return place(new LogicElement.Constant(1, value), "K" + parts.size(), net(1));
    }

    // ---- Portes ------------------------------------------------------------------------

    public Net gate(GateModel model, Net... inputs) {
        Net output = net(1);
        drive(output, model, inputs);
        return output;
    }

    /** Porte dont la sortie est un net déjà cité : une rétroaction par bascule. */
    public void drive(Net output, GateModel model, Net... inputs) {
        List<Net> pins = new ArrayList<>(List.of(inputs));
        pins.add(output);
        put(new LogicElement.Gate(model.id()), "U" + parts.size(), pins);
    }

    public Net not(Net a) {
        return gate(ReferenceGates.NOT, a);
    }

    public Net nand(Net a, Net b) {
        return gate(ReferenceGates.NAND, a, b);
    }

    public Net and(Net a, Net b) {
        return gate(ReferenceGates.AND, a, b);
    }

    public Net or(Net a, Net b) {
        return gate(ReferenceGates.OR, a, b);
    }

    public Net xor(Net a, Net b) {
        return gate(ReferenceGates.XOR, a, b);
    }

    /** ET de plusieurs signaux, en arbre. */
    public Net all(Net... signals) {
        return tree(ReferenceGates.AND, signals);
    }

    /** OU de plusieurs signaux, en arbre. */
    public Net any(Net... signals) {
        return tree(ReferenceGates.OR, signals);
    }

    private Net tree(GateModel model, Net[] signals) {
        List<Net> level = List.of(signals);
        while (level.size() > 1) {
            List<Net> next = new ArrayList<>();
            for (int i = 0; i + 1 < level.size(); i += 2) {
                next.add(gate(model, level.get(i), level.get(i + 1)));
            }
            if (level.size() % 2 == 1) {
                next.add(level.getLast());
            }
            level = next;
        }
        return level.getFirst();
    }

    /** Multiplexeur : {@code low} si {@code select} vaut 0, {@code high} sinon. Trois NAND et un inverseur. */
    public Net mux(Net select, Net low, Net high) {
        return nand(nand(low, not(select)), nand(high, select));
    }

    public void flipFlop(Net q, Net d, Net clock) {
        drive(q, ReferenceGates.D_FLIP_FLOP, d, clock);
    }

    /**
     * Pose un sous-circuit.
     *
     * @param given un net par entrée, dans l'ordre de ses broches
     * @return ses sorties, par nom
     */
    public Map<String, Net> chip(String name, Net... given) {
        LogicElement element = new LogicElement.Chip(name);
        List<Net> pins = new ArrayList<>(List.of(given));
        Map<String, Net> outputs = new HashMap<>();
        for (LogicPin pin : LogicSymbols.pins(element, library)) {
            if (!LogicSymbols.isInput(pin)) {
                Net output = net(pin.width());
                outputs.put(pin.name(), output);
                pins.add(output);
            }
        }
        put(element, "IC" + parts.size(), pins);
        return outputs;
    }

    // ---- Placement ------------------------------------------------------------------------

    private void put(LogicElement element, String ref, List<Net> nets) {
        List<LogicPin> pins = LogicSymbols.pins(element, library);
        if (pins.size() != nets.size()) {
            throw new IllegalArgumentException(ref + " : " + nets.size() + " nets pour " + pins.size() + " broches");
        }
        int top = pins.stream().mapToInt(pin -> pin.position().y()).min().orElse(0);
        int bottom = pins.stream().mapToInt(pin -> pin.position().y()).max().orElse(0);
        if (row + bottom - top + GAP > LogicLimits.MAX_COORDINATE) {
            row = -LogicLimits.MAX_COORDINATE + COLUMN_WIDTH;
            column += COLUMN_WIDTH;
        }
        LogicPart part = new LogicPart(element, column, row - top, Orientation.R0, ref);
        row += bottom - top + GAP;
        parts.add(part);
        for (int i = 0; i < nets.size(); i++) {
            GridPoint at = part.positionOf(pins.get(i));
            parts.add(new LogicPart(new LogicElement.Label(nets.get(i).label(), nets.get(i).width()), at.x(), at.y(),
                    Orientation.R0, "L" + parts.size()));
        }
    }

    public LogicSheet sheet(String name) {
        return new LogicSheet(name, parts, List.of());
    }

    public LogicDesign design(String name) {
        return library.withSheet(sheet(name));
    }
}
