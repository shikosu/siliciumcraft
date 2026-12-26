package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;

/**
 * Hauteur en volts → fréquence, amplitude et composante continue. Les notes mesurées sont reliées par des cubiques
 * monotones (Fritsch-Carlson), sur log₂(f) pour la fréquence, puis tabulées finement : par échantillon, il ne reste
 * qu'une interpolation linéaire. Hors des notes mesurées, on garde la note du bout.
 */
final class PitchCurve {

    /** Réglages à une hauteur donnée. */
    static final class Reading {
        /** Avance de la phase par échantillon, en périodes : de 0 à 0,5. */
        double increment;
        /** Rapport à la forme mesurée (sans unité), fondu des notes trop aiguës compris. */
        double gain;
        /** Composante continue, en volts. */
        double meanV;
        /** Rang de table, deux par octave à partir de {@link WaveTables#LOWEST_TABLE_HZ}. */
        double level;
    }

    /** Pas de la table : erreur sous 0,02 cent tant que log₂(f) courbe de moins de 40 octaves par V². */
    private static final int POINTS_PER_VOLT = 512;
    /** Taille limite, pour un item aux hauteurs aberrantes. */
    private static final int MAX_POINTS = 1 << 14;
    /** Bornes d'une fréquence aberrante, en hertz. */
    private static final double MIN_NOTE_HZ = 1.0e-4;
    private static final double MAX_NOTE_HZ = 1.0e6;
    /** Bornes d'un item modifié : hauteurs et tensions plus grandes n'ont pas de sens ; en volts. */
    private static final double MAX_PITCH_V = 100.0;
    private static final double MAX_SIGNAL_V = 100.0;
    /**
     * Écart minimal entre deux notes, en volts. Plus serrées, elles tiennent dans un pas de la table, et leur pente
     * peut dépasser les plus grands nombres.
     */
    private static final double MIN_GAP_V = 1.0e-3;
    private static final double MIN_REFERENCE_V = 1.0e-6;
    /** Au-delà, la note s'éteint en fondu : même son fondamental finirait par se replier, en hertz. */
    private static final double FADE_FROM_HZ = 2.0e4;
    private static final double FADE_TO_HZ = 2.3e4;

    private final double[] pitchesV;
    private final double[] log2Hz;
    private final double[] log2Tangents;

    private final double firstV;
    private final double pointsPerVolt;
    private final double[] increments;
    private final double[] gains;
    private final double[] meansV;
    private final double[] levels;

    PitchCurve(AudioModule.Oscillator module) {
        List<AudioModule.Oscillator.Note> notes = playable(module.notes());
        int n = notes.size();
        pitchesV = new double[n];
        log2Hz = new double[n];
        double[] amplitudesV = new double[n];
        double[] means = new double[n];
        for (int i = 0; i < n; i++) {
            AudioModule.Oscillator.Note note = notes.get(i);
            pitchesV[i] = note.pitchV();
            double hz = note.frequencyHz() > MIN_NOTE_HZ ? Math.min(note.frequencyHz(), MAX_NOTE_HZ) : MIN_NOTE_HZ;
            log2Hz[i] = log2(hz);
            amplitudesV[i] = bounded(note.amplitudeV());
            means[i] = bounded(note.meanV());
        }
        log2Tangents = tangents(pitchesV, log2Hz);
        double[] amplitudeTangents = tangents(pitchesV, amplitudesV);
        double[] meanTangents = tangents(pitchesV, means);
        double referenceV = module.reference().amplitudeV();

        firstV = pitchesV[0];
        double spanV = pitchesV[n - 1] - firstV;
        int points = n == 1 ? 1 : (int) Math.min(MAX_POINTS, Math.ceil(spanV * POINTS_PER_VOLT) + 1);
        pointsPerVolt = points == 1 ? 0.0 : (points - 1) / spanV;
        increments = new double[points];
        gains = new double[points];
        meansV = new double[points];
        levels = new double[points];
        for (int i = 0; i < points; i++) {
            double pitchV = points == 1 ? firstV : firstV + i / pointsPerVolt;
            double log2 = cubic(pitchesV, log2Hz, log2Tangents, pitchV);
            double hz = Math.pow(2.0, log2);
            double fade = Math.max(0.0, Math.min(1.0, (FADE_TO_HZ - hz) / (FADE_TO_HZ - FADE_FROM_HZ)));
            increments[i] = Math.min(0.5, hz / ModuleVoice.RATE_HZ);
            gains[i] = referenceV > MIN_REFERENCE_V ? fade * cubic(pitchesV, amplitudesV, amplitudeTangents, pitchV) / referenceV
                    : 0.0;
            meansV[i] = cubic(pitchesV, means, meanTangents, pitchV);
            levels[i] = 2.0 * (log2 - log2(WaveTables.LOWEST_TABLE_HZ));
        }
    }

    /** Remplit {@code reading} pour une hauteur finie, en volts. N'alloue rien. */
    void read(double pitchV, Reading reading) {
        int last = increments.length - 1;
        double at = Math.max(0.0, Math.min(last, (pitchV - firstV) * pointsPerVolt));
        int i = Math.min((int) at, Math.max(0, last - 1));
        int j = Math.min(i + 1, last);
        double t = at - i;
        reading.increment = increments[i] + t * (increments[j] - increments[i]);
        reading.gain = gains[i] + t * (gains[j] - gains[i]);
        reading.meanV = meansV[i] + t * (meansV[j] - meansV[i]);
        reading.level = levels[i] + t * (levels[j] - levels[i]);
    }

    /** @return la fréquence de la cubique, sans la table : la référence des tests, en hertz */
    double exactHz(double pitchV) {
        return Math.pow(2.0, cubic(pitchesV, log2Hz, log2Tangents, pitchV));
    }

    /** Les notes d'un module montent déjà ; on écarte celles qui fausseraient la table : aberrantes ou trop serrées. */
    private static List<AudioModule.Oscillator.Note> playable(List<AudioModule.Oscillator.Note> notes) {
        List<AudioModule.Oscillator.Note> kept = new ArrayList<>();
        for (AudioModule.Oscillator.Note note : notes) {
            boolean apart = kept.isEmpty() || note.pitchV() - kept.getLast().pitchV() >= MIN_GAP_V;
            if (Math.abs(note.pitchV()) <= MAX_PITCH_V && apart) {
                kept.add(note);
            }
        }
        return kept.isEmpty() ? List.of(new AudioModule.Oscillator.Note(0.0, MIN_NOTE_HZ, 0.0, 0.0)) : kept;
    }

    /** Pentes aux points, selon Fritsch et Carlson (1980) : la courbe ne dépasse jamais les mesures. */
    private static double[] tangents(double[] x, double[] y) {
        int n = x.length;
        double[] m = new double[n];
        if (n < 2) {
            return m;
        }
        double[] slopes = new double[n - 1];
        for (int i = 0; i < n - 1; i++) {
            double slope = (y[i + 1] - y[i]) / (x[i + 1] - x[i]);
            slopes[i] = Double.isFinite(slope) ? slope : 0.0;
        }
        m[0] = slopes[0];
        m[n - 1] = slopes[n - 2];
        for (int i = 1; i < n - 1; i++) {
            m[i] = slopes[i - 1] * slopes[i] > 0.0 ? (slopes[i - 1] + slopes[i]) / 2.0 : 0.0;
        }
        for (int i = 0; i < n - 1; i++) {
            if (slopes[i] == 0.0) {
                m[i] = 0.0;
                m[i + 1] = 0.0;
                continue;
            }
            double a = m[i] / slopes[i];
            double b = m[i + 1] / slopes[i];
            double norm = Math.hypot(a, b);
            if (norm > 3.0) { // hors du disque de rayon 3, la monotonie n'est plus garantie
                m[i] = 3.0 / norm * a * slopes[i];
                m[i + 1] = 3.0 / norm * b * slopes[i];
            }
        }
        return m;
    }

    /** Cubique d'Hermite ; hors des points, la valeur du bout. */
    private static double cubic(double[] x, double[] y, double[] m, double at) {
        int n = x.length;
        if (at <= x[0]) {
            return y[0];
        }
        if (at >= x[n - 1]) {
            return y[n - 1];
        }
        int i = 0;
        while (at > x[i + 1]) {
            i++;
        }
        double h = x[i + 1] - x[i];
        double t = (at - x[i]) / h;
        double t2 = t * t;
        double t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * h * m[i]
                + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * h * m[i + 1];
    }

    /** @return la tension bornée ; 0 si elle n'est pas finie */
    static double bounded(double volts) {
        return Double.isFinite(volts) ? Math.max(-MAX_SIGNAL_V, Math.min(MAX_SIGNAL_V, volts)) : 0.0;
    }

    private static double log2(double value) {
        return Math.log(value) / Math.log(2.0);
    }
}
