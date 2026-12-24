package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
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
