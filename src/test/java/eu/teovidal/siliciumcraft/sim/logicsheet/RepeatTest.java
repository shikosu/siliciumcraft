package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.AND;
import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;

/** Portes et sous-circuits répétés : bus, broches communes, comptes et plafonds. */
class RepeatTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    /** Une étiquette sur chaque broche, du nom donné : des liaisons sans dessin. */
    private static LogicDesign wired(String name, List<LogicSheet> chips, List<LogicElement> elements,
                                     String[]... nets) {
        LogicDesign library = new LogicDesign(new LogicSheet(name, List.of(), List.of()), chips,
                List.of(NOT, AND), Map.of());
        List<LogicPart> parts = new ArrayList<>();
        int labels = 0;
        for (int i = 0; i < elements.size(); i++) {
            String ref = elements.get(i) instanceof LogicElement.Input || elements.get(i)
                    instanceof LogicElement.Output ? nets[i][0] : "P" + i;
            LogicPart part = part(elements.get(i), 40 * i - 200, 0, ref);
            parts.add(part);
            List<LogicPin> pins = LogicSymbols.pins(part.element(), library);
            for (int pin = 0; pin < pins.size(); pin++) {
                GridPoint at = part.positionOf(pins.get(pin));
                parts.add(part(new LogicElement.Label(nets[i][pin], pins.get(pin).width()), at.x(), at.y(),
                        "L" + labels++));
            }
        }
        return library.withSheet(new LogicSheet(name, parts, List.of()));
    }

    private static LogicDesign andMask(int copies) {
        return wired("m", List.of(), List.of(new LogicElement.Input(copies), new LogicElement.Input(1),
                        new LogicElement.Gate(AND.id(), new Repeat(copies, List.of("2"))),
                        new LogicElement.Output(copies)),
                new String[] {"A"}, new String[] {"EN"}, new String[] {"A", "EN", "Y"}, new String[] {"Y"});
    }

    private static long run(LogicDesign design, Object... inputs) {
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);
        for (int i = 0; i < inputs.length; i += 3) {
            session.setInput((String) inputs[i], (Integer) inputs[i + 1], (Integer) inputs[i + 2]);
        }
        assertTrue(session.advance(1_000_000, 100_000));
        LogicPart output = design.sheet().parts().stream().filter(p -> p.element()
                instanceof LogicElement.Output).findFirst().orElseThrow();
        return session.value(logic.wiresAt(output.origin()));
    }

    @Test
    @DisplayName("32 portes ET en une pièce, à entrée commune : masque, et 32 fois les comptes")
    void repeatedGate() {
        LogicDesign design = andMask(32);
        assertEquals(List.of(), LogicValidator.verify(design));
        assertEquals(0xCAFE1234L, run(design, "A", 32, 0xCAFE1234, "EN", 1, 1));
        assertEquals(0, run(design, "A", 32, 0xCAFE1234, "EN", 1, 0));
        assertEquals(32, SheetCompiler.compile(design).netlist().gates().size());
        PartsList parts = PartsList.of(design);
        assertEquals(32, parts.discreteGates());
        assertEquals(96, parts.discrete().counts().get("nmos")); // 3 paires par porte ET
        assertEquals(192, DieReport.of(design).transistors());
    }

    @Test
    @DisplayName("Sous-circuit répété : chaque copie prend sa tranche, l'entrée commune va à toutes")
    void repeatedChip() {
        LogicSheet cell = wired("CELL", List.of(), List.of(new LogicElement.Input(2), new LogicElement.Input(1),
                        new LogicElement.Gate(AND.id(), new Repeat(2, List.of("2"))), new LogicElement.Output(2)),
                new String[] {"D"}, new String[] {"EN"}, new String[] {"D", "EN", "Q"}, new String[] {"Q"}).sheet();
        // Les ports d'une puce suivent leur position : D puis EN, de gauche à droite.
        LogicDesign design = wired("top", List.of(cell), List.of(new LogicElement.Input(8), new LogicElement.Input(1),
                        new LogicElement.Chip("CELL", new Repeat(4, List.of("EN"))), new LogicElement.Output(8)),
                new String[] {"D"}, new String[] {"EN"}, new String[] {"D", "EN", "Q"}, new String[] {"Q"});
        assertEquals(List.of(), LogicValidator.verify(design));
        assertEquals(0xA5, run(design, "D", 8, 0xA5, "EN", 1, 1));
        assertEquals(8, PartsList.of(design).discreteGates());
        assertEquals(8, SheetCompiler.compile(design).netlist().gates().size());
    }

    @Test
    @DisplayName("Refus : trop de copies, bus de plus de 32 bits, broche commune inexistante")
    void hostileRepeats() {
        for (int copies : new int[] {0, 33, -1, Integer.MAX_VALUE}) {
            LogicDesign design = new LogicDesign(new LogicSheet("t", List.of(part(new LogicElement.Gate(NOT.id(),
                    new Repeat(copies, List.of())), 0, 0, "U1")), List.of()), List.of(), List.of(NOT), Map.of());
            assertEquals(Code.BAD_VALUE, LogicValidator.validate(design).getFirst().code(), "copies " + copies);
            assertThrows(ErcException.class, () -> SheetCompiler.compile(design));
        }
        LogicSheet wide = new LogicSheet("W", List.of(part(new LogicElement.Input(8), 0, 0, "D")), List.of());
        LogicDesign design = new LogicDesign(new LogicSheet("t", List.of(part(new LogicElement.Chip("W",
                new Repeat(5, List.of())), 0, 0, "U1")), List.of()), List.of(wide), List.of(), Map.of());
        ErcException refused = assertThrows(ErcException.class, () -> SheetCompiler.compile(design));
        assertEquals("U1 : 40 > 32", refused.issue().detail());
        LogicEditor editor = new LogicEditor(design);
        assertFalse(editor.setElement(0, new LogicElement.Chip("W", new Repeat(5, List.of()))));
        assertFalse(editor.setElement(0, new LogicElement.Chip("W", new Repeat(2, List.of("absent")))));
        assertTrue(editor.setElement(0, new LogicElement.Chip("W", new Repeat(5, List.of("D")))));
    }

    @Test
    @DisplayName("Explosion combinatoire : 32 copies par niveau sont arrêtées avant d'allouer")
    void explosionIsRefused() {
        List<LogicSheet> chips = new ArrayList<>();
        chips.add(new LogicSheet("L0", List.of(part(new LogicElement.Gate(NOT.id(),
                new Repeat(32, List.of("1"))), 0, 0, "U1")), List.of()));
        for (int level = 1; level <= 6; level++) {
            chips.add(new LogicSheet("L" + level, List.of(part(new LogicElement.Chip("L" + (level - 1),
                    new Repeat(32, List.of())), 0, 0, "U1")), List.of()));
        }
        LogicDesign design = new LogicDesign(new LogicSheet("t", List.of(part(new LogicElement.Chip("L6",
                new Repeat(32, List.of())), 0, 0, "U1")), List.of()), chips, List.of(NOT), Map.of());
        long start = System.nanoTime();
        assertThrows(ErcException.class, () -> SheetCompiler.compile(design));
        assertTrue(System.nanoTime() - start < 5_000_000_000L);
        PartsList.of(design.withChips(chips)); // les comptes restent plafonnés, sans déborder
        // 512 puces à 512 ports répétées sur une feuille : le plafond des broches tombe avant tout.
        List<LogicPart> ports = new ArrayList<>();
        for (int i = 0; i < 512; i++) {
            ports.add(part(new LogicElement.Input(1), 0, i - 256, "I" + i));
        }
        List<LogicPart> copies = new ArrayList<>();
        for (int i = 0; i < 512; i++) {
            copies.add(part(new LogicElement.Chip("P", new Repeat(32, List.of())), i - 256, 0, "U" + i));
        }
        LogicDesign huge = new LogicDesign(new LogicSheet("t", copies, List.of()),
                List.of(new LogicSheet("P", ports, List.of())), List.of(), Map.of());
        assertEquals(Code.TOO_LARGE, assertThrows(ErcException.class, () -> SheetCompiler.compile(huge))
                .issue().code());
    }

    @Test
    @DisplayName("Renommer un port garde l'entrée commune ; renommer la puce garde les copies")
    void renamingKeepsTheRepeat() {
        LogicSheet cell = new LogicSheet("C", List.of(part(new LogicElement.Input(1), 0, 0, "CK")), List.of());
        LogicEditor editor = new LogicEditor(new LogicDesign(new LogicSheet("t", List.of(part(
                new LogicElement.Chip("C", new Repeat(8, List.of("CK"))), 0, 0, "U1")), List.of()),
                List.of(cell), List.of(), Map.of()));
        editor.openChip("C");
        assertTrue(editor.setRef(0, "CLK"));
        assertTrue(editor.setName("D"));
        editor.up();
        assertEquals(new LogicElement.Chip("D", new Repeat(8, List.of("CLK"))),
                editor.sheet().parts().getFirst().element());
    }
}
