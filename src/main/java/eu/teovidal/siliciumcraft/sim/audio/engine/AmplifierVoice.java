package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier.Law;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Ampli commandé qui joue : il redonne le gain et la tension de repos mesurés à chaque commande, la réponse en
 * fréquence et la distorsion à ±5 V (voir {@code docs/15-AUDIO.md} §7). La réponse et la distorsion sont celles de la
 * commande la plus ouverte, de gain g_o à 1 kHz.
 *
 * <pre>
 *   son ──► courbe de distorsion ──► × g(commande)/g_o ──► réponse en fréquence ──► + repos(commande) ──► sortie
 * </pre>
 *
 * <p>La commande est lue à chaque échantillon (48 kHz) et monte à 96 kHz par les mêmes filtres que le son : elle arrive
 * au multiplieur à la même heure que lui, sans marches ni images. La loi est lue ensuite, à 96 kHz : une exponentielle
 * crée des harmoniques de la commande, qui se replieraient à 48 kHz.
 */
public final class AmplifierVoice implements ModuleVoice {

    /** Fréquence à laquelle le banc lit le gain et mesure la distorsion d'un ampli, en hertz. */
    private static final double GAIN_HZ = 1.0e3;
    /** Plancher du banc, −120 dB : aucun gain n'est plus petit dans une loi en décibels, sans unité. */
    private static final double MIN_GAIN = 1.0e-6;
    /** Au-delà, la fiche est abîmée, sans unité. */
    private static final double MAX_GAIN = 1.0e4;

    private static final List<JackSignal> INPUTS = List.of(JackSignal.AUDIO, JackSignal.CONTROL);

    private final boolean exponential;
    private final double[] controlsV;
    private final double[] gains;
    private final double[] restsV;
    private final double openGain;
    private final ResponseFilter response;
    private final SoundPath path;

    private final SoundPath commandPath;
    /** Tension de repos en volts, à 96 kHz. */
    private final double[] rests = new double[2 * MAX_BLOCK];
    private final OvershootGuard guard = new OvershootGuard();
    /** Résultat de {@link #read} pour la dernière commande : la tension de repos. */
    private double restV;

    /** Ajuste le modèle : quelques millisecondes. */
    public AmplifierVoice(ControlledAmplifier amplifier) {
        List<ControlledAmplifier.Point> points = amplifier.points();
        this.exponential = amplifier.law() == Law.EXPONENTIAL;
        this.controlsV = new double[points.size()];
        this.gains = new double[points.size()];
        this.restsV = new double[points.size()];
        double open = MIN_GAIN;
        for (int i = 0; i < controlsV.length; i++) {
            ControlledAmplifier.Point point = points.get(i);
            controlsV[i] = point.controlV();
            gains[i] = point.gain() >= 0.0 ? Math.min(point.gain(), MAX_GAIN) : 0.0;
            restsV[i] = Double.isFinite(point.restV()) ? SampleGuard.clampToRails(point.restV()) : 0.0;
            open = Math.max(open, gains[i]);
        }
        this.openGain = open;
        this.response = new ResponseFilter(amplifier.response(), GAIN_HZ);
        this.path = new SoundPath(Waveshaper.of(amplifier.harmonics(), openGain, response.behind()));
        this.commandPath = path.follower();
    }

    @Override
    public List<JackSignal> inputs() {
        return INPUTS;
    }

    @Override
    public void process(double[][] inputs, double[] output, int count) {
        double[] signal = path.enter(inputs[0], count);
        double[] command = commandPath.enter(inputs[1], count);
        guard.limit(inputs[1], command, count);
        for (int i = 0; i < 2 * count; i++) {
            signal[i] *= read(command[i]) / openGain;
            rests[i] = restV;
        }
        response.process(signal, count);
        for (int i = 0; i < 2 * count; i++) {
            signal[i] += rests[i];
        }
        path.leave(output, count);
    }

    /** @return le gain à 1 kHz à cette commande, sans unité ; hors des mesures, celui du bout */
    double gainAt(double controlV) {
        return read(controlV);
    }

    /** @return la tension de sortie sans son à cette commande, en volts */
    double restAt(double controlV) {
        read(controlV);
        return restV;
    }

    /** @return le gain à cette commande ; la tension de repos est laissée dans {@link #restV} */
    private double read(double controlV) {
        int after = 1;
        while (after < controlsV.length - 1 && controlV > controlsV[after]) {
            after++;
        }
        int before = after - 1;
        double part = (controlV - controlsV[before]) / (controlsV[after] - controlsV[before]);
        part = part > 0.0 ? Math.min(part, 1.0) : 0.0; // et 0 pour des commandes aberrantes (NaN)
        restV = restsV[before] + part * (restsV[after] - restsV[before]);
        // Aux points mesurés, la mesure elle-même, sans arrondi.
        if (part == 0.0) {
            return gains[before];
        }
        if (part == 1.0) {
            return gains[after];
        }
        if (!exponential) {
            return gains[before] + part * (gains[after] - gains[before]);
        }
        double from = Math.max(MIN_GAIN, gains[before]);
        return from * Math.exp(part * Math.log(Math.max(MIN_GAIN, gains[after]) / from));
    }

    /** @return le retard du son dans le grave, sans compter celui du filtre lui-même, en secondes */
    double delayS() {
        return path.delayS();
    }
}
