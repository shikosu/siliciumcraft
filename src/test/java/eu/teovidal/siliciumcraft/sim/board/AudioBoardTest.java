package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Carte audio : rails ±12 V, AOP audio, puissance, extinction et reprise. */
class AudioBoardTest {

    private static final int PLENTY_US = 5_000_000;

    /**
     * Schéma décrit par ses équipotentielles : « 0 » la masse, « VCC » et « VEE » les rails, « &gt;A » l'entrée
     * A, tout autre nom une sortie.
     */
    private static final class Netlist {
        private final List<Part> parts = new ArrayList<>();
        private int column;

        Netlist add(String kind, String ref, Map<String, Double> values, String... nets) {
            Part part = new Part(kind, column, 0, Orientation.R0, ref, values);
            column += 12;
            parts.add(part);
            List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
            assertEquals(pins.size(), nets.length, ref);
            for (int i = 0; i < nets.length; i++) {
                GridPoint at = part.positionOf(pins.get(i));
                String net = nets[i];
                String label = switch (net) {
                    case "0" -> "ground";
                    case "VCC" -> "supply";
                    case "VEE" -> "supply_negative";
                    default -> net.startsWith(">") ? "input" : "output";
                };
                parts.add(new Part(label, at.x(), at.y(), Orientation.R0,
                        label.equals("ground") ? "GND" : net.replace(">", ""), Map.of()));
            }
            return this;
        }

        SchematicDesign design() {
            return new SchematicDesign("test", "AUDIO", parts, List.of(), List.of());
        }
    }

    private static final class Running {
        private final BoardDesign.Analog plan;
        private final CompiledAnalogBoard compiled;
        private AnalogBoard board;

        private Running(SchematicDesign design) {
            plan = new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
            compiled = CompiledAnalogBoard.compile(design);
            board = compiled.start(plan.pinout());
            power(12.0);
        }

        void power(double gridV) {
            board.setVcc(plan.supply().outputV(gridV));
        }

        BoardFace face(String port) {
            return plan.pinout().slots().get(port).face();
        }

        int output(String port) {
            return board.redstone(face(port));
        }

        String bus(String port) {
            return board.bus(face(port)).text(0, 1);
        }

        void run(int ticks) {
            for (int i = 0; i < ticks; i++) {
                assertEquals(Board.TICK_PS, board.tick(PLENTY_US).simulatedPs(), 1_000.0);
            }
        }

        /** @return la puissance moyenne des ticks qui suivent, en watts */
        double powerW(int ticks) {
            board.takePowerW();
            run(ticks);
            return board.takePowerW();
        }
    }

    @Test
    @DisplayName("Contrats de l'alimentation audio : 12 V dès 9 V, coupure au-delà de 26 V, rendement 84 %")
    void supply() {
        BoardSupply audio = BoardSupply.AUDIO_12V;
        assertEquals(audio, Technology.byName("AUDIO").orElseThrow().supply());
        assertTrue(Technology.AUDIO.gates().isEmpty());
        assertTrue(audio.hasNegativeRail());
        for (BoardSupply other : BoardSupply.values()) {
            assertEquals(other == audio, other.hasNegativeRail());
        }
        assertEquals(12.0, audio.outputV(9.0));
        assertEquals(12.0, audio.outputV(24.0));
        assertEquals(12.0, audio.outputV(26.0));
        assertEquals(0.0, audio.outputV(26.1));
        assertEquals(6.0, audio.outputV(4.5), 1.0e-12);
        assertEquals(0.0, audio.outputV(0.0));
        for (double gridV : new double[] {12.0, 24.0}) {
            assertEquals(0.84, 12.0 / (gridV * gridV / audio.inputOhm(gridV, 12.0)), 0.001, gridV + " V");
            assertEquals(0.96, gridV * gridV / audio.inputOhm(gridV, 0.0), 1.0e-12, gridV + " V");
        }
        // Sous 9 V, la consommation à vide suit le carré de la tension : 0,24 W à 4,5 V.
        assertEquals(0.24, 4.5 * 4.5 / audio.inputOhm(4.5, 0.0), 1.0e-12);
        assertTrue(audio.inputOhm(0.0, 0.0) > 0.0 && Double.isFinite(audio.inputOhm(0.0, 0.0)));
        assertEquals(5.0, audio.signalV(12.0));
        assertEquals(3.0, audio.signalV(3.0));
        assertEquals(0.0, audio.signalV(0.0));
        assertEquals(10.8, audio.minVccV(), 1.0e-12);
        assertEquals(0.0, audio.heaterV(12.0));
    }

    @Test
    @DisplayName("Rails de la carte : +12 V et −12 V sous 100 mA")
    void rails() {
        BoardCircuit circuit = CompiledAnalogBoard.compile(new Netlist()
                .add("resistor", "R1", Map.of("ohms", 120.0), "VCC", "0")
                .add("resistor", "R2", Map.of("ohms", 120.0), "VEE", "0").design()).circuit();
        assertEquals(2, circuit.rails().size());
        AdaptiveSolver solver = new AdaptiveSolver(circuit.circuit().nodeCount(),
                circuit.circuit().components(), Board.TICK_S);
        circuit.rails().forEach(rail -> solver.replace(rail.index(),
                circuit.supply().railSource(rail.node(), rail.negative(), 12.0, 12.0, 0.0)));
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        solver.step(Board.TICK_S, result);
        for (BoardCircuit.Rail rail : circuit.rails()) {
            assertEquals(rail.negative() ? -12.0 : 12.0, result.solution().voltage(rail.node()), 0.02);
        }
    }

    @Test
    @DisplayName("Rails de la carte : 500 mA disponibles à plus de 11,8 V chacun")
    void nominalCurrent() {
        BoardCircuit circuit = CompiledAnalogBoard.compile(new Netlist()
                .add("resistor", "R1", Map.of("ohms", 23.6), "VCC", "0")
                .add("resistor", "R2", Map.of("ohms", 23.6), "VEE", "0").design()).circuit();
        AdaptiveSolver solver = new AdaptiveSolver(circuit.circuit().nodeCount(),
                circuit.circuit().components(), Board.TICK_S);
        circuit.rails().forEach(rail -> solver.replace(rail.index(),
                circuit.supply().railSource(rail.node(), rail.negative(), 12.0, 12.0, 0.0)));
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        solver.step(Board.TICK_S, result);
        for (BoardCircuit.Rail rail : circuit.rails()) {
            double volts = Math.abs(result.solution().voltage(rail.node()));
            assertTrue(volts > 11.8, "V = " + volts);
            assertTrue(volts / 23.6 >= 0.5, "I = " + volts / 23.6);
        }
    }

    @Test
    @DisplayName("Haut-parleur entre VCC et la masse : 2,42 W, grille vers 8 à 9 s, et la carte continue")
    void speakerOnRailBurns() {
        Running card = new Running(new Netlist()
                .add("speaker", "LS1", Map.of(), "VCC", "0")
                .add("resistor", "R1", Map.of("ohms", 3.0e4), "VCC", "Y")
                .add("resistor", "R2", Map.of("ohms", 1.0e4), "Y", "0").design());
        assertEquals(2.42, card.powerW(10), 0.01);
        assertEquals(3, card.output("Y"), "VCC effondrée à 4,4 V : Y = 1,1 V");
        int ticks = 10;
        List<Part> burnt = List.of();
        while (burnt.isEmpty() && ticks < 400) {
            card.run(1);
            ticks++;
            burnt = card.board.takeBurnt();
        }
        assertEquals(List.of("LS1"), burnt.stream().map(Part::ref).toList());
        double atS = ticks * Board.TICK_S;
        // x = 2,42·(1 − e^(−t/5 s)) atteint 2 à t = 8,76 s.
        assertTrue(atS > 8.0 && atS < 9.5, "grillé à " + atS + " s");
        card.run(3);
        assertEquals(9, card.output("Y"), "VCC revenue : Y = 3 V");
        assertTrue(card.powerW(5) < 0.01);
    }

    @Test
    @DisplayName("Oscillateur TL072 sur une carte au ralenti : 303,4 Hz en temps simulé, à 1 %")
    void slowOscillatorKeepsItsFrequency() {
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(new Netlist()
                .add("capacitor", "C1", Map.of("farads", 1.0e-7), "N", "0") // premier état sauvegardé
                .add("op_amp_audio", "U1", Map.of(), "P", "N", "Y", "VCC", "VEE")
                .add("resistor", "R1", Map.of("ohms", 1.0e5), "Y", "P")
                .add("resistor", "R2", Map.of("ohms", 1.0e5), "P", "0")
                .add("resistor", "R3", Map.of("ohms", 1.5e4), "Y", "N")
                .add("resistor", "R4", Map.of("ohms", 1.0e4), "Y", "0").design());
        long[] nowNs = {0};
        // Chaque lecture de l'horloge « dure » 10 µs : avec 10 µs de budget, un seul pas par tick.
        AnalogBoard board = new AnalogBoard(compiled.circuit(), compiled.ports(),
                Pinout.EMPTY.complete(compiled.ports()).orElseThrow(), () -> nowNs[0] += 10_000);
        board.setVcc(12.0);
        double timeS = 0.0;
        double beforeV = 0.0;
        List<Double> rises = new ArrayList<>();
        for (int tick = 0; tick < 100_000 && rises.size() < 8; tick++) {
            BoardStep step = board.tick(10);
            double stepS = step.simulatedPs() * 1.0e-12;
            assertTrue(step.late() && stepS < Board.TICK_S, "la carte n'est pas au ralenti");
            double volts = board.save().values().getFirst();
            if (beforeV < 0.0 && volts >= 0.0) {
                rises.add(timeS + stepS * -beforeV / (volts - beforeV));
            }
            timeS += stepS;
            beforeV = volts;
        }
        assertEquals(8, rises.size(), "l'oscillateur ne démarre pas");
        // La première montée part du démarrage : on mesure à partir de la deuxième.
        double frequencyHz = 6.0 / (rises.get(7) - rises.get(1));
        assertEquals(303.404, frequencyHz, 3.0, "LTspice tr9");
    }

    @Test
    @DisplayName("Carte audio au repos : elle s'endort et garde sa sortie")
    void idleBoardSleeps() {
        Running card = new Running(new Netlist()
                .add("op_amp_audio", "U1", Map.of(), "A2", "Y", "Y", "VCC", "VEE")
                .add("resistor", "R1", Map.of("ohms", 1.0), ">A", "A2")
                .add("resistor", "R2", Map.of("ohms", 1.0e4), "Y", "0").design());
        card.board.setRedstone(card.face("A"), 9);
        card.run(40);
        double powerW = card.powerW(1);
        for (int i = 0; i < 20; i++) {
            BoardStep step = card.board.tick(PLENTY_US);
            assertEquals(1, step.spent(), "réveillée");
            assertEquals(Board.TICK_PS, step.simulatedPs());
            assertTrue(!step.changed() && !step.late());
        }
        assertEquals(9, card.output("Y"));
        assertEquals(powerW, card.board.takePowerW(), 1.0e-6);
        card.board.setRedstone(card.face("A"), 3);
        card.run(3);
        assertEquals(3, card.output("Y"), "ne se réveille pas");
    }

    @Test
    @DisplayName("Puissance : les deux rails sont comptés, et plus rien une fois éteinte")
    void power() {
        Running both = new Running(new Netlist()
                .add("resistor", "R1", Map.of("ohms", 1.0e3), "VCC", "0")
                .add("resistor", "R2", Map.of("ohms", 1.0e3), "VEE", "0").design());
        assertEquals(0.288, both.powerW(5), 0.002);
        Running negative = new Running(new Netlist()
                .add("resistor", "R2", Map.of("ohms", 1.0e3), "VEE", "0").design());
        assertEquals(0.144, negative.powerW(5), 0.001);
        both.power(0.0);
        both.run(3);
        assertEquals(0.0, both.powerW(5), 1.0e-6);
        both.power(12.0);
        assertEquals(0.288, both.powerW(5), 0.002);
    }

    /** Amplificateur inverseur à AOP audio : Y = −Rf / Rin × rail d'entrée. */
    private static SchematicDesign inverter(String from, double inputOhm) {
        return new Netlist()
                .add("op_amp_audio", "U1", Map.of(), "0", "N", "Y", "VCC", "VEE")
                .add("resistor", "R1", Map.of("ohms", inputOhm), from, "N")
                .add("resistor", "R2", Map.of("ohms", 1.0e4), "N", "Y").design();
    }

    @Test
    @DisplayName("Amplificateur inverseur : +4 V lu 12 en redstone, −4 V lu 0, +10 V limité à 15")
    void invertingAmplifier() {
        Running plus = new Running(inverter("VEE", 3.0e4));
        plus.run(3);
        assertEquals(12, plus.output("Y"));
        Running minus = new Running(inverter("VCC", 3.0e4));
        minus.run(3);
        assertEquals(0, minus.output("Y"));
        assertEquals("0", minus.bus("Y"));
        Running high = new Running(inverter("VEE", 1.2e4));
        high.run(3);
        assertEquals(15, high.output("Y"));
        assertEquals("1", high.bus("Y"));
        high.power(0.0);
        high.run(3);
        assertEquals(0, high.output("Y"), "carte éteinte");
    }

    @Test
    @DisplayName("Suiveur à AOP audio : l'entrée logique vaut 5 V au plus, la sortie la recopie")
    void follower() {
        SchematicDesign design = new Netlist()
                .add("op_amp_audio", "U1", Map.of(), "A2", "Y", "Y", "VCC", "VEE")
                .add("resistor", "R1", Map.of("ohms", 1.0), ">A", "A2")
                .add("resistor", "R2", Map.of("ohms", 1.0e4), "Y", "0").design();
        Running card = new Running(design);
        for (int level : new int[] {15, 9, 3, 0}) {
            card.board.setRedstone(card.face("A"), level);
            card.run(3);
            assertEquals(level, card.output("Y"), "niveau " + level);
        }
    }

    @Test
    @DisplayName("Gain de 2 : 2 V d'entrée lus 12 en redstone ; 10 V de sortie limités à 15 ; extinction")
    void outputsAreClamped() {
        Running card = new Running(new Netlist()
                .add("op_amp_audio", "U1", Map.of(), "A2", "N", "Y", "VCC", "VEE")
                .add("resistor", "R1", Map.of("ohms", 1.0), ">A", "A2")
                .add("resistor", "R2", Map.of("ohms", 1.0e4), "N", "Y")
                .add("resistor", "R3", Map.of("ohms", 1.0e4), "N", "0").design());
        card.board.setRedstone(card.face("A"), 6); // 6/15 de 5 V
        card.run(3);
        assertEquals(12, card.output("Y"));
        card.board.setRedstone(card.face("A"), 15);
        card.run(3);
        assertEquals(15, card.output("Y"));
        assertEquals("1", card.bus("Y"));
        assertTrue(card.powerW(5) > 0.03, "l'AOP consomme 1,4 mA sous 24 V");
        card.power(0.0);
        card.run(3);
        assertEquals(0, card.output("Y"), "carte éteinte");
    }

    @Test
    @DisplayName("Sauvegarde et reprise : le condensateur polarisé garde sa charge")
    void saveAndResume() {
        SchematicDesign design = new Netlist()
                .add("resistor", "R1", Map.of("ohms", 1.0e5), "VCC", "Y")
                .add("capacitor_polarized", "C1", Map.of("farads", 1.0e-4), "Y", "0").design();
        Running card = new Running(design);
        card.run(200); // τ ≈ 9,1 s : environ 7 V au bout de 10 s
        BoardState.Analog saved = card.board.save();
        double volts = saved.values().getFirst();
        assertTrue(volts > 6.0 && volts < 9.0, "V = " + volts);
        card.board = card.compiled.resume(card.plan.pinout(), saved);
        assertEquals(saved, card.board.save());
        card.power(12.0);
        card.run(1);
        assertEquals(volts, card.board.save().values().getFirst(), 0.1);
        assertEquals(15, card.output("Y"));
    }
}
