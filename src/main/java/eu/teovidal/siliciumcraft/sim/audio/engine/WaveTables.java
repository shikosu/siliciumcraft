package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.dsp.Fft;

/**
 * La forme d'onde sans repliement : une table par demi-octave, qui ne contient que les harmoniques permis à ses notes.
 * La forme est centrée (sans composante continue), dans les volts de la note mesurée.
 *
 * <ul>
 * <li>Au dernier quart de chaque demi-octave, fondu continu vers la table suivante : les deux sont permises à la
 * note jouée, donc ni claquement ni repliement. La bande va toujours au moins jusqu'à 18 kHz.</li>
 * <li>Sous {@link #LOWEST_TABLE_HZ} (LFO), des tables demanderaient des milliers d'harmoniques : on joue les sauts par
 * leur formule, lissés sur quatre échantillons (polyBLEP cubique), plus le reste lu dans une petite table.</li>
 * </ul>
 */
final class WaveTables {

    /** Plus grave note servie par les tables, en hertz. */
    static final double LOWEST_TABLE_HZ = 20.0;
    /** Un harmonique k est gardé si k·f_max est sous cette fréquence : il se replierait au-dessus de 20 kHz, en hertz. */
    private static final double HARMONIC_LIMIT_HZ = 2.8e4;
    /** Harmoniques d'une table, au plus : 990 suffisent à la plus grave (28 kHz / 28,3 Hz). */
    private static final int MAX_TABLE_HARMONICS = 1024;
    /** La dernière table est celle dont la note maximale dépasse la limite : elle est muette. */
    private static final int TABLES = 1 + (int) Math.ceil(
            2.0 * Math.log(HARMONIC_LIMIT_HZ / LOWEST_TABLE_HZ) / Math.log(2.0));
    /**
     * Points par période du dernier harmonique. Avec l'interpolation de Lagrange d'ordre 3, le repliement d'une dent
     * de scie reste alors sous −90 dB ; avec 8 points il montait à −75 dB. En linéaire, il en faudrait huit fois plus.
     */
    private static final int POINTS_PER_HARMONIC = 16;
    private static final int MIN_POINTS = 128;
    /** Part de chaque demi-octave passée en fondu vers la table suivante. */
    private static final double CROSSFADE = 0.25;
    /** Rang de table sous {@code 0} à partir duquel seule la formule joue : 16 Hz. */
    private static final double DIRECT_LEVEL = 2.0 * Math.log(16.0 / LOWEST_TABLE_HZ) / Math.log(2.0);

    private final float[][] tables = new float[TABLES][];
    /** La forme sans ses sauts : harmoniques mesurés seuls. */
    private final float[] rest;
    private final double[] jumpPhases;
    private final double[] jumpHeights;

    /** @param wave une période : des moyennes sur des durées égales */
    WaveTables(List<Double> wave) {
        int n = wave.size();
        double[] cells = new double[n];
        for (int i = 0; i < n; i++) {
            cells[i] = PitchCurve.bounded(wave.get(i));
        }
        List<WaveJumps.Jump> jumps = WaveJumps.find(cells);
        jumpPhases = jumps.stream().mapToDouble(WaveJumps.Jump::phase).toArray();
        jumpHeights = jumps.stream().mapToDouble(WaveJumps.Jump::height).toArray();

        double[] real = new double[MAX_TABLE_HARMONICS + 1];
        double[] imaginary = new double[MAX_TABLE_HARMONICS + 1];
        int measured = n / 2 - 1; // rang 127 pour 256 cases
        transform(withoutJumps(cells), real, imaginary, measured);
        rest = synthesize(real, imaginary, measured);
        addJumps(real, imaginary);
        for (int t = 0; t < TABLES; t++) {
            double highestHz = LOWEST_TABLE_HZ * Math.pow(2.0, (t + 1) / 2.0);
            int harmonics = Math.min(MAX_TABLE_HARMONICS, (int) (HARMONIC_LIMIT_HZ / highestHz));
            tables[t] = synthesize(real, imaginary, harmonics);
        }
    }

    /**
     * @param phase     de 0 à 1
     * @param increment avance de la phase par échantillon
     * @param level     rang de table de la note : 2·log₂(f / {@link #LOWEST_TABLE_HZ})
     * @return la forme, en volts de la note mesurée
     */
    double sample(double phase, double increment, double level) {
        if (level >= 0.0) {
            double at = Math.min(level, TABLES - 1.0);
            int low = Math.min((int) at, TABLES - 2);
            double mix = (at - low - (1.0 - CROSSFADE)) / CROSSFADE;
            double value = read(tables[low], phase);
            return mix <= 0.0 ? value : value + mix * (read(tables[low + 1], phase) - value);
        }
        double direct = direct(phase, increment);
        if (level <= DIRECT_LEVEL) {
            return direct;
        }
        double value = read(tables[0], phase);
        return value + level / DIRECT_LEVEL * (direct - value);
    }

    /** @return la mémoire prise par les tables, en octets */
    int memoryBytes() {
        int points = rest.length;
        for (float[] table : tables) {
            points += table.length;
        }
        return points * Float.BYTES;
    }

    /** Note très grave : le reste, plus chaque saut écrit par sa formule. */
    private double direct(double phase, double increment) {
        double value = read(rest, phase);
        for (int j = 0; j < jumpPhases.length; j++) {
            double since = phase - jumpPhases[j];
            if (since < 0.0) {
                since += 1.0;
            }
            double saw = 0.5 - since; // dent de scie de moyenne nulle, qui monte de 1 au saut
            if (since < 2.0 * increment) {
                saw -= blep(-since / increment);
            } else if (1.0 - since < 2.0 * increment) {
                saw += blep((since - 1.0) / increment);
            }
            value += jumpHeights[j] * saw;
        }
        return value;
    }

    /**
     * Écart entre un échelon lissé par une B-spline cubique et l'échelon net, avant le saut.
     *
     * @param x distance au saut en échantillons, de −2 à 0
     */
    private static double blep(double x) {
        if (x < -1.0) {
            double u = x + 2.0;
            return u * u * u * u / 24.0;
        }
        return 0.5 + x * (2.0 / 3.0 - x * x * (1.0 / 3.0 + x / 8.0));
    }

    /** Lecture par le polynôme de Lagrange à quatre points ; la longueur est une puissance de 2. */
    private static double read(float[] table, double phase) {
        int mask = table.length - 1;
        double at = phase * table.length;
        int i = (int) at;
        double t = at - i;
        double before = table[(i - 1) & mask];
        double here = table[i & mask];
        double next = table[(i + 1) & mask];
        double after = table[(i + 2) & mask];
        return here + t * (next - before / 3.0 - here / 2.0 - after / 6.0
                + t * ((before + next) / 2.0 - here
                + t * ((after - before) / 6.0 + (here - next) / 2.0)));
    }

    /** Retire de chaque case la moyenne des dents de scie élémentaires des sauts. */
    private double[] withoutJumps(double[] cells) {
        double width = 1.0 / cells.length;
        double[] left = cells.clone();
        for (int j = 0; j < jumpPhases.length; j++) {
            for (int i = 0; i < cells.length; i++) {
                double from = i * width - jumpPhases[j];
                from -= Math.floor(from);
                double meanSince = from + width <= 1.0 ? from + width / 2.0
                        : ((1.0 - from) * (1.0 + from) + (from + width - 1.0) * (from + width - 1.0)) / (2.0 * width);
                left[i] -= jumpHeights[j] * (0.5 - meanSince);
            }
        }
        return left;
    }

    /** Coefficients de Fourier c_1 à c_last, corrigés du lissage de la moyenne (sinc). */
    private static void transform(double[] cells, double[] real, double[] imaginary, int last) {
        int n = cells.length;
        for (int k = 1; k <= last; k++) {
            double re = 0.0;
            double im = 0.0;
            for (int i = 0; i < n; i++) {
                double angle = 2.0 * Math.PI * k * (i + 0.5) / n; // la moyenne i est centrée en (i + ½)/n
                re += cells[i] * Math.cos(angle);
                im -= cells[i] * Math.sin(angle);
            }
            double smoothing = Math.sin(Math.PI * k / n) / (Math.PI * k / n);
            real[k] = re / (n * smoothing);
            imaginary[k] = im / (n * smoothing);
        }
    }

    /** c_k = h · e^(−j2πkφ) / (j·2π·k), pour chaque saut. */
    private void addJumps(double[] real, double[] imaginary) {
        for (int j = 0; j < jumpPhases.length; j++) {
            for (int k = 1; k < real.length; k++) {
                double angle = 2.0 * Math.PI * k * jumpPhases[j];
                double size = jumpHeights[j] / (2.0 * Math.PI * k);
                real[k] -= size * Math.sin(angle);
                imaginary[k] -= size * Math.cos(angle);
            }
        }
    }

    /** Une période qui contient les {@code harmonics} premiers harmoniques. */
    private static float[] synthesize(double[] real, double[] imaginary, int harmonics) {
        int length = Integer.highestOneBit(Math.max(MIN_POINTS, POINTS_PER_HARMONIC * harmonics) - 1) << 1;
        double[] re = new double[length];
        double[] im = new double[length];
        System.arraycopy(real, 1, re, 1, harmonics);
        System.arraycopy(imaginary, 1, im, 1, harmonics);
        Fft.inverse(re, im);
        float[] table = new float[length];
        for (int i = 0; i < length; i++) {
            table[i] = (float) (2.0 * re[i]); // c_(−k) est le conjugué de c_k
        }
        return table;
    }
}
