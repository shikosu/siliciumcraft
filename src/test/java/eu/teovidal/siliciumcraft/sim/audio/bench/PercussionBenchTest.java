package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class PercussionBenchTest {

    private static final double TANK_OHM = 1.0e4;

    @Test
    @DisplayName("Circuit bouchon : note, amortissement et courbe de la formule")
    void measuresADampedSine() {
        Percussion percussion = Drums.measured(Drums.tank(TANK_OHM));
        assertEquals(List.of(), percussion.commands());
        assertEquals(1, percussion.hits().size());
        assertEquals(0.0, percussion.restV(), 5.0e-3);
        HitTrace trace = HitTrace.of(percussion.hits().getFirst());
        double hz = Drums.tankPulsation(TANK_OHM) / (2.0 * Math.PI);
        Reports.assertClose(hz, trace.startHz(), 5.0e-3, "note de départ");
        Reports.assertClose(hz, trace.finalHz(), 5.0e-3, "note de fin");
        // L'enveloppe e^(−αt) passe sous 10 % à ln(10)/α ; la dernière crête est au plus une demi-période avant.
        double lengthS = Math.log(10.0) / Drums.tankDampingPerS(TANK_OHM);
        assertEquals(lengthS, trace.lengthS(HitTrace.HEARD_SHARE), 1.0 / hz);
        // Fin calculée comprise.
        int segment = 0;
        for (double timeS = 0.0; timeS < 0.2; timeS += 1.0e-4) {
            segment = trace.segmentAt(timeS, segment);
            assertEquals(Drums.tankV(TANK_OHM, timeS), trace.valueAt(segment, timeS), 0.01 * trace.peakV(),
                    "à " + timeS + " s");
        }
    }

    @Test
    @DisplayName("Grosse caisse : la note tombe à 46 Hz, l'accent la rend plus forte")
    void measuresAKickDrum() {
        Percussion kick = Drums.measured(Drums.kick(0.5, 0.5, 1.0, 1.0));
        assertEquals(List.of(JackSignal.PITCH, JackSignal.CONTROL), kick.commands());
        assertEquals(List.of(0.0), kick.pitchesV(), "RV5 au bout : l'entrée de hauteur n'agit pas");
        assertEquals(0.0, kick.accentsV().getFirst());
        assertEquals(5.0, kick.accentsV().getLast());
        assertTrue(kick.accentsV().size() >= 3, () -> "accents : " + kick.accentsV());

        HitTrace strong = HitTrace.of(kick.nearest(5.0, 0.0));
        HitTrace weak = HitTrace.of(kick.nearest(0.0, 0.0));
        assertEquals(46.1, strong.finalHz(), 0.5);
        assertTrue(strong.startHz() > 100.0, () -> "départ : " + strong.startHz() + " Hz");
        assertTrue(strong.peakV() > 8.0 * weak.peakV(), () -> strong.peakV() + " V contre " + weak.peakV() + " V");
        assertTrue(kick.powerW() > 0.05 && kick.powerW() < 0.3, () -> kick.powerW() + " W");
    }

    @Test
    @DisplayName("L'entrée de hauteur du kick retient la note en haut")
    void measuresThePitchInput() {
        Percussion kick = Drums.measured(Drums.kick(0.5, 0.5, 0.0, 1.0));
        // Trois accents, quatre hauteurs : une tolérance trop fine viderait le budget avant la quatrième.
        assertEquals(12, kick.hits().size(), () -> "accents " + kick.accentsV() + ", hauteurs " + kick.pitchesV());
        double low = HitTrace.of(kick.nearest(5.0, 0.0)).finalHz();
        double high = HitTrace.of(kick.nearest(5.0, 5.0)).finalHz();
        assertTrue(high > 1.5 * low, () -> low + " Hz, puis " + high + " Hz");
    }

    @Test
    void aShortClickHasNoNote() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").capacitor("C1", 1.0e-7, "G", "X")
                .resistor("R1", 1.0e4, "X", "0");
        Percussion click = Drums.measured(Modules.out(Modules.opAmp(sheet, "U1", "X", "OUT", "OUT"), "JO",
                JackSignal.AUDIO, "OUT"));
        HitTrace trace = HitTrace.of(click.hits().getFirst());
        assertEquals(0, trace.cycles());
        assertEquals(5.0 * 10.0 / 11.0, trace.peakV(), 0.1); // 1 kΩ du jack et 10 kΩ
    }

    /** Une petite entrée qui ne sert à rien n'est pas un motif de refus : le module donne bien un coup. */
    @Test
    void anUnusedAccentIsMeasuredAsWithoutEffect() {
        AudioSheet sheet = Modules.in(Drums.tank(TANK_OHM), "JC", JackSignal.CONTROL, "ACC")
                .resistor("R9", 1.0e4, "ACC", "0");
        Percussion percussion = Drums.measured(sheet);
        assertEquals(List.of(JackSignal.CONTROL), percussion.commands());
        assertEquals(1, percussion.hits().size());
    }

    // ---- Sortie décalée porte ouverte ------------------------------------------------------------------------------

    /** Un fil de la porte à la sortie : seul le saut de l'ouverture s'entend, pas la tension continue qui reste. */
    @Test
    void aSteadyOutputGivesAShortClick() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R1", 1.0e3, "G", "X")
                .resistor("R2", 1.0e5, "X", "0");
        Percussion percussion = Drums.measured(Modules.out(sheet, "JO", JackSignal.AUDIO, "X"));
        assertEquals(1, percussion.hits().size());
        HitTrace trace = HitTrace.of(percussion.hits().getFirst());
        assertEquals(0, trace.cycles());
        // Le passe-haut de 10 Hz efface l'échelon en e^(−t/τ), τ = 15,9 ms : −20 dB après 2,3 τ.
        Reports.assertClose(Math.log(10.0) / (2.0 * Math.PI * 10.0), trace.lengthS(HitTrace.HEARD_SHARE), 0.1,
                "durée du choc");
        // Jusqu'après l'écoute la plus longue : un décalage gardé referait un saut à la fin du coup.
        for (double timeS = 0.15; timeS < 1.2; timeS += 1.0e-4) {
            double v = trace.valueAt(trace.segmentAt(timeS, 0), timeS);
            assertEquals(0.0, v, 0.01 * trace.peakV(), "à " + timeS + " s");
        }
    }

    private static final double TOM_HZ = 100.0;
    private static final double TOM_Q = 20.0;
    /** Fuite de 200 kΩ de la porte vers le mélangeur : 5 V continus à la sortie. */
    private static final double LEAK_OHM = 2.0e5;
    private static final double NO_LEAK_OHM = 1.0e9;

    /** Circuit bouchon à 100 Hz, amplifié 20 fois par U2, qui ajoute aussi la porte à travers {@code leakOhm}. */
    private static AudioSheet tom(double leakOhm) {
        double pulsation = 2.0 * Math.PI * TOM_HZ;
        double farads = 1.0e-6;
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G");
        Modules.opAmp(sheet, "U0", "G", "B", "B");
        sheet.resistor("R1", TOM_Q / (pulsation * farads), "B", "X").capacitor("C1", farads, "X", "0")
                .add("inductor", "L1", Map.of("henrys", 1.0 / (pulsation * pulsation * farads)), "X", "0");
        Modules.opAmp(sheet, "U1", "X", "Y", "Y");
        sheet.resistor("R2", 1.0e4, "Y", "S").resistor("RF", 2.0e5, "S", "OUT").resistor("RL", leakOhm, "B", "S");
        return Modules.out(Modules.opAmp(sheet, "U2", "0", "S", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    /** @return la crête sur la période qui commence à cet instant, en volts */
    private static double tomPeakV(HitTrace trace, double fromS) {
        double peakV = 0.0;
        for (double timeS = fromS; timeS < fromS + 1.0 / TOM_HZ; timeS += 2.0e-5) {
            peakV = Math.max(peakV, Math.abs(trace.valueAt(trace.segmentAt(timeS, 0), timeS)));
        }
        return peakV;
    }

    @Test
    @DisplayName("5 V continus ajoutés à un tom ne changent ni sa note ni son amortissement")
    void aSteadyOffsetKeepsTheNoteAndTheDamping() {
        HitTrace plain = HitTrace.of(Drums.measured(tom(NO_LEAK_OHM)).hits().getFirst());
        HitTrace leaking = HitTrace.of(Drums.measured(tom(LEAK_OHM)).hits().getFirst());
        Reports.assertClose(TOM_HZ, leaking.finalHz(), 0.01, "note de fin");
        // Après 0,1 s, soit six constantes de temps du passe-haut, il ne reste que le sinus amorti.
        double plainRatio = tomPeakV(plain, 0.25) / tomPeakV(plain, 0.1);
        double leakingRatio = tomPeakV(leaking, 0.25) / tomPeakV(leaking, 0.1);
        Reports.assertClose(Math.log(plainRatio), Math.log(leakingRatio), 0.02, "amortissement entre 0,1 et 0,25 s");
        assertEquals(0.0, tomPeakV(leaking, 1.2), 0.01 * leaking.peakV(), "reste à 1,2 s, en volts");
    }

    /** τ = R·C = 1 s : la sortie monte trop lentement pour s'entendre, une fois sa composante continue retirée. */
    @Test
    void refusesASlowRise() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R1", 1.0e4, "G", "X")
                .capacitor("C1", 1.0e-4, "X", "0");
        Reports.refused(Reason.HIT_TOO_QUIET, Modules.out(sheet, "JO", JackSignal.AUDIO, "X"));
    }

    /** Sans pertes ou presque, 1 H et 100 nF portent la sortie à près de deux fois le rail du comparateur. */
    @Test
    void clampsAnOutputBeyondTheRecordedRange() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R1", 1.0e5, "VCC", "REF")
                .resistor("R2", 2.7e4, "REF", "0");
        Modules.opAmp(sheet, "U1", "G", "REF", "CMP");
        sheet.resistor("R3", 1.0e3, "CMP", "A").add("inductor", "L1", Map.of("henrys", 1.0), "A", "X")
                .capacitor("C1", 1.0e-7, "X", "0");
        Percussion percussion = Drums.measured(Modules.out(sheet, "JO", JackSignal.AUDIO, "X"));
        double limitV = Percussion.MAX_VOLT_STEPS * Percussion.VOLT_STEP_V;
        double highestV = percussion.hits().stream().flatMap(hit -> hit.points().stream())
                .mapToDouble(point -> Math.abs(point.volts())).max().orElseThrow();
        // La borne est atteinte : sans elle, le test ne prouverait rien.
        assertEquals(limitV, highestV, Percussion.VOLT_STEP_V);
        assertTrue(highestV <= limitV, () -> highestV + " V");
    }

    // ---- Entrées sans effet et budget de calcul --------------------------------------------------------------------

    /**
     * Résonateur à 200 Hz, Q = 100, frappé par une impulsion, puis amplifié.
     *
     * @param jacks 0 à 2 entrées qui ne sont reliées qu'à 10 kΩ : l'accent, puis la hauteur
     */
    private static AudioSheet quietTank(int jacks) {
        double pulsation = 2.0 * Math.PI * 200.0;
        double impedanceOhm = 2000.0; // √(L/C)
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").capacitor("C0", 1.0e-8, "G", "P")
                .resistor("R0", 1.0e4, "P", "0");
        Modules.opAmp(sheet, "U0", "P", "B", "B");
        sheet.resistor("R1", 100.0 * impedanceOhm, "B", "X")
                .capacitor("C1", 1.0 / (impedanceOhm * pulsation), "X", "0")
                .add("inductor", "L1", Map.of("henrys", impedanceOhm / pulsation), "X", "0")
                .resistor("RA", 1.0e3, "M", "0").resistor("RB", 3.3e4, "M", "OUT");
        Modules.opAmp(sheet, "U1", "X", "M", "OUT");
        if (jacks > 0) {
            Modules.in(sheet, "JC", JackSignal.CONTROL, "ACC").resistor("R90", 1.0e4, "ACC", "0");
        }
        if (jacks > 1) {
            Modules.in(sheet, "JP", JackSignal.PITCH, "CV").resistor("R91", 1.0e4, "CV", "0");
        }
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    @Test
    @DisplayName("Des jacks sans effet ne changent ni la durée du coup ni leur nombre")
    void unusedInputsDoNotShortenTheHit() {
        double aloneS = HitTrace.of(Drums.measured(quietTank(0)).hits().getFirst()).lengthS(HitTrace.HEARD_SHARE);
        for (int jacks = 1; jacks <= 2; jacks++) {
            Percussion percussion = Drums.measured(quietTank(jacks));
            assertEquals(jacks, percussion.commands().size());
            assertEquals(1, percussion.hits().size(), jacks + " jack(s)");
            Reports.assertClose(aloneS, HitTrace.of(percussion.hits().getFirst()).lengthS(HitTrace.HEARD_SHARE), 0.01,
                    "durée avec " + jacks + " jack(s)");
        }
    }

    /**
     * Le coup à hauteur nulle est celui du circuit bouchon, peu cher. Porte ouverte et hauteur à +5 V, M1 et M2
     * conduisent ensemble et libèrent un oscillateur à plusieurs dizaines de kilohertz : son coup dépasse à lui seul le
     * plafond de travail. Le test coûte donc un essai entier, environ huit secondes.
     */
    @Test
    void keepsTheMeasuredHitsWhenTheBudgetRunsOut() {
        AudioSheet sheet = Modules.in(Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G"), "JP",
                JackSignal.PITCH, "CV");
        sheet.resistor("R1", TANK_OHM, "G", "X").capacitor("C1", Drums.TANK_FARADS, "X", "0")
                .add("inductor", "L1", Map.of("henrys", Drums.TANK_HENRYS), "X", "0");
        Modules.opAmp(sheet, "U1", "X", "TANK", "TANK");
        // Tant que EN est haut, D1 tient P au-dessus de la butée de l'AOP : l'oscillateur est arrêté.
        sheet.resistor("R2", 1.0e3, "VCC", "EN").add("nmos", "M1", Map.of(), "G", "EN", "MID")
                .add("nmos", "M2", Map.of(), "CV", "MID", "0").add("diode", "D1", Map.of(), "EN", "P")
                .resistor("R3", 1.0e5, "OSC", "P").resistor("R4", 1.0e5, "P", "0").resistor("R5", 1.0e4, "OSC", "N")
                .capacitor("C2", 1.0e-9, "N", "0");
        Modules.opAmp(sheet, "U2", "P", "N", "OSC");
        sheet.resistor("R6", 1.0e3, "TANK", "OUT").resistor("R7", 1.0e5, "OSC", "OUT");
        Percussion percussion = Drums.measured(Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
        assertEquals(List.of(JackSignal.PITCH), percussion.commands());
        assertEquals(1, percussion.hits().size());
        assertEquals(List.of(0.0), percussion.pitchesV());
    }

    @Test
    void refusesAHitThatCannotBeHeard() {
        List<String> values = Reports.refused(Reason.HIT_TOO_QUIET, Drums.tank(1.0e6));
        assertEquals("0.1", values.get(1));
    }

    @Test
    void refusesASoundThatLastsAsLongAsTheGate() {
        // Porte fermée, M1 ne conduit pas, X est à 12 V et M2 tient le condensateur à 0 V : l'oscillateur est arrêté.
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R4", 1.0e5, "G", "0")
                .add("nmos", "M1", Map.of(), "G", "X", "0").resistor("R6", 1.0e4, "VCC", "X").oscillator()
                .add("diode", "D1", Map.of(), "N", "Y").add("nmos", "M2", Map.of(), "X", "Y", "0");
        Reports.refused(Reason.NEVER_FADES, Modules.out(sheet, "JO", JackSignal.AUDIO, "OSC"));
    }

    @Test
    void refusesAResonatorThatOscillatesAlone() {
        Reports.refused(Reason.OSCILLATES, Drums.kick(0.5, 0.0, 1.0, 1.0));
    }
}
