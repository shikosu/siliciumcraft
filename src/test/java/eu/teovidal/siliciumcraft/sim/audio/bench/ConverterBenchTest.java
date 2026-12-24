package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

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
}
