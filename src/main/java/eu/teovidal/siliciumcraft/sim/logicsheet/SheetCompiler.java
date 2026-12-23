package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import eu.teovidal.siliciumcraft.sim.UnionFind;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.GateScale;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.InvalidCircuitException;
import eu.teovidal.siliciumcraft.sim.logic.LogicCircuit;
import eu.teovidal.siliciumcraft.sim.logic.NetlistCompiler;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Subcircuit;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Convertit un plan logique dessiné en netlist de portes.
 *
 * <pre>
 *   feuille ──► équipotentielles ──► largeur de chacune ──► un fil par bit ──► LogicCircuit
 * </pre>
 *
 * Chaque feuille devient un {@link LogicCircuit} ; {@link NetlistCompiler} met ensuite la hiérarchie
 * à plat et refuse la récursion.
 */
public final class SheetCompiler {

    /** Interdit dans un repère : les noms ainsi formés ne peuvent pas gêner ceux du joueur. */
    private static final String INTERNAL = "#";

    private final LogicDesign design;
    private final LogicSheet sheet;
    private final Map<LogicPart, List<LogicPin>> pinsOf = new LinkedHashMap<>();
    private final NetMap nets;
    /** Premier « emplacement de bit » de chaque équipotentielle ; le dernier élément est le total. */
    private final int[] firstBit;
    /** Emplacements de bit réunis par les éclateurs. */
    private final UnionFind bits;
    private final LogicCircuit circuit;
    /** Fil de chaque groupe d'emplacements de bit. */
    private final Map<Integer, Wire> wireOf = new HashMap<>();
    private final Map<String, Long> clocks = new HashMap<>();

    /** Ce que les feuilles déjà lues ont consommé des plafonds de {@link LogicLimits}. */
    private static final class Budget {
        private int pins;
        private int bits;

        void add(int morePins, int moreBits) {
            pins += morePins;
            bits += moreBits;
            if (pins > LogicLimits.MAX_TOTAL_PINS || bits > LogicLimits.MAX_TOTAL_BITS) {
                throw new ErcException(new ErcIssue(Code.TOO_LARGE, new GridPoint(0, 0), ""));
            }
        }
    }

    private SheetCompiler(LogicDesign design, LogicSheet sheet, boolean top, Budget budget) {
        this.design = design;
        this.sheet = sheet;
        List<GridPoint> positions = new ArrayList<>();
        for (LogicPart part : sheet.parts()) {
            List<LogicPin> pins = LogicSymbols.pins(part.element(), design);
            checkRepeat(part, pins, budget);
            budget.add(pins.size(), 0); // avant NetMap, dont le coût est en broches × fils
            pinsOf.put(part, pins);
            pins.forEach(pin -> positions.add(part.positionOf(pin)));
        }
        checkLabelWidths();
        this.nets = LogicWiring.netMap(sheet, positions);
        this.firstBit = placeBits();
        budget.add(0, firstBit[nets.netCount()]); // avant de créer un fil par bit
        this.bits = new UnionFind(firstBit[nets.netCount()]);
        joinSplitters();
        this.circuit = new LogicCircuit(top ? INTERNAL + "top" : sheet.name());
    }

    /**
     * Une porte répétée compte ses N copies dans les plafonds, avant toute allocation ; et aucun de ses
     * bus ne dépasse la largeur maximale.
     */
    private void checkRepeat(LogicPart part, List<LogicPin> pins, Budget budget) {
        Repeat repeat = part.element().repeat();
        if (repeat.equals(Repeat.ONCE)) {
            return;
        }
        if (!repeat.isValid()) {
            throw new ErcException(new ErcIssue(Code.BAD_VALUE, part.origin(), part.ref()));
        }
        int copyBits = 0;
        for (LogicPin pin : pins) {
            if (pin.width() > LogicLimits.MAX_WIDTH) {
                throw new ErcException(new ErcIssue(Code.BAD_VALUE, part.origin(),
                        part.ref() + " : " + pin.width() + " > " + LogicLimits.MAX_WIDTH));
            }
        }
        for (LogicPin pin : LogicSymbols.basePins(part.element(), design)) {
            copyBits += pin.width();
        }
        budget.add(pins.size() * (repeat.copies() - 1), copyBits * repeat.copies());
    }

    /**
     * Compile un plan.
     *
     * @throws ErcException si le dessin est incohérent ; la position est sur la feuille principale,
     *                      et le détail nomme le sous-circuit en cause s'il y en a un
     */
    public static CompiledLogic compile(LogicDesign design) {
        return compile(design, GateScale.NONE, false);
    }

    /**
     * Compile pour l'aperçu de l'éditeur : un circuit inachevé se simule quand même, les fils que
     * personne ne pilote valant Z. Le serveur, lui, utilise toujours {@link #compile(LogicDesign)}.
     */
    public static CompiledLogic compilePreview(LogicDesign design) {
        return compile(design, GateScale.NONE, true);
    }

    /**
     * @param scale   gravure de la feuille principale, si c'est l'intérieur d'une puce ;
     *                {@link GateScale#NONE} sinon
     * @param preview vrai pour simuler aussi un circuit inachevé
     */
    public static CompiledLogic compile(LogicDesign design, GateScale scale, boolean preview) {
        List<LogicCircuit> library = new ArrayList<>();
        Budget budget = new Budget();
        for (LogicSheet chip : design.chips()) {
            try {
                library.add(new SheetCompiler(design, chip, false, budget).build(preview));
            } catch (ErcException inChip) {
                // La feuille regardée est elle-même dans la bibliothèque : ses positions sont les bonnes.
                if (chip.equals(design.sheet())) {
                    throw inChip;
                }
                throw new ErcException(PartPath.inChip(design, chip, inChip.issue()));
            }
        }
        SheetCompiler top = new SheetCompiler(design, design.sheet(), true, budget);
        LogicCircuit circuit = top.build(preview);
        try {
            return new CompiledLogic(NetlistCompiler.compile(circuit, library, scale), top.nets,
                    top.wiresOfNets(), top.clocks);
        } catch (InvalidCircuitException invalid) { // court-circuit, récursion, taille, fil sans source…
            throw new ErcException(issueOf(design, invalid));
        }
    }

    /** Le joueur ne connaît ni les noms des fils internes ni les noms aplatis : on lui montre la pièce. */
    private static ErcIssue issueOf(LogicDesign design, InvalidCircuitException invalid) {
        String culprit = invalid.culprit();
        Code code = switch (invalid.fault()) {
            case SHORT -> Code.SHORTED_PORTS;
            case UNDRIVEN -> Code.UNDRIVEN;
            case HIERARCHY, OTHER -> Code.BAD_CIRCUIT;
        };
        if (culprit.isEmpty()) {
            return new ErcIssue(code, new GridPoint(0, 0), invalid.getMessage());
        }
        return new ErcIssue(code, PartPath.position(design, culprit), "", PartPath.readable(culprit));
    }

    // ---- Bus -----------------------------------------------------------------------

    /** Deux étiquettes de même nom désignent le même net : elles doivent avoir la même largeur. */
    private void checkLabelWidths() {
        Map<String, Integer> widths = new HashMap<>();
        for (LogicPart part : sheet.parts()) {
            if (part.element() instanceof LogicElement.Label label) {
                Integer first = widths.putIfAbsent(label.name(), label.width());
                if (first != null && first != label.width()) {
                    throw new ErcException(new ErcIssue(Code.WIDTH_MISMATCH, part.origin(),
                            label.name() + " : " + first + " ≠ " + label.width()));
                }
            }
        }
    }

    /** La largeur d'une équipotentielle est celle de ses broches : elles doivent être d'accord. */
    private int[] placeBits() {
        int[] width = new int[nets.netCount()];
        pinsOf.forEach((part, pins) -> {
            for (LogicPin pin : pins) {
                int net = netOf(part, pin);
                if (width[net] != 0 && width[net] != pin.width()) {
                    throw new ErcException(new ErcIssue(Code.WIDTH_MISMATCH, part.positionOf(pin),
                            width[net] + " ≠ " + pin.width()));
                }
                width[net] = pin.width();
            }
        });
        int[] first = new int[width.length + 1];
        for (int net = 0; net < width.length; net++) {
            first[net + 1] = first[net] + Math.max(1, width[net]); // fil sans broche : 1 bit
        }
        return first;
    }

    /** Un éclateur ne fait rien : il dit seulement que ce bit du bus et ce fil ne font qu'un. */
    private void joinSplitters() {
        pinsOf.forEach((part, pins) -> {
            if (part.element() instanceof LogicElement.Splitter) {
                int bus = netOf(part, pins.getFirst());
                for (int bit = 0; bit < pins.size() - 1; bit++) {
                    bits.join(firstBit[bus] + bit, firstBit[netOf(part, pins.get(bit + 1))]);
                }
            } else if (part.element() instanceof LogicElement.Slicer slicer) {
                joinSlices(part, pins, slicer);
            }
        });
    }

    /** Le bit i d'une tranche est le bit « bas + i » du bus ; une tranche liée n'a qu'un fil. */
    private void joinSlices(LogicPart part, List<LogicPin> pins, LogicElement.Slicer slicer) {
        int bus = netOf(part, pins.getFirst());
        for (int i = 0; i < slicer.slices().size(); i++) {
            Slice slice = slicer.slices().get(i);
            if (!slice.fits(slicer.width())) {
                throw new ErcException(new ErcIssue(Code.BAD_VALUE, part.origin(), part.ref()));
            }
            int pin = firstBit[netOf(part, pins.get(i + 1))];
            for (int bit = slice.low(); bit <= slice.high(); bit++) {
                bits.join(firstBit[bus] + bit, pin + (slice.tied() ? 0 : bit - slice.low()));
            }
        }
    }

    private int netOf(LogicPart part, LogicPin pin) {
        return nets.netAt(part.positionOf(pin)).orElseThrow();
    }

    private int groupOf(LogicPart part, LogicPin pin, int bit) {
        return bits.root(firstBit[netOf(part, pin)] + bit);
    }

    /** @return le fil de ce bit, créé à la première demande */
    private Wire wire(LogicPart part, LogicPin pin, int bit) {
        return wireOf(groupOf(part, pin, bit));
    }

    private Wire wireOf(int group) {
        // Double « # » : « #5 » est déjà le port d'une horloge de repère « 5 ».
        return wireOf.computeIfAbsent(group, g -> circuit.addWire(INTERNAL + INTERNAL + g));
    }

    private List<List<Wire>> wiresOfNets() {
        List<List<Wire>> wires = new ArrayList<>();
        for (int net = 0; net < nets.netCount(); net++) {
            List<Wire> ofNet = new ArrayList<>();
            for (int bit = firstBit[net]; bit < firstBit[net + 1]; bit++) {
                ofNet.add(wireOf.get(bits.root(bit)));
            }
            wires.add(List.copyOf(ofNet));
        }
        return wires;
    }

    // ---- Éléments --------------------------------------------------------------------

    private LogicCircuit build(boolean preview) {
        // D'abord ce qui crée son propre fil (entrées, horloges, constantes), puis le reste.
        pinsOf.forEach(this::addDriver);
        for (int bit = 0; bit < firstBit[nets.netCount()]; bit++) {
            wireOf(bits.root(bit));
        }
        pinsOf.forEach(this::addElement);
        if (preview) {
            tieOpenWires();
        }
        return circuit;
    }

    /**
     * Branche sur chaque fil sans pilote un tampon 3 états jamais validé : il sort Z, ce qui ne
     * change rien à un fil piloté par ailleurs (sortie d'une puce).
     */
    private void tieOpenWires() {
        Set<Wire> driven = new HashSet<>();
        circuit.gates().forEach(gate -> driven.add(gate.output()));
        circuit.inputs().forEach(port -> driven.add(port.wire()));
        circuit.constants().forEach(constant -> driven.add(constant.wire()));
        List<Wire> open = circuit.wires().stream().filter(wire -> !driven.contains(wire)).toList();
        if (open.isEmpty()) {
            return;
        }
        Wire zero = circuit.addConstant(INTERNAL + "zero", Signal.LOW);
        GateSpecs specs = GateSpecs.combinational(1, 0, 0, Integer.MAX_VALUE);
        open.forEach(wire -> circuit.addGate(
                new Gate(INTERNAL + "open" + wire.index(), GateType.TRI_STATE, specs, wire, zero, zero)));
    }

    private void addDriver(LogicPart part, List<LogicPin> pins) {
        switch (part.element()) {
            case LogicElement.Input input -> {
                for (int bit = 0; bit < input.width(); bit++) {
                    claim(part, pins.getFirst(), bit, circuit.addInput(
                            CompiledLogic.portName(part.ref(), input.width(), bit)));
                }
            }
            case LogicElement.Clock clock -> {
                String port = CompiledLogic.clockPortName(part.ref());
                claim(part, pins.getFirst(), 0, circuit.addInput(port));
                clocks.put(port, clock.halfPeriodPs());
            }
            case LogicElement.Constant constant -> {
                for (int bit = 0; bit < constant.width(); bit++) {
                    boolean high = (constant.value() >>> bit & 1) != 0;
                    claim(part, pins.getFirst(), bit, circuit.addConstant(
                            INTERNAL + part.ref() + "." + bit, high ? Signal.HIGH : Signal.LOW));
                }
            }
            case LogicElement.Gate gate -> { }
            case LogicElement.Output output -> { }
            case LogicElement.Splitter splitter -> { }
            case LogicElement.Slicer slicer -> { }
            case LogicElement.Label label -> { }
            case LogicElement.Chip chip -> { }
        }
    }

    /** Attribue ce fil au bit ; deux entrées sur un même fil seraient en court-circuit. */
    private void claim(LogicPart part, LogicPin pin, int bit, Wire wire) {
        if (wireOf.putIfAbsent(groupOf(part, pin, bit), wire) != null) {
            throw new ErcException(new ErcIssue(Code.SHORTED_PORTS, part.origin(), part.ref()));
        }
    }

    /** « U1 » pour une porte seule, « U1[0] », « U1[1] »… pour des copies : « [ » est interdit dans un repère. */
    private static String copyName(LogicPart part, int copy) {
        return part.element().repeat().copies() == 1 ? part.ref() : part.ref() + "[" + copy + "]";
    }

    /** @return le premier bit de la broche qui revient à la copie ; 0 pour une entrée commune */
    private static int firstBitOf(Repeat repeat, LogicPin basePin, int index, int copy) {
        return LogicSymbols.isCommon(repeat, basePin, index) ? 0 : copy * basePin.width();
    }

    private void addElement(LogicPart part, List<LogicPin> pins) {
        switch (part.element()) {
            case LogicElement.Gate gate -> {
                GateModel model = design.gateModel(gate.modelId()).orElseThrow(() -> new ErcException(
                        new ErcIssue(Code.UNKNOWN_KIND, part.origin(), part.ref())));
                List<LogicPin> base = LogicSymbols.basePins(gate, design);
                for (int copy = 0; copy < gate.repeat().copies(); copy++) {
                    List<Wire> wires = new ArrayList<>(base.size());
                    for (int i = 0; i < base.size(); i++) {
                        wires.add(wire(part, pins.get(i), firstBitOf(gate.repeat(), base.get(i), i, copy)));
                    }
                    circuit.addGate(new Gate(copyName(part, copy), model.type(), model.specs(), wires.getLast(),
                            wires.subList(0, wires.size() - 1)));
                }
            }
            case LogicElement.Output output -> {
                for (int bit = 0; bit < output.width(); bit++) {
                    circuit.addOutput(CompiledLogic.portName(part.ref(), output.width(), bit),
                            wire(part, pins.getFirst(), bit));
                }
            }
            case LogicElement.Chip chip -> {
                if (design.chip(chip.sheetName()).isEmpty()) {
                    throw new ErcException(new ErcIssue(Code.UNKNOWN_KIND, part.origin(), part.ref()));
                }
                List<LogicPin> base = LogicSymbols.basePins(chip, design);
                Lithography tier = design.silicon().get(chip.sheetName());
                for (int copy = 0; copy < chip.repeat().copies(); copy++) {
                    Map<String, Wire> connections = new HashMap<>();
                    for (int i = 0; i < base.size(); i++) {
                        LogicPin port = base.get(i);
                        int first = firstBitOf(chip.repeat(), port, i, copy);
                        for (int bit = 0; bit < port.width(); bit++) {
                            connections.put(CompiledLogic.portName(port.name(), port.width(), bit),
                                    wire(part, pins.get(i), first + bit));
                        }
                    }
                    circuit.addSubcircuit(new Subcircuit(copyName(part, copy), chip.sheetName(), connections,
                            tier == null ? GateScale.NONE : tier.scale()));
                }
            }
            case LogicElement.Input input -> { }
            case LogicElement.Clock clock -> { }
            case LogicElement.Constant constant -> { }
            case LogicElement.Splitter splitter -> { }
            case LogicElement.Slicer slicer -> { }
            case LogicElement.Label label -> { }
        }
    }
}
