package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Modules de synthé à OTA tels qu'un joueur les dessine (valeurs de la série E24), comparés à la théorie. Ils servent
 * de modèles aux tutoriels.
 */
class OtaModulesTest {

    private static final double V_T = Modules.THERMAL_V;
    private static final double RAIL_V = 12.0;
    /** Sortie d'un TL072 à vide, à cette distance de chaque rail (docs/15 §4), et sa résistance de sortie. */
    private static final double OP_AMP_DROP_V = 1.33;
    private static final double OP_AMP_OUTPUT_OHM = 125.0;
    /** OTA : gain en courant des entrées, résistance de sortie r_o = 1,6 kV / I_ABC, capacité de sortie 5 pF. */
    private static final double OTA_BETA = 125.0;
    private static final double OTA_EARLY_V = 1.6e3;
    private static final double OTA_OUTPUT_F = 5.0e-12;
    /** Fuite de chaque jonction du mod, et isolement de chaque nœud d'une carte (1 GΩ vers la masse), en siemens. */
    private static final double GMIN_S = 1.0e-9;
    private static final double ISOLATION_S = 1.0e-9;
    /** Entrée I_ABC, deux jonctions au-dessus de V− : v = 55,4 mV · ln(I / 2,2 fA). */
    private static final double BIAS_SATURATION_A = 2.2e-15;
    private static final double BIAS_SLOPE_V = 55.4e-3;

    // ---- Briques ------------------------------------------------------------------------------------------

    private static AudioSheet ota(AudioSheet sheet, String ref, String plus, String minus, String bias, String out) {
        return sheet.add("ota", ref, Map.of(), plus, minus, bias, out, "VCC", "VEE");
    }

    private static AudioSheet pnp(AudioSheet sheet, String ref, String base, String collector, String emitter) {
        return sheet.add("pnp", ref, Map.of(), base, collector, emitter);
    }

    private static AudioSheet diode(AudioSheet sheet, String ref, String anode, String cathode) {
        return sheet.add("diode", ref, Map.of(), anode, cathode);
    }

    // ---- Convertisseur exponentiel 1 V/octave -------------------------------------------------------------

    /** Diviseur de hauteur : V_b = V·220/(1k + 11k + 220), soit 18,00 mV/V pour V_T·ln 2 = 17,92 mV/V. */
    private static final double PITCH_TOP_OHM = 1.1e4;
    private static final double PITCH_BASE_OHM = 220.0;
    /** I_0 = 12 V / (560 kΩ + 24 kΩ) = 20,55 µA : le courant à 0 V. */
    private static final double REFERENCE_A = RAIL_V / (5.6e5 + 2.4e4);
    private static final double BIAS_LIMIT_OHM = 1.0e4;
    private static final double OCTAVES_PER_VOLT = PITCH_BASE_OHM
            / (Modules.JACK_OHM + PITCH_TOP_OHM + PITCH_BASE_OHM) / (V_T * Math.log(2.0));

    /** Paire PNP appariée ; chaque nom de {@code biases} reçoit I_0·2^(V·1,0047). */
    private static AudioSheet exponential(AudioSheet sheet, String... biases) {
        Modules.in(sheet, "JP", JackSignal.PITCH, "CV").resistor("R1", PITCH_TOP_OHM, "CV", "B1")
                .resistor("R2", PITCH_BASE_OHM, "B1", "0").resistor("R3", 5.6e5, "K1", "RM")
                .resistor("R4", 2.4e4, "RM", "VEE").capacitor("C9", 1.0e-9, "DRV", "K1")
                .resistor("R5", 4.7e3, "DRV", "E");
        pnp(sheet, "Q1", "B1", "K1", "E");
        // À la mise sous tension l'AOP part en butée basse : sans cette diode, les jonctions (6 V) grillent.
        diode(sheet, "D9", "0", "E");
        Modules.opAmp(sheet, "U9", "0", "K1", "DRV");
        for (int i = 0; i < biases.length; i++) {
            pnp(sheet, "Q" + (2 + i), "0", "Y" + i, "E").resistor("RL" + i, BIAS_LIMIT_OHM, "Y" + i, biases[i]);
        }
        return sheet;
    }

    /**
     * I_ABC théorique, fuites comprises : jonction base-collecteur de Q2, puis isolement du collecteur et de la
     * broche I_ABC. Environ 32 nA : ils comptent dans le grave.
     */
    private static double biasA(double pitchV) {
        double ideal = REFERENCE_A * Math.pow(2.0, pitchV * OCTAVES_PER_VOLT);
        double pinV = -RAIL_V + BIAS_SLOPE_V * Math.log(ideal / BIAS_SATURATION_A);
        double collectorV = pinV + ideal * BIAS_LIMIT_OHM;
        return ideal - (GMIN_S + ISOLATION_S) * collectorV - ISOLATION_S * pinV;
    }

    // ---- VCO ----------------------------------------------------------------------------------------------

    private static final double VCO_F = 3.9e-9;
    private static final double VCO_TOP_OHM = 1.1e4;
    private static final double VCO_BOTTOM_OHM = 1.0e4;
    private static final double VCO_SWITCH_OHM = 2.2e4;
    private static final double VCO_SWITCH_BASE_OHM = 470.0;

    static AudioSheet vco() {
        AudioSheet sheet = exponential(new AudioSheet(), "IABC")
                .resistor("R6", VCO_SWITCH_OHM, "CMP", "P").resistor("R7", VCO_SWITCH_BASE_OHM, "P", "0")
                .resistor("R8", VCO_SWITCH_BASE_OHM, "M", "0").capacitor("C1", VCO_F, "CAP", "0")
                .resistor("R9", VCO_TOP_OHM, "CMP", "H").resistor("R10", VCO_BOTTOM_OHM, "H", "0");
        ota(sheet, "U1", "P", "M", "IABC", "CAP");
        Modules.opAmp(sheet, "U2", "CAP", "TRI", "TRI");
        Modules.opAmp(sheet, "U3", "H", "TRI", "CMP");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "TRI");
    }

    /** Seuil de la bascule : V_sat chargée par les deux ponts, multipliée par 10/21. */
    private static double vcoThresholdV() {
        double loadOhm = 1.0 / (1.0 / (VCO_TOP_OHM + VCO_BOTTOM_OHM)
                + 1.0 / (VCO_SWITCH_OHM + VCO_SWITCH_BASE_OHM));
        double highV = (RAIL_V - OP_AMP_DROP_V) * loadOhm / (loadOhm + OP_AMP_OUTPUT_OHM);
        return highV * VCO_BOTTOM_OHM / (VCO_TOP_OHM + VCO_BOTTOM_OHM);
    }

    /**
     * f = I / (4·C·seuil), sans retard. Le courant de base de Q1 (I_0/100), à travers le diviseur de hauteur, ajoute
     * 44 µV à V_b : 3 cents de plus à toutes les notes.
     */
    private static double vcoIdealHz(double pitchV) {
        double dividerOhm = 1.0 / (1.0 / PITCH_BASE_OHM + 1.0 / (PITCH_TOP_OHM + Modules.JACK_OHM));
        double baseOffset = Math.exp(REFERENCE_A / 100.0 * dividerOhm / V_T);
        return biasA(pitchV) * baseOffset / (4.0 * (VCO_F + OTA_OUTPUT_F) * vcoThresholdV());
    }

    /**
     * Retard de la bascule après le franchissement du seuil. Le triangle (pente S) crée l'écart d'entrée, que la
     * contre-réaction positive β = 10/21 fait croître en exponentielle, τ = 1 / (2π·GBW·β), jusqu'aux 0,6 V qui
     * donnent la pleine vitesse de balayage (20 V/µs) ; la sortie va alors jusqu'à 0 V. Environ 0,8 µs.
     */
    private static double comparatorDelayS(double idealHz) {
        double feedback = VCO_BOTTOM_OHM / (VCO_TOP_OHM + VCO_BOTTOM_OHM);
        double tauS = 1.0 / (2.0 * Math.PI * 5.25e6 * feedback);
        double slopeVPerS = 4.0 * vcoThresholdV() * idealHz;
        double fullSlewV = 600.0e-6 / (2.0 * Math.PI * 5.25e6 * 30.0e-12);
        double startS = tauS * Math.log1p(fullSlewV / (slopeVPerS * tauS));
        double movedV = (fullSlewV - slopeVPerS * startS) / feedback;
        return startS + (RAIL_V - OP_AMP_DROP_V - movedV) / 20.0e6;
    }

    /** Chaque front dépasse le seuil pendant t_d, puis doit revenir : T = 1/f + 4·t_d. */
    private static double vcoHz(double pitchV) {
        double idealHz = vcoIdealHz(pitchV);
        return 1.0 / (1.0 / idealHz + 4.0 * comparatorDelayS(idealHz));
    }

    @Test
    void vcoTracksOneVoltPerOctaveOverTenOctaves() {
        Oscillator module = Reports.accepted(Oscillator.class, vco());
        assertEquals(11, module.notes().size());
        for (Oscillator.Note note : module.notes()) {
            double expected = vcoHz(note.pitchV());
            double cents = AudioModule.CENTS_PER_OCTAVE * AudioModule.octaves(expected, note.frequencyHz());
            System.out.printf("VCO %+.0f V : %.2f Hz (théorie %.2f, écart %+.1f c), justesse %+.1f c, %.3f V%n",
                    note.pitchV(), note.frequencyHz(), expected, cents, module.errorCents(note), note.amplitudeV());
        }
        System.out.printf("VCO : %.2f octaves, pire %.1f c, %.3f W%n", module.rangeOctaves(),
                module.worstErrorCents(), module.powerW());
        for (Oscillator.Note note : module.notes()) {
            // 5 cents : tensions de nœud arrondies dans les fuites (grave) et retard au premier ordre (aigu).
            assertEquals(0.0, AudioModule.CENTS_PER_OCTAVE
                    * AudioModule.octaves(vcoHz(note.pitchV()), note.frequencyHz()), 5.0, note::toString);
        }
        // 1 % : seuil connu à la résistance de sortie de l'AOP près, plus le dépassement dû au retard.
        Reports.assertClose(vcoThresholdV(), module.reference().amplitudeV(), 1.0e-2, "amplitude");
        assertEquals(0.0, module.reference().meanV(), 0.05);
        // Entre −3 et +3 V, six octaves, le module reste juste à 25 cents près (un quart de demi-ton).
        module.notes().stream().filter(note -> Math.abs(note.pitchV()) <= 3.0)
                .forEach(note -> assertTrue(Math.abs(module.errorCents(note)) < 25.0, note::toString));
    }

    // ---- VCF ----------------------------------------------------------------------------------------------

    private static final double VCF_F = 4.7e-10;
    private static final double VCF_TOP_OHM = 5.6e4;
    private static final double VCF_BASE_OHM = 220.0;
    private static final double VCF_Q_OHM = 2.7e5;
    /**
     * Entrée de la version résonante. À la résonance, l'écart d'entrée des OTA est Q fois celui du signal : avec
     * 270 kΩ, 4,5 · 5 V · 220/270 k = 18 mV. Le gain en bande passante tombe à 0,2 et la crête revient vers 1.
     */
    private static final double VCF_Q_INPUT_OHM = 2.7e5;

    /** Deux cellules OTA-C à gain unité, suiveurs à AOP. */
    static AudioSheet vcf() {
        AudioSheet sheet = exponential(Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN"), "I1", "I2")
                .resistor("R10", VCF_TOP_OHM, "IN", "P1").resistor("R11", VCF_BASE_OHM, "P1", "0")
                .resistor("R12", VCF_TOP_OHM, "V1", "M1").resistor("R13", VCF_BASE_OHM, "M1", "0")
                .capacitor("C1", VCF_F, "A", "0")
                .resistor("R14", VCF_TOP_OHM, "V1", "P2").resistor("R15", VCF_BASE_OHM, "P2", "0")
                .resistor("R16", VCF_TOP_OHM, "OUT", "M2").resistor("R17", VCF_BASE_OHM, "M2", "0")
                .capacitor("C2", VCF_F, "B", "0");
        ota(sheet, "U1", "P1", "M1", "I1", "A");
        ota(sheet, "U2", "P2", "M2", "I2", "B");
        Modules.opAmp(sheet, "U3", "A", "V1", "V1");
        Modules.opAmp(sheet, "U4", "B", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    /** Les mêmes cellules, suiveurs à JFET 2N5457 : source chargée par 12 kΩ vers V−. */
    static AudioSheet jfetVcf() {
        AudioSheet sheet = exponential(Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN"), "I1", "I2")
                .resistor("R10", VCF_TOP_OHM, "IN", "P1").resistor("R11", VCF_BASE_OHM, "P1", "0")
                .resistor("R12", VCF_TOP_OHM, "V1", "M1").resistor("R13", VCF_BASE_OHM, "M1", "0")
                .capacitor("C1", VCF_F, "A", "0").resistor("R18", 1.2e4, "V1", "VEE")
                .resistor("R14", VCF_TOP_OHM, "V1", "P2").resistor("R15", VCF_BASE_OHM, "P2", "0")
                .resistor("R16", VCF_TOP_OHM, "OUT", "M2").resistor("R17", VCF_BASE_OHM, "M2", "0")
                .capacitor("C2", VCF_F, "B", "0").resistor("R19", 1.2e4, "OUT", "VEE")
                .add("jfet_n", "J1", Map.of(), "A", "VCC", "V1").add("jfet_n", "J2", Map.of(), "B", "VCC", "OUT");
        ota(sheet, "U1", "P1", "M1", "I1", "A");
        ota(sheet, "U2", "P2", "M2", "I2", "B");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    /** Version résonante : boucle à deux intégrateurs ; Q ≈ 270 kΩ / 56 kΩ. */
    static AudioSheet resonantVcf() {
        AudioSheet sheet = exponential(Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN"), "I1", "I2")
                .resistor("R10", VCF_Q_INPUT_OHM, "IN", "P1").resistor("R11", VCF_BASE_OHM, "P1", "0")
                .resistor("R12", VCF_TOP_OHM, "OUT", "M1").resistor("R20", VCF_Q_OHM, "V1", "M1")
                .resistor("R13", VCF_BASE_OHM, "M1", "0").capacitor("C1", VCF_F, "A", "0")
                .resistor("R14", VCF_TOP_OHM, "V1", "P2").resistor("R15", VCF_BASE_OHM, "P2", "0")
                .resistor("R17", VCF_BASE_OHM, "M2", "0").capacitor("C2", VCF_F, "B", "0");
        ota(sheet, "U1", "P1", "M1", "I1", "A");
        ota(sheet, "U2", "P2", "M2", "I2", "B");
        Modules.opAmp(sheet, "U3", "A", "V1", "V1");
        Modules.opAmp(sheet, "U4", "B", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    /** @return le pied du diviseur, chargé par la moitié de la résistance d'entrée 4·β·V_T/I de l'OTA */
    private static double loadedBaseOhm(double baseOhm, double biasA) {
        return 1.0 / (1.0 / baseOhm + biasA / (2.0 * OTA_BETA * V_T));
    }

    private static double divided(double topOhm, double baseOhm) {
        return baseOhm / (topOhm + baseOhm);
    }

    /**
     * Passe-bas du second ordre H = gain / (1 − (f/f0)² + j·(f/f0)/q), dont la bande passante est lue en continu.
     */
    private record SecondOrder(double f0Hz, double q, double dcGain) {

        double magnitude(double hz) {
            double x = hz / f0Hz;
            return dcGain / Math.hypot(1.0 - x * x, x / q);
        }

        /** −3 dB sous le continu : |1 − x² + j·x/q| = √2, une équation du second degré en x². */
        double cutoffHz() {
            double b = 1.0 - 1.0 / (2.0 * q * q);
            return f0Hz * Math.sqrt(b + Math.sqrt(b * b + 1.0));
        }

        double peak() {
            return q <= Math.sqrt(0.5) ? 1.0 : q / Math.sqrt(1.0 - 1.0 / (4.0 * q * q));
        }

        /** Pente telle que le banc la lit, entre 4 et 8 fois la coupure. */
        double slopeDb() {
            return 20.0 * Math.log10(magnitude(4.0 * cutoffHz()) / magnitude(8.0 * cutoffHz()));
        }
    }

    /**
     * Deux cellules identiques : f_p = (g_m·k + g_o) / (2π·C) et Q = 1/2, avec g_o = 1/r_o + 1 nS (isolement du
     * nœud du condensateur, qui ne compte qu'aux très petits courants).
     *
     * @param follower gain du suiveur, 1 pour un AOP
     */
    private static SecondOrder cascade(double pitchV, double follower) {
        double biasA = biasA(pitchV);
        double gm = biasA / (2.0 * V_T);
        double baseOhm = loadedBaseOhm(VCF_BASE_OHM, biasA);
        double loopS = gm * divided(VCF_TOP_OHM, baseOhm) * follower;
        double poleS = loopS + biasA / OTA_EARLY_V + ISOLATION_S;
        double first = gm * divided(VCF_TOP_OHM + Modules.JACK_OHM, baseOhm) * follower / poleS;
        double second = gm * divided(VCF_TOP_OHM, baseOhm) * follower / poleS;
        return new SecondOrder(poleS / (2.0 * Math.PI * (VCF_F + OTA_OUTPUT_F)), 0.5, first * second);
    }

    /**
     * Boucle : C·s·v1 = g+·ve − a2·vs − (a1 + go)·v1 et C·s·vs = g2·v1 − go·vs.
     */
    private static SecondOrder resonant(double pitchV) {
        double biasA = biasA(pitchV);
        double gm = biasA / (2.0 * V_T);
        double go = biasA / OTA_EARLY_V + ISOLATION_S;
        double baseOhm = loadedBaseOhm(VCF_BASE_OHM, biasA);
        double in = gm * divided(VCF_Q_INPUT_OHM + Modules.JACK_OHM, baseOhm);
        double sum = 1.0 / VCF_TOP_OHM + 1.0 / VCF_Q_OHM + 1.0 / baseOhm;
        double a2 = gm / VCF_TOP_OHM / sum;
        double a1 = gm / VCF_Q_OHM / sum;
        double g2 = gm * divided(VCF_TOP_OHM, baseOhm);
        double product = a2 * g2 + a1 * go + go * go;
        return new SecondOrder(Math.sqrt(product) / (2.0 * Math.PI * (VCF_F + OTA_OUTPUT_F)),
                Math.sqrt(product) / (a1 + 2.0 * go), g2 * in / product);
    }

    /** Suiveur à source : g_m·R / (1 + (g_m + g_ds)·R), R étant la résistance de source et le pont de retour. */
    private static double jfetFollowerGain() {
        double beta = 0.7125e-3;
        double lambda = 0.0035;
        double loadOhm = 1.0 / (1.0 / 1.2e4 + 1.0 / (VCF_TOP_OHM + VCF_BASE_OHM));
        // Repos, sortie à 0 V : I = 12 V / 12 kΩ = 1 mA = β·(V_GS + 2)²·(1 + λ·12 V).
        double overdriveV = Math.sqrt(1.0e-3 / (beta * (1.0 + lambda * RAIL_V)));
        double gm = 2.0 * beta * overdriveV * (1.0 + lambda * RAIL_V);
        double gds = beta * overdriveV * overdriveV * lambda;
        return gm * loadOhm / (1.0 + (gm + gds) * loadOhm);
    }

    private static Filter measureVcf(String name, AudioSheet sheet, java.util.function.DoubleFunction<SecondOrder> law) {
        Filter filter = Reports.accepted(Filter.class, sheet);
        assertEquals(Filter.Kind.LOW_PASS, filter.kind());
        assertEquals(Optional.of(JackSignal.PITCH), filter.command());
        for (Filter.Point point : filter.points()) {
            SecondOrder theory = law.apply(point.commandV());
            System.out.printf("%s %+.0f V : fc %.1f Hz (th. %.1f), gain %.4f (th. %.4f), Q crête %.3f (th. %.3f), "
                    + "%.2f dB/oct (th. %.2f)%n", name, point.commandV(), point.cutoffHz(), theory.cutoffHz(),
                    point.passGain(), theory.dcGain(), point.resonance(), theory.peak(), point.slopeDbPerOctave(),
                    theory.slopeDb());
        }
        System.out.printf("%s : THD %.4f, %.3f W%n", name, AudioModule.distortion(filter.harmonics()),
                filter.powerW());
        assertEquals(11, filter.points().size());
        return filter;
    }

    /** Les onze réglages, soit dix octaves de −5 à +5 V. */
    private static void assertFollowsTheory(Filter filter, java.util.function.DoubleFunction<SecondOrder> law,
            double cutoffTolerance, double peakTolerance) {
        for (Filter.Point point : filter.points()) {
            SecondOrder theory = law.apply(point.commandV());
            String at = " à " + point.commandV() + " V";
            Reports.assertClose(theory.cutoffHz(), point.cutoffHz(), cutoffTolerance, "coupure" + at);
            Reports.assertClose(theory.dcGain(), point.passGain(), 1.0e-2, "gain" + at);
            Reports.assertClose(theory.peak(), point.resonance(), peakTolerance, "crête" + at);
            // Au-delà de 2 kHz, la pente est lue près du bord de la plage : elle n'est plus comparée.
            if (theory.cutoffHz() < 2.0e3) {
                assertEquals(theory.slopeDb(), point.slopeDbPerOctave(), 0.3, "pente" + at);
            }
        }
    }

    @Test
    void vcfIsATwelveDecibelLowPass() {
        Filter filter = measureVcf("VCF", vcf(), pitch -> cascade(pitch, 1.0));
        // 2 % : courants de base et fuite sont dans le calcul au premier ordre seulement.
        assertFollowsTheory(filter, pitch -> cascade(pitch, 1.0), 2.0e-2, 1.0e-2);
        assertTrue(AudioModule.distortion(filter.harmonics()) < 0.05);
    }

    @Test
    void vcfWithJfetFollowersLosesAFewPercentOfCutoff() {
        double follower = jfetFollowerGain();
        System.out.printf("Suiveur JFET : gain %.4f%n", follower);
        Filter filter = measureVcf("VCF-JFET", jfetVcf(), pitch -> cascade(pitch, follower));
        // 3 % : le gain du suiveur est calculé au repos, avec un V_DS arrondi à 12 V.
        assertFollowsTheory(filter, pitch -> cascade(pitch, follower), 3.0e-2, 1.0e-2);
    }

    @Test
    void resonantVcfPeaksAtItsQ() {
        Filter filter = measureVcf("VCF-Q", resonantVcf(), OtaModulesTest::resonant);
        SecondOrder middle = resonant(0.0);
        double swingV = Distortion.LEVEL_V * middle.q() * divided(VCF_Q_INPUT_OHM + Modules.JACK_OHM, VCF_BASE_OHM);
        assertTrue(swingV < 20.0e-3, "écart d'entrée à la résonance, à ±5 V");
        // 3 % sur la crête : le retard des AOP, non compté, augmente un peu Q à haute fréquence.
        assertFollowsTheory(filter, OtaModulesTest::resonant, 2.0e-2, 3.0e-2);
    }

    // ---- VCF à quatre étages --------------------------------------------------------------------------------

    private static final double LADDER_F = 1.0e-9;
    private static final double LADDER_BIAS_OHM = 1.0e5;

    /** Quatre étages OTA-C de même courant ; le dernier revient sur l'entrée du premier avec un gain k. */
    private static AudioSheet fourPoles(double k) {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        for (int i = 1; i <= 4; i++) {
            sheet.resistor("RI" + i, LADDER_BIAS_OHM, "0", "I" + i);
        }
        return fourStages(sheet, k);
    }

    /** @param sheet entrée audio sur « IN », courants de commande sur « I1 » à « I4 » */
    private static AudioSheet fourStages(AudioSheet sheet, double k) {
        for (int i = 1; i <= 4; i++) {
            sheet.capacitor("C" + i, LADDER_F, "CAP" + i, "0")
                    .resistor("RP" + i, VCF_TOP_OHM, i == 1 ? "IN" : "S" + (i - 1), "P" + i)
                    .resistor("RB" + i, VCF_BASE_OHM, "P" + i, "0").resistor("RM" + i, VCF_TOP_OHM, "S" + i, "M" + i)
                    .resistor("RN" + i, VCF_BASE_OHM, "M" + i, "0");
            ota(sheet, "U" + i, "P" + i, "M" + i, "I" + i, "CAP" + i);
            Modules.opAmp(sheet, "U" + (4 + i), "CAP" + i, "S" + i, "S" + i);
        }
        return Modules.out(sheet.resistor("RK", VCF_TOP_OHM / k, "S4", "M1"), "JO", JackSignal.AUDIO, "S4");
    }

    /** Gain de boucle en continu, pertes des étages comprises : la boucle oscille à 4. */
    private static double fourPoleLoop(double k) {
        double biasA = 1.0e-4;
        for (int i = 0; i < 20; i++) {
            biasA = (RAIL_V - BIAS_SLOPE_V * Math.log(biasA / BIAS_SATURATION_A)) / LADDER_BIAS_OHM;
        }
        double gm = biasA / (2.0 * V_T);
        double go = biasA / OTA_EARLY_V + ISOLATION_S;
        double baseOhm = loadedBaseOhm(VCF_BASE_OHM, biasA);
        double stageS = gm * divided(VCF_TOP_OHM, baseOhm);
        double firstS = gm / VCF_TOP_OHM / ((1.0 + k) / VCF_TOP_OHM + 1.0 / baseOhm);
        return k * firstS / (firstS + go) * Math.pow(stageS / (stageS + go), 3.0);
    }

    /** Crête de H = 1 / ((1 + jx)⁴ + k), en multiples du gain continu : environ √2·(1 + k)/(4 − k), près de x = 1. */
    private static double fourPolePeak(double loop) {
        double lowest = Double.POSITIVE_INFINITY;
        for (double x = 0.7; x < 1.1; x += 1.0e-4) {
            double re = 1.0 - x * x; // (1 + jx)² = re + 2jx
            lowest = Math.min(lowest, Math.hypot(re * re - 4.0 * x * x + loop, 4.0 * re * x));
        }
        return (1.0 + loop) / lowest;
    }

    /**
     * Près de la limite, la crête dépend de (4 − k) : on en tire donc le gain de boucle, et c'est lui qu'on compare. Le
     * banc refusait ces filtres, qui sonnent pendant une centaine de périodes.
     */
    @Test
    void aFourPoleVcfIsMeasuredUpToTheEdgeOfOscillation() {
        for (double k : new double[] {3.6, 4.0, 4.1}) {
            Filter filter = Reports.accepted(Filter.class, fourPoles(k));
            assertEquals(Filter.Kind.LOW_PASS, filter.kind());
            Filter.Point point = filter.points().getFirst();
            double peak = point.resonance() * point.passGain() / point.gains().getFirst();
            double loop = 0.0; // par dichotomie : la crête croît avec le gain de boucle
            for (double stepK = 2.0; stepK > 1.0e-6; stepK /= 2.0) {
                loop += fourPolePeak(loop + stepK) < peak ? stepK : 0.0;
            }
            System.out.printf("VCF 4 pôles, k = %.1f : crête %.1f, gain de boucle %.4f (th. %.4f), THD %.5f%n", k, peak,
                    loop, fourPoleLoop(k), AudioModule.distortion(filter.harmonics()));
            Reports.assertClose(fourPoleLoop(k), loop, 5.0e-3, "gain de boucle à k = " + k);
        }
        Reports.refused(AudioReport.Reason.OSCILLATES, fourPoles(4.4));
    }

    /** L'un des plus gros modules qu'un joueur dessinera : 42 nœuds, résonant à toutes ses commandes. */
    @Test
    void aCommandedFourPoleVcfFitsUnderTheWorkCap() {
        AudioSheet sheet = exponential(Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN"), "I1", "I2", "I3", "I4");
        TestBoard board = TestBoard.mount(fourStages(sheet, 3.6).design());
        Filter filter = (Filter) AudioBench.measure(board);
        System.out.printf("VCF 4 pôles commandé : %d nœuds, %d pas, travail %.2f s%n", board.nodeCount(),
                board.budget().steps(), 1.0e-9 * board.budget().spentNs());
        assertEquals(11, filter.points().size());
        for (Filter.Point point : filter.points()) {
            assertTrue(point.resonance() > 5.0, point::toString);
        }
    }

    // ---- VCA ----------------------------------------------------------------------------------------------

    private static final double VCA_TOP_OHM = 5.6e4;
    private static final double VCA_BASE_OHM = 220.0;
    private static final double VCA_LOAD_OHM = 2.7e4;
    private static final double VCA_SET_OHM = 1.0e4;

    /** Source de courant commandée (AOP, NPN, miroir PNP), OTA, résistance de sortie, suiveur. */
    static AudioSheet vca() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        Modules.in(sheet, "JC", JackSignal.CONTROL, "CV").resistor("R1", 1.0e4, "D", "B")
                .resistor("R2", VCA_SET_OHM, "EM", "0").resistor("R3", 1.2e4, "Y", "IABC")
                .resistor("R4", VCA_TOP_OHM, "IN", "P").resistor("R5", VCA_BASE_OHM, "P", "0")
                .resistor("R6", VCA_BASE_OHM, "M", "0").resistor("R7", VCA_LOAD_OHM, "O", "0")
                .add("npn", "Q1", Map.of(), "B", "K", "EM");
        diode(sheet, "D1", "0", "B");
        pnp(sheet, "Q2", "K", "K", "VCC");
        pnp(sheet, "Q3", "K", "Y", "VCC");
        Modules.opAmp(sheet, "U1", "CV", "EM", "D");
        ota(sheet, "U2", "P", "M", "IABC", "O");
        Modules.opAmp(sheet, "U3", "O", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    /**
     * Fuite à 0 V, en ampères. Tirés de la base du miroir, donc recopiés : collecteur de Q1 (12 V sur 1 nS),
     * isolement du nœud (11,6 V) et jonction base-collecteur de Q3 (22,6 V). Ajoutés directement : cette même
     * jonction, puis l'isolement du collecteur de Q3 et de la broche I_ABC (11 V chacun).
     */
    private static final double VCA_LEAK_A = (12.2e-9 + 11.6e-9 + 22.6e-9) / 1.02 + 22.6e-9 + 11.0e-9 + 11.0e-9;

    /** I_ABC = V/10 kΩ · α(NPN) / (1 + 2/β) pour le miroir, β = 100, plus la fuite. */
    private static double vcaBiasA(double controlV) {
        return controlV / VCA_SET_OHM * (100.0 / 101.0) / (1.0 + 2.0 / 100.0) + VCA_LEAK_A;
    }

    private static double vcaGain(double controlV) {
        double biasA = vcaBiasA(controlV);
        double baseOhm = loadedBaseOhm(VCA_BASE_OHM, biasA);
        double loadOhm = 1.0 / (1.0 / VCA_LOAD_OHM + biasA / OTA_EARLY_V);
        return biasA / (2.0 * V_T) * divided(VCA_TOP_OHM + Modules.JACK_OHM, baseOhm) * loadOhm;
    }

    /** @return l'harmonique {@code k} de tanh(x·cos θ), à un facteur commun près */
    private static double tanhHarmonic(int k, double x) {
        int samples = 720;
        double sum = 0.0;
        for (int i = 0; i < samples; i++) {
            double angle = 2.0 * Math.PI * i / samples;
            sum += Math.tanh(x * Math.cos(angle)) * Math.cos(k * angle);
        }
        return sum;
    }

    @Test
    void vcaGainFollowsTheCommandAndDistortsLikeATanh() {
        ControlledAmplifier amplifier = Reports.accepted(ControlledAmplifier.class, vca());
        for (ControlledAmplifier.Point point : amplifier.points()) {
            System.out.printf("VCA %.1f V : gain %.5f (th. %.5f), repos %+.2f mV%n", point.controlV(), point.gain(),
                    vcaGain(point.controlV()), 1.0e3 * point.restV());
        }
        double openBiasA = vcaBiasA(5.0);
        double swingV = Distortion.LEVEL_V * divided(VCA_TOP_OHM + Modules.JACK_OHM,
                loadedBaseOhm(VCA_BASE_OHM, openBiasA));
        double x = swingV / (2.0 * V_T);
        double third = tanhHarmonic(3, x) / tanhHarmonic(1, x);
        double measured = Math.cos(amplifier.harmonics().get(2).phaseRad()) * amplifier.harmonics().get(2).level()
                / amplifier.harmonics().getFirst().level();
        System.out.printf("VCA : entrée %.2f mV, h3/h1 %.5f (th. %.5f), THD %.5f, fuite %.2e (%.1f dB), %.3f W%n",
                1.0e3 * swingV, measured, third, AudioModule.distortion(amplifier.harmonics()), amplifier.leak(),
                20.0 * Math.log10(amplifier.leak()), amplifier.powerW());

        assertEquals(ControlledAmplifier.Law.LINEAR, amplifier.law());
        assertTrue(swingV < 20.0e-3);
        for (ControlledAmplifier.Point point : amplifier.points()) {
            // 2 % : β des bipolaires et résistances de l'OTA au premier ordre. À 0 V, il ne reste que la fuite,
            // calculée avec des tensions de nœud arrondies : 5 %.
            double expected = vcaGain(point.controlV());
            double relative = point.controlV() == 0.0 ? 5.0e-2 : 2.0e-2;
            Reports.assertClose(expected, point.gain(), relative, "gain à " + point.controlV() + " V");
            assertEquals(0.0, point.restV(), 5.0e-3, "la commande ne doit pas s'entendre");
        }
        // 3 % : les courants de base de l'OTA, non linéaires, ne sont comptés que comme une résistance.
        Reports.assertClose(third, measured, 3.0e-2, "h3/h1");
        // 90 nA devant 485 µA : −74,6 dB.
        assertTrue(amplifier.leak() < 3.0e-4, "moins de −70 dB");
    }

    // ---- Enveloppes ---------------------------------------------------------------------------------------

    private static final double GATE_V = 5.0;
    private static final double AR_F = 1.0e-6;
    private static final double AR_ATTACK_OHM = 1.0e4;
    private static final double AR_RELEASE_OHM = 4.7e5;

    /**
     * Diode « idéale » : l'AOP compense sa chute, le nœud X suit la porte exactement. Attaque par 10 kΩ depuis X,
     * relâchement par 470 kΩ vers la porte.
     */
    static AudioSheet attackRelease() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G");
        Modules.opAmp(sheet, "U2", "G", "X", "DRV");
        diode(sheet, "D1", "DRV", "X").resistor("R1", AR_ATTACK_OHM, "X", "C").resistor("R2", AR_RELEASE_OHM, "C", "G")
                .capacitor("C1", AR_F, "C", "0");
        Modules.opAmp(sheet, "U1", "C", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.CONTROL, "OUT");
    }

    private static final double ADSR_ATTACK_OHM = 4.7e3;
    private static final double ADSR_DECAY_F = 1.0e-5;
    private static final double ADSR_DECAY_OHM = 1.0e5;
    private static final double ADSR_HOLD_OHM = 1.0e5;
    private static final double ADSR_F = 1.0e-6;

    /**
     * porte ─ diode idéale (U2, D1) ─ R1 ─ (R2 ∥ C2) ─ C, puis R3 ∥ C1 vers la masse. La diode isole au
     * relâchement.
     */
    static AudioSheet adsr() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G");
        Modules.opAmp(sheet, "U2", "G", "X", "DRV");
        diode(sheet, "D1", "DRV", "X").resistor("R1", ADSR_ATTACK_OHM, "X", "B").resistor("R2", ADSR_DECAY_OHM, "B", "C")
                .add("capacitor_polarized", "C2", Map.of("farads", ADSR_DECAY_F), "B", "C").resistor("R3", ADSR_HOLD_OHM, "C", "0")
                .capacitor("C1", ADSR_F, "C", "0");
        Modules.opAmp(sheet, "U1", "C", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.CONTROL, "OUT");
    }

    /** Porte ouverte : tension du condensateur de sortie, à chaque pas de temps, par la méthode d'Euler. */
    private interface Charge {

        double next(double stepS);
    }

    /**
     * Durées théoriques à 5 %, lues comme le banc les lit.
     *
     * @return {attaque, déclin, sommet, maintien}
     */
    private static double[] opening(Charge charge, double durationS) {
        double stepS = 1.0e-5;
        int count = (int) (durationS / stepS);
        double[] volts = new double[count];
        double peak = 0.0;
        int top = 0;
        for (int i = 1; i < count; i++) {
            volts[i] = charge.next(stepS);
            if (volts[i] > peak) {
                peak = volts[i];
                top = i;
            }
        }
        double sustain = volts[count - 1];
        int attack = 0;
        while (volts[attack] < peak * 0.95) {
            attack++;
        }
        int decay = count - 1;
        while (decay > top && volts[decay] - sustain <= 0.05 * (peak - sustain)) {
            decay--;
        }
        return new double[] {attack * stepS, (decay - top) * stepS, peak, sustain};
    }

    @Test
    void attackAndReleaseAreSetByTwoResistors() {
        // Porte ouverte, X = pointe du jack : C1 voit R1 et R2 vers 5 V, à travers le 1 kΩ du jack pour R2.
        double seenOhm = AR_RELEASE_OHM + Modules.JACK_OHM;
        double attackTauS = AR_F / (1.0 / seenOhm + AR_RELEASE_OHM / seenOhm / AR_ATTACK_OHM);
        double attackS = Math.log(20.0) * attackTauS;
        double releaseS = Math.log(20.0) * seenOhm * AR_F;
        Envelope envelope = Reports.accepted(Envelope.class, attackRelease());
        System.out.printf("AR : attaque %.3f ms (th. %.3f), relâchement %.4f s (th. %.4f), sommet %.3f V, "
                + "repos %.4f V, %.3f W%n", 1.0e3 * envelope.attackS(), 1.0e3 * attackS, envelope.releaseS(),
                releaseS, envelope.peakV(), envelope.restV(), envelope.powerW());
        // 1 % : charges RC exactes ; il ne reste que les erreurs de pas et de l'AOP.
        Reports.assertClose(attackS, envelope.attackS(), 1.0e-2, "attaque");
        Reports.assertClose(releaseS, envelope.releaseS(), 1.0e-2, "relâchement");
        Reports.assertClose(GATE_V, envelope.peakV(), 1.0e-2, "sommet");
        assertEquals(0.0, envelope.decayS());
    }

    @Test
    void adsrHasAPeakASustainAndItsOwnRelease() {
        double[] volts = {0.0, 0.0}; // sortie, puis C2
        Charge charge = stepS -> {
            double current = Math.max(0.0, (GATE_V - volts[0] - volts[1]) / ADSR_ATTACK_OHM);
            double out = current - volts[0] / ADSR_HOLD_OHM;
            double across = current - volts[1] / ADSR_DECAY_OHM;
            volts[0] += out * stepS / ADSR_F;
            volts[1] += across * stepS / ADSR_DECAY_F;
            return volts[0];
        };
        double[] theory = opening(charge, 10.0);
        // La diode se bloque : C1 se vide seul dans R3. C2 se vide à part dans R2.
        double releaseS = Math.log(20.0) * ADSR_HOLD_OHM * ADSR_F;
        Envelope envelope = Reports.accepted(Envelope.class, adsr());
        System.out.printf("ADSR : A %.2f ms (th. %.2f), D %.4f s (th. %.4f), S %.3f V (th. %.3f), R %.4f s (th. %.4f),"
                + " sommet %.3f V (th. %.3f), %.3f W%n", 1.0e3 * envelope.attackS(), 1.0e3 * theory[0],
                envelope.decayS(), theory[1], envelope.sustainV(), theory[3], envelope.releaseS(), releaseS,
                envelope.peakV(), theory[2], envelope.powerW());
        Reports.assertClose(theory[0], envelope.attackS(), 2.0e-2, "attaque");
        Reports.assertClose(theory[1], envelope.decayS(), 2.0e-2, "déclin");
        Reports.assertClose(theory[3], envelope.sustainV(), 1.0e-2, "maintien");
        Reports.assertClose(releaseS, envelope.releaseS(), 1.0e-2, "relâchement");
        Reports.assertClose(theory[2], envelope.peakV(), 1.0e-2, "sommet");
    }
}
