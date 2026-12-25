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
        assertTrue(kick.pitchesV().size() >= 3, () -> "hauteurs : " + kick.pitchesV());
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
