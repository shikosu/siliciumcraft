package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.Ambient;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Capteurs et convertisseur 8 bits d'une carte analogique. */
class SensorBoardTest {

    private static final int PLENTY_US = 5_000_000;
    private static final double VCC = 5.0;
    private static final double LOAD_OHM = 1.0e4;

    private static Part part(String kind, String ref, int x, Map<String, Double> values) {
        return new Part(kind, x, 0, Orientation.R0, ref, values);
    }

    /** VCC ──[ capteur ]──●── Y, avec 10 kΩ de ● à la masse. */
    private static SchematicDesign divider(String sensor, Map<String, Double> values, boolean adc) {
        return new SchematicDesign("capteur", "CMOS", List.of(part("supply", "VCC1", 0, Map.of()),
                part(sensor, "S1", 2, values),
                part("output", "Y", 4, adc ? Map.of("adc8", 1.0) : Map.of()),
                part("resistor", "R2", 6, Map.of("ohms", LOAD_OHM)), part("ground", "GND1", 8, Map.of())),
                List.of(), List.of());
    }

    private static BoardDesign.Analog board(SchematicDesign design) {
        return new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    private static AnalogBoard start(BoardDesign.Analog design) {
        AnalogBoard board = CompiledAnalogBoard.compile(design.design()).start(design.pinout());
        board.setVcc(VCC);
        return board;
    }

    private static void run(Board board) {
        for (int tick = 0; tick < 5; tick++) {
            board.tick(PLENTY_US);
        }
    }

    /** @return le nombre lu sur les 8 conducteurs de Y */
    private static int code(Board board, BoardDesign design) {
        PinSlot slot = design.pinout().slots().get("Y");
        BusWord word = board.bus(slot.face());
        int mask = 0xFF << slot.firstRank();
        assertEquals(mask, (word.low() | word.high()) & mask, "les 8 conducteurs sont pilotés");
        assertEquals(0, word.conflicts());
        return (word.high() & mask) >>> slot.firstRank();
    }

    private static int expectedCode(double sensorOhm) {
        return (int) Math.min(255, Math.floor(256.0 * LOAD_OHM / (LOAD_OHM + sensorOhm)));
    }

    @Test
    @DisplayName("LDR : loi de puissance γ = 0,6, bornée par la résistance d'obscurité")
    void photoresistorLaw() {
        assertEquals(1.0e4, SensorParts.ldrOhm(1.0e4, 10.0), 1.0e-6);
        assertEquals(1.0e4 / Math.pow(10.0, 0.6), SensorParts.ldrOhm(1.0e4, 100.0), 1.0e-6);
        assertEquals(1.0e6, SensorParts.ldrOhm(1.0e4, 0.0), 1.0e-6);
        assertEquals(1.0e6, SensorParts.ldrOhm(1.0e4, 1.0e-6), 1.0e-6);
    }

    @Test
    @DisplayName("CTN 10 kΩ B = 3950 K : 10 kΩ à 25 °C, 33,6 kΩ à 0 °C, 698 Ω à 100 °C")
    void thermistorLaw() {
        assertEquals(1.0e4, SensorParts.thermistorOhm(1.0e4, 25.0), 1.0e-6);
        assertEquals(33_620.6, SensorParts.thermistorOhm(1.0e4, 0.0), 20.0);
        assertEquals(697.5, SensorParts.thermistorOhm(1.0e4, 100.0), 1.0);
        assertEquals(SensorParts.thermistorOhm(1.0e4, 125.0), SensorParts.thermistorOhm(1.0e4, 500.0), 1.0e-9);
    }

    @Test
    @DisplayName("Sortie 8 bits : code = ⌊256·V/Vref⌋, borné, et il suit la lumière")
    void adcFollowsTheLight() {
        BoardDesign.Analog design = board(divider("ldr", Map.of(), true));
        assertEquals(8, design.ports().getFirst().width());
        AnalogBoard board = start(design);
        assertTrue(board.sensesLight());
        assertFalse(board.sensesTemperature());
        for (double lux : new double[] {1.0e4, 0.0, 100.0, 1.0}) {
            board.setAmbient(new Ambient(lux, 25.0));
            run(board);
            assertEquals(expectedCode(SensorParts.ldrOhm(1.0e4, lux)), code(board, design), lux + " lx");
        }
    }

    @Test
    @DisplayName("Pleine échelle : 0 V donne 0, VCC donne 255")
    void adcIsClamped() {
        BoardDesign.Analog design = board(new SchematicDesign("bornes", "CMOS", List.of(
                part("supply", "VCC1", 0, Map.of()), part("output", "Y", 0, Map.of("adc8", 1.0)),
                part("resistor", "R2", 2, Map.of()), part("ground", "GND1", 4, Map.of())), List.of(), List.of()));
        AnalogBoard board = start(design);
        run(board);
        assertEquals(255, code(board, design));
        board.setVcc(4.6); // conversion rapportée à VCC : le code ne change pas
        run(board);
        assertEquals(255, code(board, design));
    }

    @Test
    @DisplayName("Carte endormie : une variation sous 1 % ne la réveille pas, une vraie variation si")
    void sleepingBoardWakesOnRealChanges() {
        BoardDesign.Analog design = board(divider("thermistor", Map.of(), true));
        AnalogBoard board = start(design);
        assertTrue(board.sensesTemperature());
        board.setAmbient(new Ambient(0.0, 20.0));
        run(board);
        assertFalse(board.tick(PLENTY_US).changed());
        board.setAmbient(new Ambient(0.0, 20.1)); // 0,4 % sur la résistance
        BoardStep still = board.tick(PLENTY_US);
        assertEquals(1, still.spent());
        assertFalse(still.changed());
        board.setAmbient(new Ambient(0.0, 60.0));
        board.tick(PLENTY_US); // réveillée : la sortie suit
        assertEquals(expectedCode(SensorParts.thermistorOhm(1.0e4, 60.0)), code(board, design));
    }

    @Test
    @DisplayName("Plein jour : 252 sur une carte 5 V, 251 sur une carte à relais (rappel de 1 MΩ sur ses nœuds)")
    void daylightCodeOnBothSupplies() {
        for (String family : List.of("CMOS", "RELAY")) {
            SchematicDesign base = divider("ldr", Map.of("lux", 1.0e4), true);
            BoardDesign.Analog design = board(new SchematicDesign("jour", family, base.parts(), base.wires(),
                    base.probes()));
            AnalogBoard board = start(design);
            if (family.equals("RELAY")) {
                board.setVcc(12.0);
            }
            run(board);
            assertEquals(family.equals("RELAY") ? 251 : 252, code(board, design), family);
        }
    }

    @Test
    @DisplayName("Cartes voisines : elles ne lisent pas le monde au même tick, chacune une fois par période")
    void readingsAreStaggered() {
        for (int hash : new int[] {0, 1, -7}) {
            int changes = 0;
            for (long tick = 1; tick <= 100; tick++) {
                changes += SensorParts.readingSlot(tick, hash, 10) != SensorParts.readingSlot(tick - 1, hash, 10)
                        ? 1 : 0;
            }
            assertEquals(10, changes);
        }
        assertTrue(SensorParts.readingSlot(9, 1, 10) != SensorParts.readingSlot(9, 0, 10));
    }

    @Test
    @DisplayName("Sans capteur ni 8 bits : une broche, un conducteur, comme avant")
    void plainBoardsAreUnchanged() {
        SchematicDesign design = divider("resistor", Map.of("ohms", 1.0e3), false);
        assertEquals(1, BoardPort.of(design).getFirst().width());
        BoardDesign.Analog plain = board(design);
        AnalogBoard board = start(plain);
        assertFalse(board.sensesLight());
        board.setAmbient(new Ambient(0.0, 0.0));
        run(board);
        PinSlot slot = plain.pinout().slots().get("Y");
        assertEquals(1, board.bus(slot.face()).high());
        assertEquals(1, board.tick(PLENTY_US).spent());
    }

    @Test
    @DisplayName("Sans ambiance, le capteur garde son réglage d'aperçu ; une carte reprise relit la sienne")
    void previewValueThenResume() {
        BoardDesign.Analog design = board(divider("ldr", Map.of("lux", 10.0), true));
        CompiledAnalogBoard compiled = CompiledAnalogBoard.compile(design.design());
        AnalogBoard board = compiled.start(design.pinout());
        board.setVcc(VCC);
        run(board);
        assertEquals(128, code(board, design));
        AnalogBoard resumed = (AnalogBoard) compiled.resume(design.pinout(), board.save());
        resumed.setVcc(VCC);
        resumed.setAmbient(new Ambient(0.0, 25.0));
        run(resumed);
        assertEquals(expectedCode(1.0e6), code(resumed, design));
    }

    @Test
    @DisplayName("Les réglages hors bornes sont refusés, et le banc n'accepte pas de capteur")
    void validationAndBench() {
        assertTrue(DesignValidator.validate(divider("ldr", Map.of("lux", 500.0), true)).isEmpty());
        assertEquals(ErcIssue.Code.BAD_VALUE, DesignValidator
                .validate(divider("thermistor", Map.of("celsius", 500.0), true)).getFirst().code());
        ErcException refused = assertThrows(ErcException.class,
                () -> CircuitExtractor.forBench(divider("ldr", Map.of(), false)));
        assertEquals(ErcIssue.Code.SENSOR_ON_BENCH, refused.issue().code());
    }
}
