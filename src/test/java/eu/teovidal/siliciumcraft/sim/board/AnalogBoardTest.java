package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Cartes analogiques : redstone, oscillateur, composants grillés, sauvegarde et budget. */
class AnalogBoardTest {

    /** Largement assez pour finir chaque tick, en microsecondes. */
    private static final int PLENTY_US = 5_000_000;

    private static Part part(String kind, String ref, int x, int y, Map<String, Double> values) {
        return new Part(kind, x, y, Orientation.R0, ref, values);
    }

    private static Part part(String kind, String ref, int x, int y) {
        return part(kind, ref, x, y, Map.of());
    }

    private static SchematicDesign design(List<Part> parts, WireSegment... wires) {
        return new SchematicDesign("test", "CMOS", parts, List.of(wires), List.of());
    }

    /** A ──[ R ]──●── Y, avec C de ● à la masse. */
    private static List<Part> lowPass(double ohms, double farads) {
        return List.of(part("input", "A", 0, 0), part("resistor", "R1", 2, 0, Map.of("ohms", ohms)),
                part("capacitor", "C1", 6, 0, Map.of("farads", farads)), part("output", "Y", 4, 0),
                part("ground", "GND", 8, 0));
    }

    private static BoardDesign.Analog board(SchematicDesign design) {
        return new BoardDesign.Analog(design,
                Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    private static AnalogBoard start(BoardDesign.Analog design) {
        AnalogBoard board = CompiledAnalogBoard.compile(design.design()).start(design.pinout());
        board.setVcc(5.0);
        return board;
    }

    private static BoardFace face(BoardDesign design, String port) {
        return design.pinout().slots().get(port).face();
    }

    @Test
    @DisplayName("Filtre RC : la redstone 15 charge C à 5 V avec τ = 0,1 s, puis la carte s'endort")
    void redstoneChargesACapacitor() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-4)));
        AnalogBoard board = start(design);
        board.setRedstone(face(design, "A"), 15);
        for (int tick = 1; tick <= 20; tick++) {
            BoardStep step = board.tick(PLENTY_US);
            assertEquals(Board.TICK_PS, step.simulatedPs());
            double exactV = 5.0 * -Math.expm1(-tick * Board.TICK_S / 0.105); // 1 kΩ + 50 Ω de la source
            assertEquals(exactV, board.save().values().getFirst(), 0.05, "tick " + tick);
            assertEquals(3.0 * exactV, board.redstone(face(design, "Y")), 0.75, "niveau au tick " + tick);
        }
        for (int tick = 0; tick < 60; tick++) {
            board.tick(PLENTY_US);
        }
        BoardStep asleep = board.tick(PLENTY_US);
        assertEquals(1, asleep.spent());
        assertFalse(asleep.changed());
        assertEquals(Board.TICK_PS, asleep.simulatedPs());

        board.setRedstone(face(design, "A"), 6); // 2 V : la carte se réveille
        for (int tick = 0; tick < 40; tick++) {
            board.tick(PLENTY_US);
        }
        assertEquals(6, board.redstone(face(design, "Y")));
        assertEquals(Board.TICK_PS, board.tick(PLENTY_US).simulatedPs());
    }

    /*
     * Multivibrateur astable : deux NPN qui se bloquent l'un l'autre par C1 et C2.
     * Référence : src/test/resources/ltspice/tr3-astable.asc, T = 0,6796 s (mesurée sur 9 périodes).
     * La méthode de Gear y est indispensable : celle des trapèzes, par défaut, oscille à chaque front.
     */
    private static SchematicDesign astable() {
        return astable(1.0e-5);
    }

    private static SchematicDesign astable(double farads) {
        Map<String, Double> collector = Map.of("ohms", 1.0e3);
        Map<String, Double> base = Map.of("ohms", 4.7e4);
        Map<String, Double> coupling = Map.of("farads", farads);
        return design(List.of(
                part("npn", "Q1", 0, 0), part("npn", "Q2", 20, 0),
                part("ground", "GND", 1, 2), part("ground", "GND", 21, 2),
                part("resistor", "R1", 3, -2, collector), part("supply", "VCC", 5, -2),
                part("resistor", "R2", 23, -2, collector), part("supply", "VCC", 25, -2),
                part("resistor", "R3", -4, 3, base), part("supply", "VCC", -6, 3),
                part("resistor", "R4", 16, 3, base), part("supply", "VCC", 14, 3),
                part("capacitor", "C1", 10, -6, coupling), part("capacitor", "C2", -8, -9, coupling),
                part("output", "Y", 21, -2)),
                new WireSegment(1, -2, 1, -6), new WireSegment(1, -6, 8, -6),
                new WireSegment(12, -6, 18, -6), new WireSegment(18, -6, 18, 0),
                new WireSegment(18, 0, 18, 3), new WireSegment(21, -2, 21, -9),
                new WireSegment(21, -9, -6, -9), new WireSegment(-10, -9, -10, 0),
                new WireSegment(-10, 0, -2, 0), new WireSegment(-2, 0, -2, 3));
    }

    @Test
    @DisplayName("Multivibrateur astable : démarre seul, même période que LTspice à 1 %")
    void astableOscillates() {
        BoardDesign.Analog design = board(astable());
        AnalogBoard board = start(design);
        List<Integer> risingTicks = new ArrayList<>();
        int last = 15;
        for (int tick = 0; tick < 400; tick++) { // 20 s
            assertEquals(Board.TICK_PS, board.tick(PLENTY_US).simulatedPs());
            int level = board.redstone(face(design, "Y"));
            if (level >= 8 && last < 8) {
                risingTicks.add(tick);
            }
            last = level;
        }
        assertTrue(risingTicks.size() >= 25, "fronts : " + risingTicks);
        double periodS = (risingTicks.getLast() - risingTicks.get(2)) * Board.TICK_S
                / (risingTicks.size() - 3);
        assertEquals(0.6796, periodS, 0.6796 * 0.01);
    }

    /** 1 Ω sur VCC (25 W pour 1/4 W), à côté d'un filtre RC. */
    private static SchematicDesign overloaded() {
        List<Part> parts = new ArrayList<>(lowPass(1.0e3, 1.0e-4));
        parts.add(part("supply", "VCC", 0, 10));
        parts.add(part("resistor", "R2", 2, 10, Map.of("ohms", 1.0)));
        parts.add(part("ground", "GND", 4, 10));
        parts.add(part("resistor", "R3", 2, 20, Map.of("ohms", 1.0e3)));
        parts.add(part("supply", "VCC", 0, 20));
        parts.add(part("ground", "GND", 4, 20));
        return design(parts);
    }

    @Test
    @DisplayName("Un composant grillé disparaît, le reste continue, et l'état sauvegardé suit le plan")
    void burntPartsAreRemoved() {
        BoardDesign.Analog design = board(overloaded());
        AnalogBoard board = start(design);
        board.setRedstone(face(design, "A"), 15);
        board.tick(PLENTY_US);
        assertEquals(25.045, board.takePowerW(), 0.01); // dont 20 mW pris par l'entrée A pour charger C1

        List<Part> burnt = List.of();
        int ticks = 1;
        for (; burnt.isEmpty() && ticks < 100; ticks++) {
            board.tick(PLENTY_US);
            burnt = board.takeBurnt();
        }
        assertEquals(List.of("R2"), burnt.stream().map(Part::ref).toList());
        // x(t) = c·(1 − exp(−t/τ)) = 2 avec c = 100 et τ = 14 s : t = 0,283 s.
        assertEquals(0.283, ticks * Board.TICK_S, 0.06);
        assertTrue(board.takeBurnt().isEmpty(), "annoncé une seule fois");

        board.takePowerW();
        board.setRedstone(face(design, "A"), 0);
        board.tick(PLENTY_US);
        assertEquals(0.025, board.takePowerW(), 1.0e-4); // il reste 1 kΩ sous 5 V

        BoardDesign.Analog repaired = design.without(burnt);
        assertEquals(design.design().parts().size() - 1, repaired.design().parts().size());
        AnalogBoard reloaded = CompiledAnalogBoard.compile(repaired.design())
                .resume(repaired.pinout(), board.save());
        assertEquals(board.save(), reloaded.save());
    }

    @Test
    @DisplayName("Une charge branchée sur une entrée de redstone consomme sur la carte, éveillée ou endormie")
    void inputsAreNotFreeEnergy() {
        BoardDesign.Analog design = board(design(List.of(part("input", "A", 0, 0),
                part("resistor", "R1", 2, 0, Map.of("ohms", 950.0)), part("ground", "GND", 4, 0))));
        AnalogBoard board = start(design);
        for (int level : new int[] {15, 0}) {
            board.setRedstone(face(design, "A"), level);
            for (int tick = 0; tick < 3; tick++) {
                board.tick(PLENTY_US);
                // 5 V sur 950 Ω et les 50 Ω de la sortie qui pilote : 25 mW.
                assertEquals(level == 15 ? 0.025 : 0.0, board.takePowerW(), 1.0e-6);
            }
        }
    }

    @Test
    @DisplayName("Reprise : la carte rechargée continue exactement la charge du condensateur")
    void resumesWhereItStopped() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-4)));
        AnalogBoard board = start(design);
        board.setRedstone(face(design, "A"), 15);
        board.tick(PLENTY_US);
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(design.design());
        AnalogBoard resumed = compiled.resume(design.pinout(), board.save());
        resumed.setVcc(5.0);
        resumed.setRedstone(face(design, "A"), 15);
        for (int tick = 0; tick < 5; tick++) {
            board.tick(PLENTY_US);
            resumed.tick(PLENTY_US);
        }
        assertEquals(board.save().values().getFirst(), resumed.save().values().getFirst(), 0.01);

        for (List<Double> wrong : List.of(List.<Double>of(), List.of(1.0, 2.0), List.of(Double.NaN))) {
            assertThrows(IllegalArgumentException.class,
                    () -> compiled.resume(design.pinout(), new BoardState.Analog(wrong, List.of(0.0, 0.0))), wrong.toString());
        }
    }

    @Test
    @DisplayName("Budget épuisé : la carte simule moins de temps, sans se tromper")
    void slowsDownWithinItsBudget() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-6)));
        long[] nowNs = {0};
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(design.design());
        AnalogBoard board = new AnalogBoard(compiled.circuit(), compiled.ports(), design.pinout(),
                () -> nowNs[0] += 100_000); // chaque regard sur l'horloge « dure » 100 µs
        board.setVcc(5.0);
        board.setRedstone(face(design, "A"), 15);
        BoardStep step = board.tick(1_000);
        assertTrue(step.late());
        assertTrue(step.simulatedPs() > 0 && step.simulatedPs() < Board.TICK_PS, step.toString());
        assertTrue(step.spent() >= 1_000 && step.spent() < 1_500, step.toString());
        double exactV = 5.0 * -Math.expm1(-step.simulatedPs() * 1.0e-12 / 1.05e-3);
        assertEquals(exactV, board.save().values().getFirst(), 0.05);
    }

    /**
     * L'appel de courant de C9 surcharge R9 dix fois, mais pendant 1 ms seulement. Étirer cette pointe sur le
     * temps réel d'une carte 5 000 fois trop lente détruirait un composant sain.
     */
    @Test
    @DisplayName("Carte trop lente : un appel de courant au démarrage ne grille rien")
    void slowBoardSparesHealthyParts() {
        SchematicDesign oscillator = astable(1.0e-9); // période : 68 µs
        List<Part> parts = new ArrayList<>(oscillator.parts());
        parts.add(part("supply", "VCC", 40, 10));
        parts.add(part("resistor", "R9", 42, 10, Map.of("ohms", 10.0)));
        parts.add(part("capacitor", "C9", 46, 10, Map.of("farads", 1.0e-4)));
        parts.add(part("ground", "GND", 48, 10));
        BoardDesign.Analog design = board(design(parts, oscillator.wires().toArray(WireSegment[]::new)));
        long[] nowNs = {0};
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(design.design());
        AnalogBoard board = new AnalogBoard(compiled.circuit(), compiled.ports(), design.pinout(),
                () -> nowNs[0] += 100_000); // un pas « dure » 100 µs : environ 10 µs simulées par tick
        board.setVcc(5.0);
        for (int tick = 0; tick < 300; tick++) { // 15 s
            assertTrue(board.tick(5_000).late());
            assertEquals(List.of(), board.takeBurnt());
        }
    }

    @Test
    @DisplayName("Entrée de bus : 0, 1, indéterminé (VCC/2) et débranchée")
    void readsABus() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-7)));
        AnalogBoard board = start(design);
        BoardFace in = face(design, "A");
        board.setRedstone(in, 15);
        for (Map.Entry<BusWord, Double> expected : Map.of(new BusWord(1, 0, 0), 0.0,
                new BusWord(0, 1, 0), 5.0, new BusWord(1, 1, 0), 2.5, BusWord.NONE, 5.0).entrySet()) {
            board.setBus(in, expected.getKey());
            board.tick(PLENTY_US);
            assertEquals(expected.getValue(), board.save().values().getFirst(), 0.02,
                    expected.getKey().toString());
        }
    }

    @Test
    @DisplayName("Carte passive au repos : elle lâche le bus quand on la coupe")
    void sleepingBoardReleasesTheBusWithoutPower() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-7)));
        AnalogBoard board = start(design);
        board.setBus(face(design, "A"), new BusWord(1, 0, 0));
        for (int tick = 0; tick < 5; tick++) {
            board.tick(PLENTY_US);
        }
        assertEquals(new BusWord(1, 0, 0), board.bus(face(design, "Y")));

        board.setVcc(0.0);
        board.tick(PLENTY_US);
        assertEquals(BusWord.NONE, board.bus(face(design, "Y")));
    }

    @Test
    @DisplayName("Refus : pas de masse, VCC à la masse. Un nœud en l'air est accepté")
    void refusesImpossibleCircuits() {
        assertRefused(ErcIssue.Code.NO_GROUND, part("resistor", "R1", 2, 0), part("supply", "VCC", 0, 0));
        assertRefused(ErcIssue.Code.SHORTED_PORTS, part("ground", "GND", 0, 0), part("supply", "VCC", 0, 0),
                part("resistor", "R1", 2, 0));
        AnalogBoard floating = start(board(design(List.of(part("ground", "GND", 0, 0),
                part("resistor", "R1", 2, 0), part("nmos", "M1", 20, 0), part("output", "Y", 21, -2)))));
        assertFalse(floating.tick(PLENTY_US).late());
    }

    private static void assertRefused(ErcIssue.Code expected, Part... parts) {
        ErcException refused = assertThrows(ErcException.class,
                () -> CompiledAnalogBoard.compile(design(List.of(parts))));
        assertEquals(expected, refused.issue().code());
    }

    @Test
    @DisplayName("Du pF au farad : l'astable avance toujours, même si la carte doit ralentir")
    void neverFreezesOnExtremeValues() {
        for (double farads : new double[] {1.0e-11, 1.0e-9, 1.0e-6, 1.0e-3, 1.0}) {
            BoardDesign.Analog design = board(astable(farads));
            AnalogBoard board = start(design);
            for (int tick = 0; tick < 5; tick++) {
                assertTrue(board.tick(20_000).simulatedPs() > 1_000, farads + " F, tick " + tick);
            }
        }
    }

    @Test
    @DisplayName("L'échauffement est sauvegardé : recharger la carte ne sauve pas un composant")
    void heatSurvivesAReload() {
        BoardDesign.Analog design = board(overloaded());
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(design.design());
        AnalogBoard board = compiled.start(design.pinout());
        int ticks = 0;
        for (List<Part> burnt = List.of(); burnt.isEmpty() && ticks < 100; ticks++) {
            board.setVcc(5.0);
            assertTrue(board.tick(PLENTY_US).changed(), "à sauvegarder, au tick " + ticks);
            burnt = board.takeBurnt();
            board = compiled.resume(design.pinout(), burnt.isEmpty() ? board.save()
                    : new BoardState.Analog(List.of(0.0), List.of(0.0, 0.0, 0.0, 0.0)));
        }
        assertEquals(0.283, ticks * Board.TICK_S, 0.06);
    }

    @Test
    @DisplayName("Une carte en panne n'arrête pas les autres")
    void oneFailureDoesNotStopTheOthers() {
        BoardDesign.Analog design = board(design(lowPass(1.0e3, 1.0e-6)));
        AnalogBoard healthy = start(design);
        AnalogBoard broken = new AnalogBoard(CompiledAnalogBoard.compile(design.design()).circuit(),
                BoardPort.of(design.design()), design.pinout(), () -> {
                    throw new IllegalStateException("panne d'horloge");
                });
        BoardStep[] steps = new BoardScheduler().tick(List.of(broken, healthy), PLENTY_US);
        assertEquals("panne d'horloge", steps[0].failure().getMessage());
        assertEquals(Board.TICK_PS, steps[1].simulatedPs());
    }
}
