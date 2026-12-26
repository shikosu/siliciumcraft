package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class EnvelopeBenchTest {

    /** Temps de réponse à 5 % d'une charge RC : R·C·ln 20. */
    private static final double RESPONSE = Math.log(20.0);

    private static AudioSheet follower(AudioSheet sheet) {
        return Modules.out(Modules.opAmp(sheet, "U1", "C", "OUT", "OUT"), "JO", JackSignal.CONTROL, "OUT");
    }

    @Test
    void measuresAnRcEnvelope() {
        double ohms = 9.9e4; // avec le 1 kΩ du jack : 100 kΩ
        Envelope envelope = Reports.accepted(Envelope.class, follower(Modules.in(new AudioSheet(), "JG", JackSignal.GATE,
                "GATE").resistor("R1", ohms, "GATE", "C").capacitor("C1", 1.0e-6, "C", "0")));
        Reports.assertClose(RESPONSE * 0.1, envelope.attackS(), 1.0e-2, "attaque");
        Reports.assertClose(RESPONSE * 0.1, envelope.releaseS(), 1.0e-2, "relâchement");
        assertEquals(0.0, envelope.decayS());
        assertEquals(5.0, envelope.sustainV(), 5.0e-3);
        // La courbe enregistrée, résumée à 32 points, reste à 1 % de la charge exacte.
        for (Envelope.Point point : envelope.opened()) {
            assertEquals(5.0 * (1.0 - Math.exp(-point.timeS() / 0.1)), point.volts(), 0.05);
        }
    }

    @Test
    void measuresAnAttackFasterThanTheRelease() {
        Envelope envelope = Reports.accepted(Envelope.class, Modules.attackRelease());
        // Porte fermée, la diode est bloquée : il reste R_2 et le 1 kΩ du jack.
        Reports.assertClose(RESPONSE * (Modules.RELEASE_OHM + Modules.JACK_OHM) * Modules.ENVELOPE_F,
                envelope.releaseS(), 1.0e-2, "relâchement");
        // Porte ouverte, les deux résistances sont en parallèle ; la diode se bloque avant la fin et ralentit la charge.
        double parallelOhm = Modules.JACK_OHM + 1.0 / (1.0 / Modules.ATTACK_OHM + 1.0 / Modules.RELEASE_OHM);
        double fastestS = RESPONSE * parallelOhm * Modules.ENVELOPE_F;
        assertTrue(envelope.attackS() > fastestS && envelope.attackS() < 2.0 * fastestS, envelope::toString);
    }

    @Test
    void measuresADecayTowardsTheSustain() {
        // La porte passe par 1 µF, avec 100 kΩ en parallèle : un sommet, puis un plateau à la moitié.
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "GATE")
                .resistor("R1", 1.0e5, "GATE", "C").capacitor("C1", 1.0e-6, "GATE", "C").resistor("R2", 1.0e5, "C", "0");
        Envelope envelope = Reports.accepted(Envelope.class, follower(sheet));
        assertEquals(5.0 * 100.0 / 201.0, envelope.sustainV(), 1.0e-2);
        assertTrue(envelope.peakV() > 4.9, envelope::toString);
        // Du sommet au plateau : τ = (R1 ∥ R2)·C = 50 ms, à 1 % près à cause du 1 kΩ du jack.
        Reports.assertClose(RESPONSE * 0.05, envelope.decayS(), 0.03, "déclin");
    }

    /** Un maintien nul : la fin d'une longue note ne dit rien, seule une porte fermée au sommet montre le relâchement. */
    @Test
    void measuresAGateClosedAtThePeak() {
        Envelope envelope = HardSheets.envelope(HardSheets.gatedDecay());
        assertEquals(0.0, envelope.sustainV(), 1.0e-2);
        assertEquals(envelope.peakV(), envelope.closedAtPeak().getFirst().volts(), 1.0e-2);
        // Porte fermée, la diode bloque et 1 µF se vide seul dans 10 kΩ : τ = 10 ms, contre 154 ms porte ouverte.
        for (Envelope.Point point : envelope.closedAtPeak()) {
            assertEquals(envelope.peakV() * Math.exp(-point.timeS() / 0.01), point.volts(), 0.05, point::toString);
        }
        // Porte ouverte, 4,7 kΩ et 10 µF en série avec 10 kΩ ∥ 1 µF : pôle lent de 4,7e-4·s² + 0,157·s + 1.
        double slowS = (0.157 + Math.sqrt(0.157 * 0.157 - 4.0 * 4.7e-4)) / 2.0;
        Reports.assertClose(RESPONSE * slowS, envelope.decayS(), 0.02, "déclin");
    }

    @Test
    void withoutADecayBothReleasesAreTheSame() {
        Envelope envelope = Reports.accepted(Envelope.class, Modules.attackRelease());
        assertEquals(envelope.closed(), envelope.closedAtPeak());
    }

    @Test
    void refusesAnOutputThatIgnoresTheGate() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "GATE").resistor("R1", 1.0e5, "GATE", "C")
                .resistor("R2", 1.0e4, "C", "0");
        assertEquals("1", Reports.refused(Reason.NO_RISE, follower(sheet)).get(1));
    }

    @Test
    void refusesAnEnvelopeThatNeverFalls() {
        // Un détecteur de crête : la diode charge 10 µF, que rien ne décharge.
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "GATE")
                .add("diode", "D1", Map.of(), "GATE", "C").capacitor("C1", 1.0e-5, "C", "0");
        Reports.refused(Reason.NEVER_RETURNS, follower(sheet));
    }
}
