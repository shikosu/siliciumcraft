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

import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcChecker;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Cartes à relais et à tubes, de la saisie du schéma à la sauvegarde. */
class TechnologyBoardTest {

    private static final int PLENTY_US = 5_000_000;

    /**
     * Schéma décrit par ses équipotentielles : une étiquette est posée sur chaque broche. « 0 » est la
     * masse, « VCC » l'alimentation, « &gt;A » l'entrée A, tout autre nom une sortie.
     */
    private static final class Netlist {
        private final List<Part> parts = new ArrayList<>();
        private final String technology;
        private int column;

        private Netlist(String technology) {
            this.technology = technology;
        }

        Netlist add(String kind, String ref, Map<String, Double> values, String... nets) {
            Part part = new Part(kind, column, 0, Orientation.R0, ref, values);
            column += 12;
            parts.add(part);
            List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
            assertEquals(pins.size(), nets.length, ref);
            for (int i = 0; i < nets.length; i++) {
                GridPoint at = part.positionOf(pins.get(i));
                String net = nets[i];
                String label = net.equals("0") ? "ground" : net.equals("VCC") ? "supply"
                        : net.startsWith(">") ? "input" : "output";
                parts.add(new Part(label, at.x(), at.y(), Orientation.R0,
                        label.equals("ground") ? "GND" : net.replace(">", ""), Map.of()));
            }
            return this;
        }

        SchematicDesign design() {
            return new SchematicDesign("test", technology, parts, List.of(), List.of());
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

        void input(String port, boolean high) {
            board.setRedstone(face(port), high ? 15 : 0);
        }

        int output(String port) {
            return board.redstone(face(port));
        }

        void run(int ticks) {
            for (int i = 0; i < ticks; i++) {
                assertEquals(Board.TICK_PS, board.tick(PLENTY_US).simulatedPs(), 1_000.0);
            }
        }

        void reload() {
            BoardState state = board.save();
            board = compiled.resume(plan.pinout(), state);
            power(12.0);
        }
    }

    /** A charge 1 mF à travers 220 Ω ; la bobine, en parallèle, colle après un tiers de seconde. */
    private static SchematicDesign timer() {
        return new Netlist("RELAY")
                .add("resistor", "R1", Map.of("ohms", 220.0), ">A", "C")
                .add("capacitor", "C1", Map.of("farads", 1.0e-3), "C", "0")
                .add("relay", "K1", Map.of(), "C", "0", "VCC", "NC", "Y")
                .design();
    }

    /** K1 s'auto-alimente par son contact NO ; K2, commandé par RAZ, coupe son alimentation. */
    private static SchematicDesign latch() {
        return new Netlist("RELAY")
                .add("diode", "D1", Map.of(), ">SET", "Q")
                .add("relay", "K1", Map.of(), "Q", "0", "P", "NC1", "Q")
                .add("relay", "K2", Map.of(), ">RAZ", "0", "VCC", "P", "NO2")
                .design();
    }

    /** Vibreur : la bobine est alimentée par son propre contact NC ; le buzzer est en parallèle. */
    private static SchematicDesign vibrator(int count) {
        Netlist list = new Netlist("RELAY");
        for (int i = 0; i < count; i++) {
            list.add("relay", "K" + i, Map.of(), "B" + i, "0", "VCC", "B" + i, "N" + i);
        }
        list.add("buzzer", "BZ1", Map.of(), "B0", "0");
        return list.design();
    }

    /** Cathode suiveuse : Y suit A, 1,5 V plus haut, une fois le filament chaud. */
    private static SchematicDesign follower() {
        return new Netlist("TUBE")
                .add("triode", "V1", Map.of(), "VCC", ">A", "Y")
                .add("resistor", "R1", Map.of("ohms", 2.2e3), "Y", "0")
                .design();
    }

    @Test
    @DisplayName("Temporisation à relais : Y monte entre 0,2 et 0,6 s après A, puis retombe")
    void relayTimer() {
        Running card = new Running(timer());
        card.input("A", true);
        card.run(4);
        assertEquals(0, card.output("Y"), "trop tôt");
        card.run(10);
        assertEquals(15, card.output("Y"), "toujours pas collé");
        card.input("A", false);
        card.run(20);
        assertEquals(0, card.output("Y"), "toujours collé");
    }

    @Test
    @DisplayName("Mémoire à deux relais : mise à 1, maintien, rechargement, remise à 0, coupure")
    void relayMemory() {
        Running card = new Running(latch());
        card.input("SET", false);
        card.input("RAZ", false);
        card.run(3);
        assertEquals(0, card.output("Q"));
        card.input("SET", true);
        card.run(3);
        card.input("SET", false);
        card.run(10);
        assertEquals(15, card.output("Q"), "bit perdu");
        card.reload();
        card.run(3);
        assertEquals(15, card.output("Q"), "bit perdu au rechargement");
        card.input("RAZ", true);
        card.run(3);
        card.input("RAZ", false);
        card.run(3);
        assertEquals(0, card.output("Q"), "remise à zéro");
        card.input("SET", true);
        card.run(3);
        card.input("SET", false);
        card.run(3);
        card.power(0.0);
        card.run(5);
        card.power(12.0);
        card.run(5);
        assertEquals(0, card.output("Q"), "un relais n'a pas de mémoire sans courant");
    }

    @Test
    @DisplayName("Vibreur : le contact claque et le buzzer sonne à la fréquence du battement")
    void vibratorBuzzes() {
        Running card = new Running(vibrator(1));
        card.run(5);
        card.board.takeSounds();
        long startNs = System.nanoTime();
        card.run(20);
        double msPerTick = (System.nanoTime() - startNs) / 20.0e6;
        List<BoardSound> sounds = card.board.takeSounds();
        BoardSound buzz = sounds.stream().filter(s -> s.kind() == BoardSound.Kind.BUZZ).findFirst()
                .orElseThrow();
        assertTrue(sounds.stream().anyMatch(s -> s.kind() == BoardSound.Kind.CLICK), sounds.toString());
        System.out.println("Vibreur : " + msPerTick + " ms par tick, hauteur " + buzz.pitch()
                + ", soit " + buzz.pitch() * 370 + " Hz, " + card.board.takePowerW() + " W");
        // Période réelle de 3,4 ms (vol, rebond et temps de collage), donc environ 295 Hz.
        assertEquals(295.0 / 370.0, buzz.pitch(), 0.05);
    }

    @Test
    @DisplayName("Buzzer sous tension continue : 400 Hz, même quand la carte dort")
    void steadyBuzzer() {
        Running card = new Running(new Netlist("RELAY")
                .add("buzzer", "BZ1", Map.of(), "VCC", "0").design());
        card.run(5);
        card.board.takeSounds();
        assertEquals(1, card.board.tick(PLENTY_US).spent());
        assertEquals(400.0f / 370.0f, card.board.takeSounds().getFirst().pitch(), 1.0e-6);
        card.power(0.0);
        card.run(2);
        card.board.takeSounds();
        card.run(1);
        assertTrue(card.board.takeSounds().isEmpty());
    }

    @Test
    @DisplayName("Carte à tubes : muette à 1 s, active à 10 s, refroidit à la coupure et repart")
    void tubesWarmUp() {
        Running card = new Running(follower());
        card.input("A", true);
        card.run(20);
        assertEquals(0, card.output("Y"), "conduit à froid");
        double coldW = card.board.takePowerW();
        card.run(180);
        assertEquals(1.0, card.board.warmth().orElseThrow(), 0.05);
        assertTrue(card.output("Y") >= 14, "Y = " + card.output("Y"));
        card.board.takePowerW();
        card.run(20);
        double hotW = card.board.takePowerW();
        assertTrue(coldW > 1.8 && hotW > 2.3 && hotW < 3.5, "P = " + coldW + " puis " + hotW + " W");
        System.out.println("Cathode suiveuse : " + hotW + " W chaude");

        card.power(0.0);
        card.run(600); // 30 s : trois constantes de temps
        assertTrue(card.board.warmth().orElseThrow() < 0.1);
        assertEquals(0.0, card.board.takePowerW(), 0.05);
        card.power(12.0);
        card.run(20);
        assertEquals(0, card.output("Y"), "resté chaud");
        card.run(180);
        assertTrue(card.output("Y") >= 14);
    }

    @Test
    @DisplayName("Carte à tubes rechargée en pleine chauffe : elle reprend où elle en était")
    void tubesReload() {
        Running card = new Running(follower());
        card.input("A", true);
        card.run(60);
        double before = card.board.warmth().orElseThrow();
        card.reload();
        card.input("A", true);
        card.run(1);
        assertEquals(before, card.board.warmth().orElseThrow(), 0.05);
    }

    @Test
    @DisplayName("Aucune haute tension sur un bus : une sortie à 200 V reste un « 1 » de 5 V")
    void noHighVoltageOut() {
        BoardSupply tube = BoardSupply.TUBE_250V;
        assertEquals(5.0, tube.signalV(250.0));
        Running card = new Running(new Netlist("TUBE")
                .add("resistor", "R1", Map.of("ohms", 1.0e5), "VCC", "Y")
                .add("resistor", "R2", Map.of("ohms", 1.0e6), "Y", "0").design());
        card.run(3);
        assertEquals(15, card.output("Y"));
        assertEquals("1", card.board.bus(card.face("Y")).text(0, 1));
    }

    @Test
    @DisplayName("Un tube hors des tubes, trop de relais, le banc : refusés au bon composant")
    void refusals() {
        SchematicDesign cold = new SchematicDesign("", "CMOS", follower().parts(), List.of(), List.of());
        assertTrue(DesignValidator.validate(cold).isEmpty(), "enregistrable");
        assertTrue(ErcChecker.check(cold).stream().anyMatch(i -> i.code() == ErcIssue.Code.NO_HEATER));
        assertEquals(ErcIssue.Code.NO_HEATER, assertThrows(ErcException.class,
                () -> CompiledAnalogBoard.compile(cold)).issue().code());

        CompiledAnalogBoard.compile(vibrator(16));
        assertEquals(ErcIssue.Code.TOO_LARGE, assertThrows(ErcException.class,
                () -> CompiledAnalogBoard.compile(vibrator(17))).issue().code());

        for (SchematicDesign design : List.of(timer(), follower(), cold,
                new Netlist("RELAY").add("resistor", "R1", Map.of(), ">A", "Y").design())) {
            ErcException refused = assertThrows(ErcException.class, () -> CircuitExtractor.forBench(design));
            assertEquals(ErcIssue.Code.TRANSISTORS_REQUIRED, refused.issue().code());
        }
    }

    @Test
    @DisplayName("Deux vibreurs et une carte calme : la calme finit, les vibreurs se partagent le reste")
    void heavyBoardsShareTheBudget() {
        long[] nowNs = {0};
        CompiledAnalogBoard shaking = CompiledAnalogBoard.compile(vibrator(1));
        List<Board> boards = new ArrayList<>();
        for (int i = 0; i < 2; i++) { // chaque lecture de l'horloge « dure » 10 µs
            AnalogBoard board = new AnalogBoard(shaking.circuit(), shaking.ports(),
                    Pinout.EMPTY.complete(shaking.ports()).orElseThrow(), () -> nowNs[0] += 10_000);
            board.setVcc(12.0);
            boards.add(board);
        }
        for (int i = 0; i < 20; i++) { // beaucoup de cartes au repos, qui diluaient la part de chacune
            Running calm = new Running(timer());
            boards.add(calm.board);
        }
        BoardScheduler scheduler = new BoardScheduler();
        for (int tick = 0; tick < 3; tick++) {
            scheduler.tickLeanestFirst(boards, 100_000);
        }
        for (int tick = 0; tick < 30; tick++) {
            BoardStep[] steps = scheduler.tickLeanestFirst(boards, 100_000);
            int first = steps[0].spent();
            int second = steps[1].spent();
            assertFalse(steps[5].late(), "carte calme en retard");
            assertTrue(Math.min(first, second) > 4_000, first + " et " + second + " µs au tick " + tick);
        }
    }

    @Test
    @DisplayName("L'alimentation suit la technologie ; le plan logique reste en 5 V")
    void suppliesFollowTheTechnology() {
        assertEquals(BoardSupply.RELAY_12V, new BoardDesign.Analog(timer(), Pinout.EMPTY).supply());
        assertEquals(BoardSupply.TUBE_250V, new BoardDesign.Analog(follower(), Pinout.EMPTY).supply());
        assertEquals(BoardStatus.State.NO_POWER, BoardStatus.state(true, false, 9.0,
                BoardStatus.State.RUNNING, BoardSupply.TUBE_250V));
        assertEquals(BoardStatus.State.RUNNING, BoardStatus.state(true, false, 9.0,
                BoardStatus.State.RUNNING, BoardSupply.RELAY_12V));
    }
}
