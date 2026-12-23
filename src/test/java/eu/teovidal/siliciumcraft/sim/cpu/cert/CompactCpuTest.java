package eu.teovidal.siliciumcraft.sim.cpu.cert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSession;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/** La preuve : les blocs redessinés avec les nouveaux éléments font la même chose, avec moins de dessin. */
class CompactCpuTest {

    private static final int VECTORS = 200;

    /** Une feuille du plan prise pour circuit principal, prête à simuler. */
    private static final class Bench {
        private final LogicSheet sheet;
        private final CompiledLogic logic;
        private final LogicSession session;

        private Bench(LogicDesign design, String chip) {
            sheet = chip == null ? design.sheet() : design.chip(chip).orElseThrow();
            logic = SheetCompiler.compile(design.withSheet(sheet));
            session = new LogicSession(logic);
        }

        private int width(String ref) {
            return sheet.parts().stream().filter(part -> part.ref().equals(ref)).map(LogicPart::element)
                    .map(element -> element instanceof LogicElement.Input input ? input.width()
                            : ((LogicElement.Output) element).width()).findFirst().orElseThrow();
        }

        private void set(String ref, long value) {
            session.setInput(ref, width(ref), (int) value);
        }

        private void settle() {
            assertTrue(session.advance(10_000_000, 10_000_000), "instable");
        }

        private long read(String ref) {
            LogicPart port = sheet.parts().stream().filter(part -> part.ref().equals(ref)).findFirst().orElseThrow();
            return session.value(logic.wiresAt(port.positionOf(
                    LogicSymbols.pins(port.element(), LogicDesign.EMPTY).getFirst())));
        }
    }

    private static void compare(Bench before, Bench after, Map<String, Long> inputs, List<String> outputs) {
        inputs.forEach((ref, value) -> {
            before.set(ref, value);
            after.set(ref, value);
        });
        before.settle();
        after.settle();
        for (String output : outputs) {
            assertEquals(before.read(output), after.read(output), output + " pour " + inputs);
        }
    }

    @Test
    @DisplayName("Immédiats : mêmes sorties sur des instructions au hasard")
    void immediates() {
        Bench before = new Bench(CpuDesign.build(), "IMMGEN");
        Bench after = new Bench(CpuDesign.buildCompact(), "IMMGEN");
        Random random = new Random(1);
        for (int i = 0; i < VECTORS; i++) {
            // Les cinq formats : chaque sélection de multiplexeur passe par toutes ses valeurs.
            compare(before, after, Map.of("I", (long) random.nextInt(), "RS2", (long) random.nextInt(),
                    "USERS2", (long) (i & 1), "STORE", (long) (i >> 1 & 1), "JAL", (long) (i >> 2 & 1),
                    "AUIPC", (long) (i >> 3 & 1)), List.of("OPERAND", "ADDRIMM", "PCIMM"));
        }
    }

    @Test
    @DisplayName("Banc de registres : mêmes lectures après les mêmes écritures, x0 reste nul")
    void registerFile() {
        Bench before = new Bench(CpuDesign.build(), "RF32");
        Bench after = new Bench(CpuDesign.buildCompact(), "RF32");
        Random random = new Random(2);
        Map<String, Long> idle = Map.of("CLK", 0L, "WE", 0L, "D", 0L, "W", 0L, "RA", 0L, "RB", 0L);
        compare(before, after, idle, List.of("QA", "QB"));
        for (int i = 0; i < 96 + VECTORS; i++) {
            // D'abord chaque registre est écrit, puis des écritures et lectures au hasard.
            long address = i < 32 ? i : random.nextInt(32);
            Map<String, Long> inputs = Map.of("CLK", 0L, "WE", i < 32 || random.nextBoolean() ? 1L : 0L,
                    "D", (long) random.nextInt(), "W", address, "RA", (long) random.nextInt(32),
                    "RB", i % 3 == 0 ? address : random.nextInt(32));
            compare(before, after, inputs, i < 32 ? List.of() : List.of("QA", "QB"));
            compare(before, after, Map.of("CLK", 1L), i < 32 ? List.of() : List.of("QA", "QB"));
        }
        for (long register = 0; register < 32; register++) {
            compare(before, after, Map.of("CLK", 0L, "WE", 0L, "RA", register, "RB", 31 - register),
                    List.of("QA", "QB"));
        }
        after.set("RA", 0);
        after.settle();
        assertEquals(0, after.read("QA"));
    }

    @Test
    @DisplayName("UAL : toutes les opérations, mêmes résultat, somme et branchement")
    void alu() {
        Bench before = new Bench(CpuDesign.aluBlock(false), null);
        Bench after = new Bench(CpuDesign.aluBlock(true), null);
        Random random = new Random(3);
        long[] corners = {0, 1, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 31};
        for (int i = 0; i < 4 * VECTORS; i++) {
            int funct3 = i & 7;
            int kind = i >> 3 & 3; // OP, OPIMM, BRANCH, aucun
            Map<String, Long> inputs = new java.util.LinkedHashMap<>();
            inputs.put("A", i % 5 == 0 ? corners[random.nextInt(corners.length)] : random.nextInt());
            inputs.put("B", i % 7 == 0 ? corners[random.nextInt(corners.length)] : random.nextInt());
            inputs.put("I", (long) (funct3 << 12 | (i >> 5 & 1) << 30));
            inputs.put("OP", kind == 0 ? 1L : 0L);
            inputs.put("OPIMM", kind == 1 ? 1L : 0L);
            inputs.put("BRANCH", kind == 2 ? 1L : 0L);
            for (int f = 0; f < 8; f++) {
                inputs.put("F" + f, f == funct3 ? 1L : 0L);
            }
            compare(before, after, inputs, List.of("R", "SUM", "TAKEN"));
        }
    }

    @Test
    @DisplayName("Le processeur redessiné passe les contrôles et se certifie")
    void certified() {
        LogicDesign design = CpuDesign.buildCompact();
        assertEquals(List.of(), LogicValidator.validate(design));
        assertTrue(CpuPorts.check(design).isEmpty());
        assertEquals(DieReport.MAX_PINS, DieReport.of(design).pins());
        CertificationRun run = new CertificationRun(design, Lithography.T2, 1, Checkpoint.START);
        CertificationReport report = run.advance(Integer.MAX_VALUE).orElseThrow();
        assertInstanceOf(CertificationReport.Certified.class, report, report::toString);
        System.out.printf("compact : période %d ps, %d transistors (avant : %d)%n", run.periodPs(),
                DieReport.of(design).transistors(), DieReport.of(CpuDesign.build()).transistors());
    }

    /** Pièces et segments des feuilles d'un bloc, chaque feuille comptée une fois : ce que le joueur dessine. */
    private static void measure(String block, LogicDesign design, List<String> roots) {
        Set<LogicSheet> sheets = new LinkedHashSet<>();
        List<LogicSheet> todo = new ArrayList<>(roots.stream()
                .map(name -> name == null ? design.sheet() : design.chip(name).orElseThrow()).toList());
        while (!todo.isEmpty()) {
            LogicSheet sheet = todo.removeLast();
            if (sheets.add(sheet)) {
                for (LogicPart part : sheet.parts()) {
                    if (part.element() instanceof LogicElement.Chip chip) {
                        todo.add(design.chip(chip.sheetName()).orElseThrow());
                    }
                }
            }
        }
        System.out.printf("MESURE %-18s feuilles %2d, pièces %5d, segments %5d%n", block, sheets.size(),
                sheets.stream().mapToInt(sheet -> sheet.parts().size()).sum(),
                sheets.stream().mapToInt(sheet -> sheet.wires().size()).sum());
    }

    @Test
    @DisplayName("Mesures avant et après")
    void measures() {
        for (boolean compact : new boolean[] {false, true}) {
            LogicDesign cpu = compact ? CpuDesign.buildCompact() : CpuDesign.build();
            String when = compact ? " après" : " avant";
            measure("RF32" + when, cpu, List.of("RF32"));
            measure("IMMGEN" + when, cpu, List.of("IMMGEN"));
            measure("UAL" + when, CpuDesign.aluBlock(compact), java.util.Collections.singletonList(null));
            measure("processeur" + when, cpu, java.util.Collections.singletonList(null));
        }
    }
}
