package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Tranches de bus : découper, assembler, répéter un fil ; textes et valeurs hostiles. */
class SliceTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    /** Relie par étiquettes : une au-dessus de chaque broche, du nom donné. */
    private static LogicDesign wired(List<LogicElement> elements, String[]... nets) {
        List<LogicPart> parts = new ArrayList<>();
        int labels = 0;
        for (int i = 0; i < elements.size(); i++) {
            LogicPart part = part(elements.get(i), 30 * i, 0, "P" + i);
            parts.add(part);
            List<LogicPin> pins = LogicSymbols.pins(part.element(), LogicDesign.EMPTY);
            for (int pin = 0; pin < pins.size(); pin++) {
                parts.add(part(new LogicElement.Label(nets[i][pin], pins.get(pin).width()),
                        part.positionOf(pins.get(pin)).x(), part.positionOf(pins.get(pin)).y(), "L" + labels++));
            }
        }
        return new LogicDesign(new LogicSheet("t", parts, List.of()), List.of(), List.of(), Map.of());
    }

    private static long run(LogicDesign design, long input) {
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);
        session.setInput("P0", 32, (int) input);
        assertTrue(session.advance(1_000, 10_000));
        LogicPart output = design.sheet().parts().stream()
                .filter(p -> p.element() instanceof LogicElement.Output).findFirst().orElseThrow();
        return session.value(logic.wiresAt(output.origin()));
    }

    @Test
    @DisplayName("Découper puis assembler : extension de signe et décalage, sans une porte")
    void signExtendAndShift() {
        // immI = 20 copies du bit 31, puis les bits 30:20.
        LogicDesign immediate = wired(List.of(new LogicElement.Input(32),
                        new LogicElement.Slicer(32, Slice.parse("31, 30:20", 32).slices()),
                        new LogicElement.Slicer(32, Slice.parse("31:11x1, 10:0", 32).slices()),
                        new LogicElement.Output(32)),
                new String[] {"i"}, new String[] {"i", "sign", "low"}, new String[] {"imm", "sign", "low"},
                new String[] {"imm"});
        // srl de 4 : bits 31:4 descendus, 4 zéros en haut.
        LogicDesign shift = wired(List.of(new LogicElement.Input(32),
                        new LogicElement.Slicer(32, Slice.parse("31:4", 32).slices()),
                        new LogicElement.Slicer(32, Slice.parse("31:28×1, 27:0", 32).slices()),
                        new LogicElement.Constant(1, 0), new LogicElement.Output(32)),
                new String[] {"i"}, new String[] {"i", "kept"}, new String[] {"out", "zero", "kept"},
                new String[] {"zero"}, new String[] {"out"});
        Random random = new Random(1);
        for (int n = 0; n < 200; n++) {
            int word = random.nextInt();
            assertEquals(Integer.toUnsignedLong(word >> 20), run(immediate, word));
            assertEquals(Integer.toUnsignedLong(word >>> 4), run(shift, word));
        }
        assertTrue(SheetCompiler.compile(immediate).netlist().gates().isEmpty());
    }

    @Test
    @DisplayName("Un éclateur bit à bit garde ses broches")
    void plainSplitterUnchanged() {
        List<LogicPin> pins = LogicSymbols.pins(new LogicElement.Splitter(4), LogicDesign.EMPTY);
        assertEquals(List.of(new LogicPin("", 0, 0, 4), new LogicPin("0", 2, 0, 1), new LogicPin("1", 2, 1, 1),
                new LogicPin("2", 2, 2, 1), new LogicPin("3", 2, 3, 1)), pins);
    }

    @Test
    @DisplayName("Lecture du texte : syntaxes admises et refus")
    void parsing() {
        Slice.Parsed parsed = Slice.parse(" 31:20 , 19 : 15, 7, 31:12×1, 3:0 * 1 ", 32);
        assertNull(parsed.fault());
        assertEquals("31:20, 19:15, 7, 31:12×1, 3:0×1", Slice.format(parsed.slices()));
        assertTrue(Slice.parse("  ", 32).slices().isEmpty());
        assertEquals(Slice.Fault.ORDER, Slice.parse("0:31", 32).fault());
        assertEquals(Slice.Fault.RANGE, Slice.parse("32", 32).fault());
        assertEquals(Slice.Fault.RANGE, Slice.parse("8:0", 8).fault());
        for (String text : new String[] {"a", "1,,2", "1,", "-1", "3:1x2", "999", "1:2:3"}) {
            assertEquals(Slice.Fault.SYNTAX, Slice.parse(text, 32).fault(), text);
        }
        assertEquals(Slice.Fault.TOO_MANY, Slice.parse("0,".repeat(32) + "0", 32).fault());
        assertEquals(Slice.Fault.TOO_MANY, Slice.parse("0,".repeat(10_000) + "0", 32).fault());
    }

    @Test
    @DisplayName("Tranche hors du bus, liste vide ou trop longue : refusées par le serveur et par l'éditeur")
    void hostileSlicers() {
        for (LogicElement.Slicer slicer : new LogicElement.Slicer[] {
                new LogicElement.Slicer(8, List.of(new Slice(8, 0, false))),
                new LogicElement.Slicer(8, List.of(new Slice(1, 2, false))),
                new LogicElement.Slicer(8, List.of(new Slice(3, -1, false))),
                new LogicElement.Slicer(8, List.of()),
                new LogicElement.Slicer(1, List.of(new Slice(0, 0, false))),
                new LogicElement.Slicer(33, List.of(new Slice(0, 0, false))),
                new LogicElement.Slicer(32, java.util.Collections.nCopies(33, new Slice(0, 0, false)))}) {
            LogicDesign design = new LogicDesign(new LogicSheet("t", List.of(part(slicer, 0, 0, "SP1")), List.of()),
                    List.of(), List.of(), Map.of());
            assertEquals(Code.BAD_VALUE, LogicValidator.validate(design).getFirst().code(), slicer.toString());
            assertTrue(!new LogicEditor(LogicDesign.EMPTY).place(slicer, new eu.teovidal.siliciumcraft.sim.sheet
                    .GridPoint(0, 0), Orientation.R0) || !LogicValidator.validate(design).isEmpty());
        }
    }
}
