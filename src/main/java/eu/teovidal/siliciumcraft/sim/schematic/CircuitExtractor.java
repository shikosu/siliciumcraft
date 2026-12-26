package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.analog.Bjt;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Convertit un schéma dessiné en circuit pour le solveur.
 *
 * <pre>
 *   dessin ──► équipotentielles (NetMap) ──► un nœud par équipotentielle utile ──► composants
 * </pre>
 *
 * Le schéma doit avoir passé {@link DesignValidator} : les composants inconnus sont ignorés, mais
 * des valeurs incohérentes lèvent une {@link IllegalArgumentException}.
 */
public final class CircuitExtractor {

    /** En dessous, l'entrée est fixe : ses fronts seraient trop courts pour être calculés. */
    private static final double MIN_CLOCK_PERIOD_S = 1.0e-12;
    /** Durée d'un front du signal carré d'une entrée, en fraction de sa période (sans unité). */
    private static final double CLOCK_EDGE_REL = 1.0e-3;

    /**
     * Charge de départ maximale d'un condensateur, en volts. Un montage à deux moitiés identiques (un
     * multivibrateur, une bascule) resterait sinon en équilibre pour toujours : dans la réalité, ses
     * composants ne sont jamais parfaitement égaux.
     */
    private static final double START_NOISE_V = 1.0e-3;
    /** Suite de fractions bien réparties et toutes différentes : i × nombre d'or, modulo 1. */
    private static final double GOLDEN_RATIO = 0.6180339887498949;

    private final Technology technology;
    private final boolean bench;
    /** Le banc, lui, calcule un circuit exact. */
    private boolean startNoise;
    /** Aperçu : les tubes sont déjà chauds, on n'attend pas 10 s à chaque retouche. */
    private boolean hotTubes;
    /** Composant dont on mesure le courant, et ses nœuds ; {@code null} sinon. */
    private Part metered;
    private List<Node> meteredNodes;
    private final Map<Part, ComponentKind> kindOf = new LinkedHashMap<>();
    private final NetMap nets;
    private final Circuit circuit = new Circuit();
    private final Map<Integer, Node> nodeOfNet = new HashMap<>();
    private final List<Part> origins = new ArrayList<>();
    private final List<Ratings> ratings = new ArrayList<>();

    private CircuitExtractor(SchematicDesign design, boolean bench) {
        this.technology = Technology.of(design);
        this.bench = bench;
        for (Part part : design.parts()) {
            ComponentCatalog.find(part.kind()).ifPresent(kind -> kindOf.put(part, kind));
        }
        this.nets = findNets(design, kindOf, bench);
        kindOf.forEach((part, kind) -> {
            if (kind.role() == Role.GROUND) {
                nodeOfNet.put(netOf(part, kind.pins().getFirst()), Node.GROUND);
            }
        });
    }

    /** Équipotentielles du dessin seul, par exemple pour surligner celle sous la souris. */
    public static NetMap netsOf(SchematicDesign design) {
        return new CircuitExtractor(design, false).nets;
    }

    /** Équipotentielles de la carte qu'on en tire : un ampèremètre y est un simple fil. */
    public static NetMap boardNetsOf(SchematicDesign design) {
        return new CircuitExtractor(design, true).nets;
    }

    /**
     * Circuit pour l'aperçu : VCC, les entrées et les générateurs sont actifs. Chaque grille et
     * chaque base reçoit la même capacité qu'au banc ; sinon, les transistors commuteraient en un
     * temps nul. Les tubes y sont chauds.
     */
    public static ExtractedCircuit forPreview(SchematicDesign design) {
        return forPreview(design, null, 0);
    }

    /**
     * Le même circuit, avec un ampèremètre en série dans une broche. Sa source de 0 V est le dernier composant, et son
     * nœud le dernier nœud : tous les autres gardent leur numéro, et donc l'état que leur donne la simulation. Le
     * courant compté positif <b>entre</b> dans le composant mesuré.
     *
     * @param metered composant mesuré, ou {@code null} pour n'en mesurer aucun
     * @param pin     rang de sa broche
     */
    public static ExtractedCircuit forPreview(SchematicDesign design, Part metered, int pin) {
        CircuitExtractor extractor = new CircuitExtractor(design, false);
        extractor.metered = metered;
        extractor.startNoise = true;
        extractor.hotTubes = true;
        extractor.addParts();
        extractor.addPortSources();
        extractor.addInputCapacitances();
        if (extractor.meteredNodes != null) {
            extractor.insertMeter(pin);
        }
        return new ExtractedCircuit(extractor.circuit, extractor.nets, extractor.nodeOfNet,
                extractor.origins, extractor.ratings);
    }

    /**
     * Circuit pour le banc d'invention, qui fournit lui-même l'alimentation et les signaux.
     *
     * @throws ErcException si les broches ne conviennent pas (absentes, reliées entre elles…), ou si
     *                      le schéma est à relais ou à tubes
     */
    public static GateUnderTest forBench(SchematicDesign design) {
        requireTransistors(design);
        return new CircuitExtractor(design, true).toGate();
    }

    /**
     * Circuit d'une carte posée dans le monde. Les générateurs de l'éditeur n'existent pas, et les
     * ampèremètres sont de simples fils, comme au banc.
     *
     * @throws ErcException si la masse manque, si VCC y est relié, si le circuit est trop grand, ou
     *                      s'il a un tube sans être à tubes, ou VEE sans être audio
     */
    public static BoardCircuit forBoard(SchematicDesign design) {
        ErcChecker.missingHeater(design).or(() -> ErcChecker.missingNegativeRail(design)).ifPresent(issue -> {
            throw new ErcException(issue);
        });
        List<Part> relays = design.parts().stream().filter(part -> part.kind().equals("relay")).toList();
        if (relays.size() > SchematicLimits.MAX_BOARD_RELAYS) {
            Part extra = relays.get(SchematicLimits.MAX_BOARD_RELAYS);
            throw new ErcException(new ErcIssue(Code.TOO_LARGE, new GridPoint(extra.x(), extra.y()),
                    relays.size() + " > " + SchematicLimits.MAX_BOARD_RELAYS));
        }
        return new CircuitExtractor(design, true).toBoard();
    }

    /** Un relais, un tube, ou une technologie sans portes : le banc n'en tire rien. */
    private static void requireTransistors(SchematicDesign design) {
        design.parts().stream().filter(part -> SensorParts.isSensor(part.kind())).findFirst().ifPresent(sensor -> {
            throw new ErcException(new ErcIssue(Code.SENSOR_ON_BENCH, new GridPoint(sensor.x(), sensor.y()),
                    sensor.ref()));
        });
        Optional<Part> other = design.parts().stream()
                .filter(part -> part.kind().equals("relay") || ComponentCatalog.isTube(part.kind()))
                .findFirst();
        if (other.isEmpty() && Technology.of(design).gates().isPresent()) {
            return;
        }
        throw new ErcException(new ErcIssue(Code.TRANSISTORS_REQUIRED,
                other.map(part -> new GridPoint(part.x(), part.y())).orElse(new GridPoint(0, 0)),
                other.map(Part::ref).orElse("")));
    }

    // ---- Équipotentielles ----------------------------------------------------

    private static NetMap findNets(SchematicDesign design, Map<Part, ComponentKind> kindOf,
                                   boolean bench) {
        List<GridPoint> pins = new ArrayList<>();
        Map<String, List<GridPoint>> labels = new HashMap<>();
        kindOf.forEach((part, kind) -> {
            List<GridPoint> positions = kind.pins().stream().map(part::positionOf).toList();
            pins.addAll(positions);
            if (kind.role().isLabel()) {
                labels.computeIfAbsent(labelOf(part, kind), name -> new ArrayList<>())
                        .addAll(positions);
            } else if (kind.role() == Role.AMMETER && bench) {
                labels.put("ammeter " + labels.size(), positions); // simple fil
            }
        });
        return NetMap.of(pins, design.wires(), labels.values());
    }

    /** Toutes les masses ne font qu'un nœud, tous les VCC aussi ; les entrées vont par nom. */
    private static String labelOf(Part part, ComponentKind kind) {
        return switch (kind.role()) {
            case GROUND, SUPPLY, SUPPLY_NEGATIVE -> kind.role().name();
            default -> kind.role() + " " + part.ref();
        };
    }

    private int netOf(Part part, Pin pin) {
        return nets.netAt(part.positionOf(pin)).orElseThrow();
    }

    /** Le nœud n'est créé que si un composant s'en sert : un fil isolé n'en a pas besoin. */
    private Node nodeOf(Part part, Pin pin) {
        return nodeOfNet.computeIfAbsent(netOf(part, pin), net -> circuit.addNode());
    }

    // ---- Composants ------------------------------------------------------------

    private void addParts() {
        kindOf.forEach((part, kind) -> {
            boolean present = switch (kind.role()) {
                case CIRCUIT -> true;
                case GENERATOR, AMMETER -> !bench;
                case GROUND, SUPPLY, SUPPLY_NEGATIVE, INPUT, OUTPUT -> false;
            };
            if (present) {
                List<Node> nodes = new ArrayList<>(
                        kind.pins().stream().map(pin -> nodeOf(part, pin)).toList());
                for (int i = 0; i < kind.model().internalNodes(); i++) {
                    nodes.add(circuit.addNode());
                }
                if (part.equals(metered)) {
                    meteredNodes = nodes;
                }
                List<Component> built = kind.model().build(bench ? AudioParts.unplugged(part) : part, nodes);
                for (int i = 0; i < built.size(); i++) {
                    add(built.get(i), part, kind.model().limitsOf(i, part, kind.ratings()));
                }
            }
        });
    }

    private void add(Component component, Part origin, Ratings limits) {
        circuit.add(atStart(component, origins.size()));
        origins.add(origin);
        ratings.add(limits);
    }

    /** @return ce composant dans son état de départ ; {@code index} est son rang dans le circuit */
    private Component atStart(Component component, int index) {
        if (startNoise && component instanceof Capacitor capacitor) {
            double fraction = (index + 1) * GOLDEN_RATIO % 1.0;
            return capacitor.withState(START_NOISE_V * fraction);
        }
        return hotTubes && (component instanceof Triode || component instanceof VacuumDiode)
                ? ((EvolvingComponent) component).withMemory(List.of(1.0)) : component;
    }

    /** Coupe une broche du composant mesuré, déjà en place, et relie les deux bouts par une source de 0 V. */
    private void insertMeter(int pin) {
        int first = origins.indexOf(metered);
        Node inside = circuit.addNode();
        Node outside = meteredNodes.set(pin, inside);
        List<Component> built = kindOf.get(metered).model().build(metered, meteredNodes);
        for (int i = 0; i < built.size(); i++) {
            circuit.replace(first + i, atStart(built.get(i), first + i));
        }
        add(new VoltageSource(outside, inside, 0.0), metered, Ratings.NONE);
    }

    /** Une source par nom de broche, même si la broche est posée plusieurs fois. */
    private void addPortSources() {
        BoardSupply supply = technology.supply();
        Set<String> done = new HashSet<>();
        kindOf.forEach((part, kind) -> {
            boolean negative = kind.role() == Role.SUPPLY_NEGATIVE;
            // Hors d'une carte audio, VEE n'est relié à rien : ErcChecker le signale.
            boolean driven = kind.role() == Role.SUPPLY || kind.role() == Role.INPUT
                    || negative && supply.hasNegativeRail();
            if (driven && done.add(labelOf(part, kind))) {
                Node node = nodeOf(part, kind.pins().getFirst());
                add(kind.role() == Role.INPUT ? new VoltageSource(node, Node.GROUND, inputWaveform(part))
                        : supply.railSource(node, negative, 0.0, supply.nominalV(), 0.0), part, Ratings.NONE);
            }
        });
    }

    /** Une entrée vient d'un bus : sur une carte à tubes, son « 1 » ne vaut que 5 V. */
    private Waveform inputWaveform(Part input) {
        double highV = technology.supply().signalV(technology.supply().nominalV());
        double periodS = input.value(ComponentCatalog.CLOCK_PERIOD);
        if (periodS < MIN_CLOCK_PERIOD_S) {
            boolean high = input.value(ComponentCatalog.LEVEL) >= 0.5;
            return new Waveform.Constant(high ? highV : 0.0);
        }
        double edgeS = periodS * CLOCK_EDGE_REL;
        return new Waveform.Pulse(0.0, highV, periodS / 2.0, edgeS, edgeS,
                periodS / 2.0 - edgeS, periodS);
    }

    private void addInputCapacitances() {
        List<Component> components = circuit.components();
        for (int i = 0; i < components.size(); i++) {
            Node input = switch (components.get(i)) {
                case Mosfet mosfet -> mosfet.gate();
                case Bjt bjt -> bjt.base();
                default -> Node.GROUND;
            };
            if (!input.isGround()) {
                add(new Capacitor(input, Node.GROUND, InventionBench.INPUT_CAPACITANCE_F),
                        origins.get(i), Ratings.NONE);
            }
        }
    }

    // ---- Banc d'invention --------------------------------------------------------

    private GateUnderTest toGate() {
        addParts();
        Map<String, Part> inputs = new TreeMap<>(); // triées : A, B, C…
        Map<String, Part> outputs = new TreeMap<>();
        Map<String, Part> supplies = new TreeMap<>();
        kindOf.forEach((part, kind) -> {
            switch (kind.role()) {
                case INPUT -> inputs.putIfAbsent(part.ref(), part);
                case OUTPUT -> outputs.putIfAbsent(part.ref(), part);
                case SUPPLY -> supplies.putIfAbsent("", part);
                default -> { }
            }
        });
        if (inputs.isEmpty() || inputs.size() > GateUnderTest.MAX_INPUTS || outputs.size() != 1
                || supplies.isEmpty() || !nodeOfNet.containsValue(Node.GROUND)) {
            throw new ErcException(new ErcIssue(Code.BENCH_PINS, new GridPoint(0, 0), ""));
        }

        List<Part> ports = new ArrayList<>(inputs.values());
        ports.addAll(outputs.values());
        ports.addAll(supplies.values());
        List<Node> nodes = new ArrayList<>();
        for (Part port : ports) {
            Node node = nodeOf(port, kindOf.get(port).pins().getFirst());
            if (node.isGround() || nodes.contains(node)) {
                throw new ErcException(new ErcIssue(Code.SHORTED_PORTS,
                        new GridPoint(port.x(), port.y()), port.ref()));
            }
            nodes.add(node);
        }
        if (circuit.nodeCount() > SchematicLimits.MAX_BENCH_NODES) {
            throw new ErcException(new ErcIssue(Code.TOO_LARGE, new GridPoint(0, 0),
                    circuit.nodeCount() + " > " + SchematicLimits.MAX_BENCH_NODES));
        }
        int inputCount = inputs.size();
        return new GateUnderTest(circuit, nodes.subList(0, inputCount), nodes.get(inputCount),
                nodes.get(inputCount + 1), ratings, origins.stream().map(Part::ref).toList());
    }

    // ---- Carte -------------------------------------------------------------------

    private BoardCircuit toBoard() {
        startNoise = true;
        addParts();
        addInputCapacitances();
        if (!nodeOfNet.containsValue(Node.GROUND)) {
            throw new ErcException(new ErcIssue(Code.NO_GROUND, new GridPoint(0, 0), ""));
        }
        Map<String, Node> inputs = new TreeMap<>();
        Map<String, Node> outputs = new TreeMap<>();
        Node[] rails = {null, null}; // VCC, VEE
        kindOf.forEach((part, kind) -> {
            switch (kind.role()) {
                case INPUT -> inputs.put(part.ref(), nodeOf(part, kind.pins().getFirst()));
                case OUTPUT -> outputs.put(part.ref(), nodeOf(part, kind.pins().getFirst()));
                case SUPPLY, SUPPLY_NEGATIVE -> {
                    int rail = kind.role() == Role.SUPPLY ? 0 : 1;
                    rails[rail] = nodeOf(part, kind.pins().getFirst());
                    if (rails[rail].isGround() || rails[rail].equals(rails[1 - rail])) {
                        throw new ErcException(new ErcIssue(Code.SHORTED_PORTS,
                                new GridPoint(part.x(), part.y()), part.ref()));
                    }
                }
                default -> { }
            }
        });
        if (circuit.nodeCount() > SchematicLimits.MAX_BOARD_NODES) {
            throw new ErcException(new ErcIssue(Code.TOO_LARGE, new GridPoint(0, 0),
                    circuit.nodeCount() + " > " + SchematicLimits.MAX_BOARD_NODES));
        }
        return BoardCircuit.of(circuit, origins, ratings, rails[0], rails[1], inputs, outputs, technology.supply());
    }
}
