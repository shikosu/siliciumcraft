package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.ChipLibrary;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/** Outils communs aux GameTests des cartes. */
final class BoardTestKit {

    private static final GateModel NOT = new GateModel(new UUID(0, 1), "NOT", GateType.NOT, 1,
            GateSpecs.combinational(3_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 1, "pmos", 1)));
    private static final GateModel FLIP_FLOP = new GateModel(new UUID(0, 2), "DFF", GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5_000, 10_000, 1.0e-9, 1.0e-8, 50), new Bom(Map.of("nmos", 10, "pmos", 10)));

    private static final GateModel AND = new GateModel(new UUID(0, 3), "AND", GateType.AND, 2,
            GateSpecs.combinational(6_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 3, "pmos", 3)));

    /** Demi-période du quartz du séquenceur : 125 ms, donc un pas tous les 5 ticks. */
    private static final long SEQUENCER_HALF_PERIOD_PS = 125_000_000_000L;
    /** Un tick de jeu, en picosecondes. */
    private static final long TICK_PS = 50_000_000_000L;
    /** Demi-tons joués par {@link #sequencer}, dans l'ordre. */
    static final List<Integer> SEQUENCE = List.of(0, 4, 5, 7, 15, 11, 10, 8);
    /** Conducteur de la porte du séquenceur. */
    static final int SEQUENCER_GATE = 8;

    private BoardTestKit() {
        // Classe utilitaire : pas d'instance.
    }

    /** Y = /A. Brochage automatique : A à gauche, Y à droite. */
    static BoardDesign inverter() {
        return withAutomaticPinout(new LogicSheet("INV", List.of(
                part(new LogicElement.Input(1), 0, 0, "A"),
                part(new LogicElement.Gate(NOT.id()), 10, 0, "U1"),
                part(new LogicElement.Output(1), 20, 0, "Y")),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(13, 0, 20, 0))), NOT);
    }

    /** Q ← D au front montant de CLK. Brochage automatique : D à gauche, CLK à l'avant, Q à droite. */
    static BoardDesign flipFlop() {
        return withAutomaticPinout(new LogicSheet("DFF", List.of(
                part(new LogicElement.Input(1), 0, -1, "D"),
                part(new LogicElement.Input(1), 0, 1, "CLK"),
                part(new LogicElement.Gate(FLIP_FLOP.id()), 10, 0, "U1"),
                part(new LogicElement.Output(1), 20, 0, "Q")),
                List.of(new WireSegment(0, -1, 7, -1), new WireSegment(0, 1, 7, 1),
                        new WireSegment(13, 0, 20, 0))), FLIP_FLOP);
    }

    /**
     * Séquenceur de huit notes : un compteur de Johnson. Chaque bascule vaut un nombre de demi-tons, sans autre porte.
     *
     * <pre>
     *   RUN ─┐
     *        ET ──► Q0 (4) ──► Q1 (1) ──► Q2 (2) ──► Q3 (8) ──┐       quartz 4 Hz : porte, et horloge des bascules
     *   ┌────┘                                                │
     *   └───────────────────────── NON ◄──────────────────────┘
     * </pre>
     *
     * RUN à 0 le remplit de zéros. Sortie sur 16 bits, à droite : 4 × demi-tons sur les bits 0 à 7, la porte sur le 8.
     */
    static BoardDesign sequencer() {
        List<LogicPart> parts = new ArrayList<>();
        labelled(parts, new LogicElement.Input(1), "RUN", "run");
        labelled(parts, new LogicElement.Clock(SEQUENCER_HALF_PERIOD_PS, true), "Y1", "clk");
        labelled(parts, new LogicElement.Gate(NOT.id()), "U1", "q3", "nq3");
        labelled(parts, new LogicElement.Gate(AND.id()), "U2", "nq3", "run", "d0");
        labelled(parts, new LogicElement.Gate(FLIP_FLOP.id()), "U3", "d0", "clk", "q0");
        labelled(parts, new LogicElement.Gate(FLIP_FLOP.id()), "U4", "q0", "clk", "q1");
        labelled(parts, new LogicElement.Gate(FLIP_FLOP.id()), "U5", "q1", "clk", "q2");
        labelled(parts, new LogicElement.Gate(FLIP_FLOP.id()), "U6", "q2", "clk", "q3");
        labelled(parts, new LogicElement.Constant(1, 0), "K1", "zero");
        labelled(parts, new LogicElement.Output(16), "N", "bus");
        labelled(parts, new LogicElement.Splitter(16), "S1", "bus", "zero", "zero", "q1", "q2", "q0", "q3", "zero", "zero",
                "clk", "zero", "zero", "zero", "zero", "zero", "zero", "zero");
        LogicDesign design = new LogicDesign(new LogicSheet("SEQUENCEUR", parts, List.of()), List.of(),
                List.of(NOT, AND, FLIP_FLOP), Map.of());
        return new BoardDesign.Logic(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /**
     * Un quartz qui bascule à chaque tick, pour essayer des afficheurs : huit copies de l'horloge à l'avant (rangs 0 à
     * 7), et à gauche, à partir du rang 8, l'horloge comme numéro de ligne et l'écriture à 1 (rang 11).
     */
    static BoardDesign rowClock() {
        List<LogicPart> parts = new ArrayList<>();
        labelled(parts, new LogicElement.Clock(TICK_PS, true), "Y1", "clk");
        labelled(parts, new LogicElement.Constant(1, 0), "K0", "zero");
        labelled(parts, new LogicElement.Constant(1, 1), "K1", "one");
        labelled(parts, new LogicElement.Output(8), "D", "data");
        labelled(parts, new LogicElement.Splitter(8), "S1", "data", "clk", "clk", "clk", "clk", "clk", "clk", "clk",
                "clk");
        labelled(parts, new LogicElement.Output(8), "R", "row");
        labelled(parts, new LogicElement.Splitter(8), "S2", "row", "clk", "zero", "zero", "one", "zero", "zero", "zero",
                "zero");
        LogicDesign design = new LogicDesign(new LogicSheet("LIGNES", parts, List.of()), List.of(),
                List.of(NOT), Map.of());
        Pinout pinout = Pinout.EMPTY.with("D", new PinSlot(BoardFace.FRONT, 0))
                .with("R", new PinSlot(BoardFace.LEFT, 8));
        return new BoardDesign.Logic(design, pinout.complete(BoardPort.of(design)).orElseThrow());
    }

    /** Ajoute un élément dont chaque broche porte l'étiquette d'un net. */
    private static void labelled(List<LogicPart> sheet, LogicElement element, String ref, String... nets) {
        LogicPart placed = part(element, 0, 24 * sheet.size(), ref);
        LogicDesign gates = new LogicDesign(new LogicSheet("", List.of(), List.of()), List.of(),
                List.of(NOT, AND, FLIP_FLOP), Map.of());
        List<LogicPin> pins = LogicSymbols.pins(element, gates);
        sheet.add(placed);
        for (int i = 0; i < nets.length; i++) {
            GridPoint at = placed.positionOf(pins.get(i));
            sheet.add(part(new LogicElement.Label(nets[i], pins.get(i).width()), at.x(), at.y(), "L" + sheet.size()));
        }
    }

    /** Un mot permanent de la largeur d'un bus, sur la droite. */
    static BoardDesign constant(int width, int value) {
        return withAutomaticPinout(new LogicSheet("CONSTANTE", List.of(
                part(new LogicElement.Constant(width, value), 0, 0, "K1"),
                part(new LogicElement.Output(width), 20, 0, "D")),
                List.of(new WireSegment(0, 0, 20, 0))), NOT);
    }

    /** Un mot de 8 bits permanent, sur la droite. */
    static BoardDesign constant(int value) {
        return withAutomaticPinout(new LogicSheet("CONSTANTE", List.of(
                part(new LogicElement.Constant(8, value), 0, 0, "K1"),
                part(new LogicElement.Output(8), 20, 0, "D")),
                List.of(new WireSegment(0, 0, 20, 0))), NOT);
    }

    /** Recopie 8 bits de la gauche vers la droite. */
    static BoardDesign bus8() {
        return withAutomaticPinout(new LogicSheet("RECOPIE", List.of(
                part(new LogicElement.Input(8), 0, 0, "D"),
                part(new LogicElement.Output(8), 20, 0, "Q")),
                List.of(new WireSegment(0, 0, 20, 0))), NOT);
    }

    /** 1 Ω entre VCC et la masse : 25 W pour une résistance de 1/4 W. Et Y relié à VCC par 1 kΩ. */
    static BoardDesign overloaded() {
        SchematicDesign design = new SchematicDesign("CHAUFFE", "CMOS", List.of(
                component("supply", "VCC", 0, 0), component("resistor", "R1", 2, 0, Map.of("ohms", 1.0)),
                component("ground", "GND", 4, 0),
                component("supply", "VCC", 0, 10), component("resistor", "R2", 2, 10),
                component("output", "Y", 4, 10)), List.of(), List.of());
        return new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /** Un inverseur gravé : A → puce INV → Y. A à gauche, Y à droite. */
    static BoardDesign.Logic chipBoard(GateModel model, Lithography tier) {
        return chipBoard(LogicPlanGameTests.inverter(model), tier, new LogicElement.Input(1));
    }

    /**
     * @param inverter plan de l'inverseur gravé, nommé INV
     * @param source   ce qui pilote l'entrée de la puce
     */
    static BoardDesign.Logic chipBoard(LogicDesign inverter, Lithography tier, LogicElement source) {
        LogicDesign library = ChipLibrary.importSilicon(LogicDesign.EMPTY, inverter, tier).design();
        LogicPart chip = part(new LogicElement.Chip("INV"), 0, 0, "U1");
        List<LogicPin> pins = LogicSymbols.pins(chip.element(), library);
        GridPoint in = chip.positionOf(pins.stream().filter(pin -> pin.name().equals("A")).findFirst().orElseThrow());
        GridPoint out = chip.positionOf(pins.stream().filter(pin -> pin.name().equals("Y")).findFirst().orElseThrow());
        LogicDesign design = library.withSheet(new LogicSheet("PUCE", List.of(chip,
                part(source, in.x() - 5, in.y(), "A"),
                part(new LogicElement.Output(1), out.x() + 5, out.y(), "Y")),
                List.of(new WireSegment(in.x() - 5, in.y(), in.x(), in.y()),
                        new WireSegment(out.x(), out.y(), out.x() + 5, out.y()))));
        return new BoardDesign.Logic(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /** Y = 2/3 de A : un diviseur 1 kΩ / 2 kΩ. A à gauche, Y à droite. */
    static BoardDesign divider() {
        SchematicDesign design = new SchematicDesign("DIVISEUR", "CMOS", List.of(
                component("input", "A", 0, 0), component("resistor", "R1", 2, 0),
                component("output", "Y", 4, 0),
                component("resistor", "R2", 6, 0, Map.of("ohms", 2.0e3)),
                component("ground", "GND", 8, 0)), List.of(), List.of());
        return new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /**
     * Ajoute au schéma un composant dont chaque broche porte une étiquette : « 0 » pour la masse, « VCC »,
     * « &gt;A » pour l'entrée A, « - » pour une broche laissée libre, tout autre nom pour une sortie.
     */
    static List<Part> wired(List<Part> sheet, String kind, String ref, Map<String, Double> values,
                            String... nets) {
        Part part = component(kind, ref, 12 * sheet.size(), 0, values);
        sheet.add(part);
        List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
        for (int i = 0; i < nets.length; i++) {
            GridPoint at = part.positionOf(pins.get(i));
            String net = nets[i];
            if (net.equals("-")) {
                continue;
            }
            String label = net.equals("0") ? "ground" : net.equals("VCC") ? "supply"
                    : net.startsWith(">") ? "input" : "output";
            sheet.add(component(label, label.equals("ground") ? "GND" : net.replace(">", ""), at.x(), at.y()));
        }
        return sheet;
    }

    static SchematicDesign schematic(String name, String technology, List<Part> parts) {
        return new SchematicDesign(name, technology, parts, List.of(), List.of());
    }

    static BoardDesign analog(SchematicDesign design) {
        return new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    private static Part component(String kind, String ref, int x, int y) {
        return component(kind, ref, x, y, Map.of());
    }

    private static Part component(String kind, String ref, int x, int y, Map<String, Double> values) {
        return new Part(kind, x, y, Orientation.R0, ref, values);
    }

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static BoardDesign withAutomaticPinout(LogicSheet sheet, GateModel model) {
        LogicDesign design = new LogicDesign(sheet, List.of(), List.of(model), Map.of());
        return new BoardDesign.Logic(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /** Pose une carte et lui donne le contenu de son item, comme le fait la main du joueur. */
    static PcbBlockEntity place(GameTestHelper helper, BlockPos pos, Direction facing, BoardDesign design) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.PCB.get(), facing));
        ItemStack stack = ModItems.PCB.toStack();
        BoardStacks.write(stack, design);
        PcbBlockEntity pcb = helper.getBlockEntity(pos);
        pcb.applyComponentsFromItemStack(stack);
        return pcb;
    }

    /** Alimentation 12 V à l'est, à trois cases d'une carte tournée vers l'ouest. */
    static void powerFromEast(GameTestHelper helper, BlockPos board) {
        BlockPos source = board.east(3);
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.WEST));
        GridTestKit.cableLine(helper, board.getX() + 1, source.getX() - 1, board.getY(), board.getZ());
        GridTestKit.fill(GridTestKit.energy(helper, source));
    }

    /** Alimentation 12 V à l'ouest, reliée par câble jusqu'à la case à l'ouest de {@code board}. */
    static void power(GameTestHelper helper, BlockPos board) {
        BlockPos source = new BlockPos(1, board.getY(), board.getZ());
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        GridTestKit.cableLine(helper, 2, board.getX() - 1, board.getY(), board.getZ());
        GridTestKit.fill(GridTestKit.energy(helper, source));
    }

    /** @return le signal que reçoit un bloc posé à droite d'une carte tournée vers l'est */
    static int rightSignal(GameTestHelper helper, BlockPos board) {
        return helper.getLevel().getSignal(helper.absolutePos(board), Direction.SOUTH);
    }
}
