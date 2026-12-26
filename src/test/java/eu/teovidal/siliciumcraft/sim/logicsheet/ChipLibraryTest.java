package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Import d'un plan comme puce, et garde-fous de compilation. */
class ChipLibraryTest {

    private static final GateModel NOT = new GateModel(new UUID(0, 1), "NOT", GateType.NOT, 1,
            GateSpecs.combinational(10_000, 0, 0, 50), Bom.EMPTY);

    private static LogicPart part(String ref, LogicElement element, int x, int y) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static LogicDesign design(LogicSheet main, LogicSheet... chips) {
        return new LogicDesign(main, List.of(chips), List.of(NOT), Map.of());
    }

    /** A → NOT → Y ; {@code outputX} change le dessin sans changer la fonction. */
    private static LogicSheet inverter(String name, int outputX) {
        return new LogicSheet(name, List.of(
                part("A", new LogicElement.Input(1), 0, 0),
                part("U1", new LogicElement.Gate(NOT.id()), 10, 0),
                part("Y", new LogicElement.Output(1), outputX, 0)),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(13, 0, outputX, 0)));
    }

    /** Une feuille qui ne contient que des puces, sans fil. */
    private static LogicSheet holding(String name, String... chipNames) {
        List<LogicPart> parts = new ArrayList<>();
        for (int i = 0; i < chipNames.length; i++) {
            parts.add(part("X" + i, new LogicElement.Chip(chipNames[i]), 0, 10 * i));
        }
        return new LogicSheet(name, parts, List.of());
    }

    private static Code refusal(LogicDesign target, LogicDesign imported) {
        return assertThrows(ErcException.class, () -> ChipLibrary.importChip(target, imported))
                .issue().code();
    }

    @Test
    @DisplayName("La feuille importée devient une puce utilisable, sans doublon au second import")
    void importsAsChip() {
        LogicDesign imported = design(inverter("INV", 20));
        ChipLibrary.Import first = ChipLibrary.importChip(LogicDesign.EMPTY, imported);
        ChipLibrary.Import second = ChipLibrary.importChip(first.design(), imported);

        assertEquals("INV", second.chipName());
        assertEquals(first.design(), second.design());
        assertEquals(List.of(NOT), second.design().gateModels());
        LogicDesign used = second.design().withSheet(new LogicSheet("top", List.of(
                part("A", new LogicElement.Input(1), -10, 0),
                part("X", new LogicElement.Chip("INV"), 0, 0)),
                List.of(new WireSegment(-10, 0, -3, 0))));
        assertEquals(List.of(), LogicValidator.verify(used));
    }

    @Test
    @DisplayName("Puce de même nom mais différente : renommée partout où elle sert, une seule fois")
    void renamesConflicts() {
        LogicDesign target = design(holding("top"), inverter("ALU", 20));
        LogicDesign imported = design(holding("CPU", "ALU", "ALU"), inverter("ALU", 30));

        LogicDesign merged = ChipLibrary.importChip(target, imported).design();

        assertEquals(inverter("ALU", 20), merged.chip("ALU").orElseThrow());
        assertEquals(inverter("ALU_2", 30), merged.chip("ALU_2").orElseThrow());
        assertEquals(holding("CPU", "ALU_2", "ALU_2"), merged.chip("CPU").orElseThrow());
        assertEquals(merged, ChipLibrary.importChip(merged, imported).design());
    }

    @Test
    @DisplayName("Un nom déjà long est raccourci pour recevoir son suffixe")
    void keepsNamesShort() {
        String name = "x".repeat(LogicLimits.MAX_NAME_LENGTH);
        LogicDesign target = design(holding("top"), inverter(name, 20));

        String chip = ChipLibrary.importChip(target, design(inverter(name, 30))).chipName();

        assertEquals("x".repeat(LogicLimits.MAX_NAME_LENGTH - 2) + "_2", chip);
    }

    @Test
    @DisplayName("Refus : sans nom, horloge, récursion, puce absente, porte contradictoire, trop grand")
    void refuses() {
        LogicDesign empty = LogicDesign.EMPTY;
        assertEquals(Code.BAD_NAME, refusal(empty, design(inverter("", 20))));
        LogicSheet clocked = new LogicSheet("H", List.of(part("H", new LogicElement.Clock(5), 0, 0)),
                List.of());
        assertEquals(Code.BAD_VALUE, refusal(empty, design(clocked)));
        assertEquals(Code.BAD_CIRCUIT,
                refusal(empty, design(holding("M", "a"), holding("a", "b"), holding("b", "a"))));
        assertEquals(Code.UNKNOWN_KIND, refusal(empty, design(holding("M", "absente"))));

        GateModel forged = new GateModel(NOT.id(), "NOT", NOT.type(), 1,
                GateSpecs.combinational(1, 0, 0, 50), Bom.EMPTY);
        assertEquals(Code.BAD_VALUE, refusal(design(holding("top")),
                new LogicDesign(inverter("INV", 20), List.of(), List.of(forged), Map.of())));

        LogicSheet[] full = new LogicSheet[LogicLimits.MAX_CHIPS];
        for (int i = 0; i < full.length; i++) {
            full[i] = inverter("c" + i, 20);
        }
        assertEquals(Code.TOO_LARGE, refusal(design(holding("top"), full), design(inverter("new", 20))));

        LogicSheet[] deep = new LogicSheet[31];
        deep[0] = inverter("d0", 20);
        for (int i = 1; i < deep.length; i++) {
            deep[i] = holding("d" + i, "d" + (i - 1));
        }
        assertEquals(Code.TOO_LARGE, refusal(empty, design(holding("M", "d30"), deep)));
    }

    @Test
    @DisplayName("Compilation : un petit plan aux milliers de broches est refusé avant de tout créer")
    void refusesExplodingPinCount() {
        List<LogicPart> ports = new ArrayList<>();
        for (int i = 0; i < 512; i++) {
            ports.add(part("o" + i, new LogicElement.Output(32), i % 16 * 4, -512 + i / 16 * 4));
        }
        List<LogicPart> uses = new ArrayList<>();
        for (int i = 0; i < 512; i++) {
            uses.add(part("u" + i, new LogicElement.Chip("big"), -500 + i % 32 * 10, -500 + i / 32 * 4));
        }
        LogicDesign bomb = design(new LogicSheet("t", uses, List.of()),
                new LogicSheet("big", ports, List.of()));

        assertTrue(LogicValidator.verify(bomb).stream().anyMatch(issue -> issue.code() == Code.TOO_LARGE));
    }

    @Test
    @DisplayName("Une horloge au repère numérique ne gêne pas les fils internes")
    void numericClockRef() {
        LogicSheet sheet = new LogicSheet("h", List.of(
                part("0", new LogicElement.Clock(5), 0, 0),
                part("1", new LogicElement.Gate(NOT.id()), 10, 0),
                part("2", new LogicElement.Gate(NOT.id()), 10, 10)),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(7, 0, 7, 10)));

        assertEquals(List.of(), LogicValidator.verify(design(sheet)));
    }
}
