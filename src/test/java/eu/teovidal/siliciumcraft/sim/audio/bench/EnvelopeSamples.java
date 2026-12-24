package eu.teovidal.siliciumcraft.sim.audio.bench;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Accès, pour les tests du moteur rapide, aux modules dessinés dans les tests du banc. */
public final class EnvelopeSamples {

    /** Constantes de temps de l'attaque-relâchement à AOP, d'après {@code OtaModulesTest}. */
    public static final double AR_ATTACK_TAU_S;
    public static final double AR_RELEASE_TAU_S;

    static {
        double seenOhm = 4.7e5 + Modules.JACK_OHM;
        AR_ATTACK_TAU_S = 1.0e-6 / (1.0 / seenOhm + 4.7e5 / seenOhm / 1.0e4);
        AR_RELEASE_TAU_S = seenOhm * 1.0e-6;
    }

    private EnvelopeSamples() {
    }

    public static Envelope attackRelease() {
        return Reports.accepted(Envelope.class, OtaModulesTest.attackRelease());
    }

    public static Envelope adsr() {
        return Reports.accepted(Envelope.class, OtaModulesTest.adsr());
    }

    /** La porte passe par un condensateur : une impulsion, puis plus rien. */
    public static Envelope percussive() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "GATE").capacitor("C1", 1.0e-6, "GATE", "C")
                .resistor("R1", 1.0e5, "C", "0");
        return Reports.accepted(Envelope.class,
                Modules.out(Modules.opAmp(sheet, "U1", "C", "OUT", "OUT"), "JO", JackSignal.CONTROL, "OUT"));
    }

    public static Converter converter(int bits) {
        return Reports.accepted(Converter.class, Modules.ladder(bits, bits > 8 ? 1.0e5 : 1.0e4, false));
    }
}
