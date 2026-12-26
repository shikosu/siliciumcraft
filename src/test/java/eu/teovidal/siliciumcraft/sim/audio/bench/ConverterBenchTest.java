package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class ConverterBenchTest {

    /** Résistance de l'appareil qui pilote un bit, en ohms : la même que sur une carte. */
    private static final double DRIVE_OHM = 50.0;
    private static final double HIGH_V = 5.0;
    /** Isolement de chaque nœud d'une carte, en siemens : 1 GΩ vers la masse. */
    private static final double INSULATION_S = 1.0e-9;
    /** Gain en boucle ouverte de l'AOP audio : le suiveur rend A/(1 + A) de son entrée. */
    private static final double OP_AMP_GAIN = 2.0e5;
    /** Tolérance d'un bit, en volts : un quinzième du pas d'un 16 bits sur 5 V. */
    private static final double BIT_TOLERANCE_V = 5.0e-6;
    /** Les 50 Ω des sorties sur 200 kΩ coûtent 0,025 %, soit 1,6 cent en haut de l'échelle. On entend 5 cents. */
    private static final double MAX_CENTS = 2.0;

    /** @return ce que le bit ajoute à la sortie du suiveur, par équivalents de Norton successifs, en volts */
    private static double ladderV(int bits, double ohms, int bit) {
        double volts = 0.0;
        double sourceS = 1.0 / (2.0 * ohms); // terminaison
        double armS = 1.0 / (2.0 * ohms + DRIVE_OHM);
        for (int rung = 0; rung < bits; rung++) {
            double inputV = rung == bit ? HIGH_V : 0.0;
            double nodeS = sourceS + armS + INSULATION_S;
            volts = (volts * sourceS + inputV * armS) / nodeS;
            sourceS = 1.0 / (1.0 / nodeS + ohms);
        }
        return volts * OP_AMP_GAIN / (1.0 + OP_AMP_GAIN);
    }

    private static Converter checkLadder(int bits, double ohms) {
        Converter converter = Reports.accepted(Converter.class, Modules.ladder(bits, ohms, false));
        assertEquals(JackSignal.PITCH, converter.output());
        assertEquals(bits, converter.bitV().size());
        double sumV = 0.0;
        for (int bit = 0; bit < bits; bit++) {
            assertEquals(ladderV(bits, ohms, bit), converter.bitV().get(bit), BIT_TOLERANCE_V, "bit " + bit);
            sumV += ladderV(bits, ohms, bit);
        }
        assertEquals(sumV, converter.fullV() - converter.zeroV(), 2.0 * BIT_TOLERANCE_V);
        return converter;
    }

    @Test
    void measuresAnEightBitLadder() {
        Converter converter = checkLadder(8, 1.0e4);
        // Le pire saut : le bit 7 remplace les sept autres.
        double stepV = converter.stepV();
        double lowerV = 0.0;
        for (int bit = 0; bit < 7; bit++) {
            lowerV += ladderV(8, 1.0e4, bit);
        }
        assertEquals(Math.abs((ladderV(8, 1.0e4, 7) - lowerV) / stepV - 1.0), converter.differentialErrorLsb(), 0.01);
        assertTrue(converter.integralErrorLsb() < 0.5, "un 8 bits tolère bien les 50 Ω des sorties");
    }

    @Test
    void measuresASixteenBitLadder() {
        // 50 Ω sur 20 kΩ, c'est 0,25 % : trop pour 16 bits. Le défaut est mesuré, pas refusé.
        Converter coarse = checkLadder(16, 1.0e4);
        assertTrue(coarse.differentialErrorLsb() > 10.0, coarse::toString);
        // Des résistances dix fois plus grandes rendent les 50 Ω négligeables.
        Converter fine = checkLadder(16, 1.0e5);
        assertTrue(fine.differentialErrorLsb() < 2.0, fine::toString);
    }

    /**
     * Le convertisseur des tutoriels : un pas vaut 1/48 V, donc un demi-ton 4 pas. Sur 5 V, l'échelle R-2R fait 1/51,2 V
     * par pas ; l'AOP la multiplie par 1 + 1 kΩ/15 kΩ = 16/15. À 1/12 V par pas, il faudrait 21 V de pleine échelle.
     */
    @Test
    void anEightBitConverterPlaysSemitones() {
        AudioSheet sheet = Modules.ladder(8, 1.0e5, false, 1.0e3, 1.5e4);
        Converter converter = Reports.accepted(Converter.class, sheet);
        assertEquals(1.0 / 48.0, converter.stepV(), 1.0e-5);
        for (int semitone = 0; semitone < 64; semitone++) {
            double volts = converter.zeroV();
            for (int bit = 0; bit < 8; bit++) {
                volts += (4 * semitone >> bit & 1) * converter.bitV().get(bit);
            }
            assertEquals(100.0 * semitone, 1_200.0 * volts, MAX_CENTS, "demi-ton " + semitone);
        }
    }

    @Test
    void refusesCrossedBits() {
        List<String> values = Reports.refused(Reason.BIT_ORDER, Modules.ladder(8, 1.0e4, true));
        assertEquals("D4", values.get(0));
        assertEquals("D3", values.get(2));
    }

    @Test
    void refusesABusOfTheWrongWidth() {
        assertEquals(List.of("6"), Reports.refused(Reason.BUS_WIDTH, Modules.ladder(6, 1.0e4, false)));
    }

    /** Résistances pondérées et AOP inverseur : chaque bit fait descendre la sortie. */
    @Test
    void refusesAnInvertingConverter() {
        AudioSheet sheet = new AudioSheet().resistor("RF", 1.0e4, "S", "OUT").capacitor("CF", 1.0e-11, "S", "OUT");
        for (int bit = 0; bit < 8; bit++) {
            sheet.add("input", "D" + bit, Map.of(), "B" + bit).resistor("RA" + bit, 2.0e4 * (1 << (7 - bit)), "B" + bit, "S");
        }
        Modules.opAmp(sheet, "U1", "0", "S", "OUT");
        List<String> values = Reports.refused(Reason.BIT_FALLS, Modules.out(sheet, "JO", JackSignal.CONTROL, "OUT"));
        assertEquals("D0", values.get(0));
        // −V · R_F / R_A : 10 kΩ sur 2,56 MΩ.
        Reports.assertClose(-HIGH_V / 256.0, Double.parseDouble(values.get(1)), 1.0e-3, "poids de D0");
    }

    @Test
    void refusesABitConnectedToNothing() {
        AudioSheet sheet = new AudioSheet().resistor("RL", 1.0e4, "OUT", "0").add("input", "D0", Map.of(), "NC")
                .resistor("RN", 1.0e4, "NC", "0");
        for (int bit = 1; bit < 8; bit++) {
            sheet.add("input", "D" + bit, Map.of(), "B" + bit).resistor("RA" + bit, 1.0e6 / (1 << bit), "B" + bit, "OUT");
        }
        assertEquals("D0", Reports.refused(Reason.BIT_WITHOUT_EFFECT,
                Modules.out(sheet, "JO", JackSignal.CONTROL, "OUT")).getFirst());
    }
}
