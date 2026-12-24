package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Aide de placement : on pose des pièces et on dit quelles broches se relient ; {@link #build} les range en
 * colonnes et tire de vrais fils sur la grille, comme le ferait un joueur (aucune étiquette, aucun fil
 * magique). Le résultat est contrôlé : chaque équipotentielle du dessin correspond exactement à un signal.
 */
final class SheetBuilder {

    /** Signal à relier : toutes les broches qui le portent finissent sur la même équipotentielle. */
    static final class Signal {
        private final int width;
        private Signal alias;
        /** Relié par des étiquettes de ce nom plutôt que par des fils ; vide sinon. */
        private String label = "";

        private Signal(int width) {
            this.width = width;
        }

        int width() {
            return width;
        }

        private Signal root() {
            return alias == null ? this : alias.root();
        }
    }

    /** Pièce à poser : colonne voulue et un signal par broche. */
    private record Item(LogicElement element, Orientation orientation, String ref, int column,
                        List<LogicPin> pins, List<Signal> signals) {
    }

    /** Première ligne et abscisses des colonnes extrêmes, en pas de grille. */
    private static final int TOP = -508;
    private static final int LEFT = -440;
    private static final int RIGHT = 440;

    private final String name;
    private final LogicDesign library;
    private final List<Item> items = new ArrayList<>();
    private final Map<String, Integer> numbers = new HashMap<>();
    private int column;

    SheetBuilder(String name, List<LogicSheet> chips, List<GateModel> models) {
        this.name = name;
        this.library = LogicDesign.EMPTY.withChips(chips).withGateModels(models);
    }

    /** Les pièces suivantes vont dans une nouvelle colonne, à droite. */
    void column() {
        column++;
    }

    private String ref(String prefix) {
        return prefix + numbers.merge(prefix, 1, Integer::sum);
    }

    private void add(LogicElement element, Orientation orientation, String ref, List<Signal> signals) {
        List<LogicPin> pins = LogicSymbols.pins(element, library);
        if (pins.size() != signals.size()) {
            throw new IllegalArgumentException(name + "/" + ref + " : " + pins.size() + " broches");
        }
        for (int i = 0; i < pins.size(); i++) {
            if (pins.get(i).width() != signals.get(i).width()) {
                throw new IllegalArgumentException(name + "/" + ref + " : largeur de la broche " + i);
            }
        }
        items.add(new Item(element, orientation, ref, column, pins, signals));
    }

    Signal in(String port, int width) {
        Signal signal = new Signal(width);
        add(new LogicElement.Input(width), Orientation.R0, port, List.of(signal));
        return signal;
    }

    void out(String port, Signal signal) {
        add(new LogicElement.Output(signal.width()), Orientation.R0, port, List.of(signal));
    }

    Signal constant(int width, int value) {
        Signal signal = new Signal(width);
        add(new LogicElement.Constant(width, value), Orientation.R0, ref("K"), List.of(signal));
        return signal;
    }

    /** Signal dont la source sera dite plus tard par {@link #drive} : une rétroaction par bascule. */
    Signal later(int width) {
        return new Signal(width);
    }

    void drive(Signal later, Signal source) {
        if (later.width != source.width) {
            throw new IllegalArgumentException("Largeurs différentes");
        }
        later.root().alias = source.root();
    }

    Signal gate(GateModel model, Signal... inputs) {
        Signal output = new Signal(1);
        List<Signal> signals = new ArrayList<>(List.of(inputs));
        signals.add(output);
        add(new LogicElement.Gate(model.id()), Orientation.R0, ref("U"), signals);
        return output;
    }

    /** Pose une puce. {@code inputs} : paires « nom de port, signal ». @return les sorties, par nom */
    Map<String, Signal> chip(String chip, Object... inputs) {
        return chips(chip, Repeat.ONCE, inputs);
    }

    /** Puce répétée. @return les sorties, par nom */
    Map<String, Signal> chips(String chip, Repeat repeat, Object... inputs) {
        Map<String, Signal> given = new HashMap<>();
        for (int i = 0; i < inputs.length; i += 2) {
            given.put((String) inputs[i], (Signal) inputs[i + 1]);
        }
        LogicElement element = new LogicElement.Chip(chip, repeat);
        List<Signal> signals = new ArrayList<>();
        Map<String, Signal> outputs = new LinkedHashMap<>();
        for (LogicPin pin : LogicSymbols.pins(element, library)) {
            Signal signal = given.remove(pin.name());
            if (pin.position().x() > 0) {
                signal = new Signal(pin.width());
                outputs.put(pin.name(), signal);
            } else if (signal == null) {
                throw new IllegalArgumentException(name + " : " + chip + "." + pin.name() + " en l'air");
            }
            signals.add(signal);
        }
        if (!given.isEmpty()) {
            throw new IllegalArgumentException(name + " : " + chip + " n'a pas " + given.keySet());
        }
        add(element, Orientation.R0, ref("IC"), signals);
        return outputs;
    }

    /** Porte répétée ; {@code common} : entrées (numérotées dès 1) partagées par toutes les copies. */
    Signal gates(GateModel model, int copies, List<String> common, Signal... inputs) {
        Signal output = new Signal(copies);
        List<Signal> signals = new ArrayList<>(List.of(inputs));
        signals.add(output);
        add(new LogicElement.Gate(model.id(), new Repeat(copies, common)), Orientation.R0, ref("U"), signals);
        return output;
    }

    /** Éclateur à tranches : une sortie par tranche du bus. */
    Signal[] slice(Signal bus, String text) {
        List<Slice> slices = Slice.parse(text, bus.width()).slices();
        Signal[] result = new Signal[slices.size()];
        List<Signal> signals = new ArrayList<>(List.of(bus));
        for (int i = 0; i < result.length; i++) {
            result[i] = new Signal(slices.get(i).pinWidth());
            signals.add(result[i]);
        }
        add(new LogicElement.Slicer(bus.width(), slices), Orientation.R0, ref("SP"), signals);
        return result;
    }

    /** Le même en miroir : assemble un bus, une entrée par tranche. */
    Signal assemble(int width, String text, Signal... pieces) {
        Signal bus = new Signal(width);
        List<Signal> signals = new ArrayList<>(List.of(bus));
        signals.addAll(List.of(pieces));
        add(new LogicElement.Slicer(width, Slice.parse(text, width).slices()), Orientation.M0, ref("SP"), signals);
        return bus;
    }

    /** Ce signal sera porté par des étiquettes, posées sur chacune de ses broches. */
    void label(Signal signal, String net) {
        signal.root().label = net;
    }

    /** Éclateur : bus vers fils, bit 0 en premier. */
    Signal[] split(Signal bus) {
        Signal[] bits = new Signal[bus.width()];
        List<Signal> signals = new ArrayList<>(List.of(bus));
        for (int i = 0; i < bits.length; i++) {
            bits[i] = new Signal(1);
            signals.add(bits[i]);
        }
        add(new LogicElement.Splitter(bits.length), Orientation.R0, ref("SP"), signals);
        return bits;
    }

    /** Regroupeur (éclateur en miroir) : fils vers bus. */
    Signal join(Signal... bits) {
        Signal bus = new Signal(bits.length);
        List<Signal> signals = new ArrayList<>(List.of(bus));
        signals.addAll(List.of(bits));
        add(new LogicElement.Splitter(bits.length), Orientation.M0, ref("SP"), signals);
        return bus;
    }

    // ---- Placement et routage -------------------------------------------------------

    LogicSheet build() {
        // 1. Chaque colonne est empilée de haut en bas, avec une ligne libre entre deux pièces.
        List<LogicPart> parts = new ArrayList<>();
        Map<Signal, List<GridPoint>> nets = new LinkedHashMap<>();
        int columns = column + 1;
        int[] nextRow = new int[columns];
        for (int c = 0; c < columns; c++) {
            nextRow[c] = TOP + c % 3; // décalage : moins de broches de deux colonnes sur la même ligne
        }
        for (Item item : items) {
            int low = 0;
            int high = 0;
            for (LogicPin pin : item.pins()) {
                GridPoint at = item.orientation().apply(pin.position());
                low = Math.min(low, at.y());
                high = Math.max(high, at.y());
            }
            int x = columns == 1 ? 0 : LEFT + (RIGHT - LEFT) * item.column() / (columns - 1);
            LogicPart part = new LogicPart(item.element(), x, nextRow[item.column()] - low, item.orientation(),
                    item.ref());
            nextRow[item.column()] += high - low + 2;
            if (nextRow[item.column()] > LogicLimits.MAX_COORDINATE) {
                throw new IllegalStateException(name + " : colonne " + item.column() + " trop haute");
            }
            parts.add(part);
            for (int i = 0; i < item.pins().size(); i++) {
                nets.computeIfAbsent(item.signals().get(i).root(), s -> new ArrayList<>())
                        .add(part.positionOf(item.pins().get(i)));
            }
        }

        // 2. Les liaisons courtes d'abord. Si l'une se trouve enfermée, on efface tout et on la tire en premier,
        // comme un joueur qui reprend son dessin.
        List<List<GridPoint>> order = new ArrayList<>(nets.entrySet().stream()
                .filter(net -> net.getValue().size() > 1 && net.getKey().label.isEmpty()).map(Map.Entry::getValue)
                .sorted(Comparator.comparingInt(SheetBuilder::span)).toList());
        List<WireSegment> wires = new ArrayList<>();
        for (int attempt = 1; ; attempt++) {
            Router router = new Router(name);
            nets.values().forEach(pins -> pins.forEach(router::addPin));
            wires.clear();
            List<GridPoint> current = null;
            try {
                for (List<GridPoint> pins : order) {
                    current = pins;
                    wires.addAll(router.route(pins));
                }
                break;
            } catch (IllegalStateException enclosed) {
                if (attempt == 30) {
                    throw enclosed;
                }
                order.remove(current);
                order.addFirst(current);
            }
        }

        nets.forEach((signal, pins) -> {
            if (!signal.label.isEmpty()) {
                pins.forEach(pin -> parts.add(new LogicPart(new LogicElement.Label(signal.label, signal.width()),
                        pin.x(), pin.y(), Orientation.R0, ref("L"))));
            }
        });
        check(nets, wires);
        return new LogicSheet(name, parts, wires);
    }

    private static int span(List<GridPoint> pins) {
        return pins.stream().mapToInt(p -> p.x() + p.y()).max().orElse(0)
                - pins.stream().mapToInt(p -> p.x() + p.y()).min().orElse(0);
    }

    /** Relit le dessin comme le jeu : une équipotentielle par signal, et pas de court-circuit. */
    private void check(Map<Signal, List<GridPoint>> nets, List<WireSegment> wires) {
        NetMap map = NetMap.of(nets.values().stream().flatMap(List::stream).toList(), wires,
                nets.entrySet().stream().filter(net -> !net.getKey().label.isEmpty()).map(Map.Entry::getValue)
                        .toList());
        Map<Integer, Signal> owner = new HashMap<>();
        nets.forEach((signal, pins) -> {
            int net = map.netAt(pins.getFirst()).orElseThrow();
            if (owner.put(net, signal) != null
                    || pins.stream().anyMatch(pin -> map.netAt(pin).orElseThrow() != net)) {
                throw new IllegalStateException(name + " : dessin faux autour de " + pins);
            }
        });
    }
}
