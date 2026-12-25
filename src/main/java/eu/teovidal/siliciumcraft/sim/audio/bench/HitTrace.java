package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Hit;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Point;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Tail;

/**
 * Courbe continue d'un coup de percussion, tirée de ses points, puis de sa fin calculée. Entre deux points, c'est un
 * polynôme du troisième degré (Hermite) : la pente ne saute pas, contrairement à des segments de droite, dont les
 * cassures s'entendraient comme un grésillement sur une note grave.
 *
 * <pre>
 *   v(u) = v₀·(1 + 2u)(1 − u)² + p₀·h·u(1 − u)² + v₁·u²(3 − 2u) − p₁·h·u²(1 − u)      u = (t − t₀)/h, de 0 à 1
 * </pre>
 *
 * <p>Elle est aussi découpée en <b>cycles</b>, aux passages montants par le repos : la durée d'un cycle donne la note, et
 * le cycle n d'un coup se compare au cycle n d'un autre coup.
 */
public final class HitTrace {

    /** Un point est un coude si la courbe y tourne tant de fois plus qu'à ses deux voisins. */
    private static final double KINK_RATIO = 4.0;
    /** Points par constante de temps d'une fin sans oscillation. */
    private static final double TAIL_POINTS_PER_DECAY = 4.0;
    /** La fin s'arrête à cette tension, en volts : 80 dB sous 5 V. */
    private static final double SILENCE_V = 5.0e-4;
    /** Au plus : une fin plus longue est amortie davantage. */
    private static final int MAX_TAIL_POINTS = 4096;
    /** Un passage montant compte si la courbe va de part et d'autre d'au moins cette part de ce qu'il reste à entendre. */
    private static final double HYSTERESIS = 0.1;
    /** Le coup est fini, pour l'oreille, sous cette part de son sommet : −20 dB. */
    public static final double HEARD_SHARE = 0.1;
    private static final int FINAL_CYCLES = 4;
    /** Cycle le plus court, en secondes : un ultrason n'est pas une note. */
    private static final double MIN_CYCLE_S = 1.0 / AudioModule.HIGHEST_HZ;

    private final double[] timesS;
    private final double[] volts;
    private final Slopes slopes;
    /** Début de chaque cycle ; le premier est à t = 0, qu'il soit complet ou non. */
    private final double[] marksS;
    /** Pour chaque point, la plus grande tension, sans signe, à partir de lui. */
    private final double[] remainingV;

    private HitTrace(double[] timesS, double[] volts) {
        this.timesS = timesS;
        this.volts = volts;
        this.slopes = Slopes.of(timesS, volts);
        this.remainingV = remaining(volts);
        this.marksS = marks(timesS, volts, remainingV);
    }

    public static HitTrace of(Hit hit) {
        List<Point> points = hit.points();
        int measured = points.size();
        double[] timesS = new double[measured + MAX_TAIL_POINTS];
        double[] volts = new double[timesS.length];
        for (int i = 0; i < measured; i++) {
            timesS[i] = points.get(i).timeS();
            volts[i] = points.get(i).volts();
        }
        int size = addTail(hit.tail(), timesS, volts, measured);
        return new HitTrace(Arrays.copyOf(timesS, size), Arrays.copyOf(volts, size));
    }

    /**
     * Prolonge la courbe : son dernier cycle, de période P, se répète. Un circuit qui déforme garde ainsi son timbre.
     *
     * <pre>
     *   v(t + n·P) = ρⁿ · v(t)          ρ = e^(−α·P)          t dans le dernier cycle mesuré
     * </pre>
     *
     * Sans oscillation, la dernière tension s'efface en e^(−α·t).
     *
     * @return le nombre de points ; le dernier est à 0 V
     */
    private static int addTail(Tail tail, double[] timesS, double[] volts, int measured) {
        double endS = timesS[measured - 1];
        double endV = volts[measured - 1];
        double periodS = tail.frequencyHz() > 0.0 ? 1.0 / tail.frequencyHz() : Double.POSITIVE_INFINITY;
        boolean oscillates = periodS <= endS;
        if (!oscillates) {
            periodS = 1.0 / (TAIL_POINTS_PER_DECAY * tail.dampingPerS()); // un seul point par « cycle »
        }
        int first = measured - 1;
        while (oscillates && timesS[first - 1] > endS - periodS) {
            first--;
        }
        double ratio = Math.exp(-tail.dampingPerS() * periodS);
        // La courbe un cycle plus tôt devrait valoir endV/ρ : ce qui manque est ajouté en pente douce sur le cycle.
        double missingV = 0.0;
        if (oscillates) {
            double share = (endS - periodS - timesS[first - 1]) / (timesS[first] - timesS[first - 1]);
            missingV = endV / ratio - (volts[first - 1] + share * (volts[first] - volts[first - 1]));
        }
        int length = measured - first;
        double[] cycle = new double[length];
        double highestV = 0.0;
        for (int i = 0; i < length; i++) {
            cycle[i] = volts[first + i] + missingV * (endS - timesS[first + i]) / periodS;
            highestV = Math.max(highestV, Math.abs(cycle[i]));
        }
        int room = Math.max(1, (MAX_TAIL_POINTS - 1) / length); // cycles
        if (highestV * Math.pow(ratio, room) > SILENCE_V) {
            ratio = Math.pow(SILENCE_V / highestV, 1.0 / room);
        }
        int size = measured;
        double level = ratio;
        for (int n = 1; n <= room && level * highestV > SILENCE_V; n++) {
            for (int i = 0; i < length; i++) {
                timesS[size] = timesS[first + i] + n * periodS;
                volts[size++] = level * cycle[i];
            }
            level *= ratio;
        }
        timesS[size] = timesS[size - 1] + MIN_CYCLE_S;
        return size + 1;
    }

    /**
     * Pentes d'une courbe en chaque point : à gauche, puis à droite. Elles sont égales, sauf à un coude.
     *
     * @param before pente du segment qui arrive au point, à ce point, en volts par seconde
     * @param after  pente du segment qui en part, à ce point, en volts par seconde
     */
    record Slopes(double[] before, double[] after) {

        /**
         * La pente en un point est celle de la parabole qui passe par lui et par ses deux voisins. À un <b>coude</b>, là
         * où une diode se met à conduire, cette parabole déborderait des deux côtés : la courbure y est bien plus forte
         * qu'aux points voisins, et chaque segment garde sa propre pente.
         */
        static Slopes of(double[] timesS, double[] volts) {
            int last = timesS.length - 1;
            double[] chords = new double[last];
            for (int i = 0; i < last; i++) {
                chords[i] = (volts[i + 1] - volts[i]) / (timesS[i + 1] - timesS[i]);
            }
            double[] bends = new double[last + 1]; // V/s², sans signe ; 0 aux deux bouts
            for (int i = 1; i < last; i++) {
                bends[i] = Math.abs(chords[i] - chords[i - 1]) / (timesS[i + 1] - timesS[i - 1]);
            }
            double[] before = new double[last + 1];
            double[] after = new double[last + 1];
            before[0] = chords[0];
            after[0] = chords[0];
            before[last] = chords[last - 1];
            after[last] = chords[last - 1];
            for (int i = 1; i < last; i++) {
                if (bends[i] > KINK_RATIO * Math.max(bends[i - 1], bends[i + 1])) {
                    before[i] = chords[i - 1];
                    after[i] = chords[i];
                } else {
                    double beforeS = timesS[i] - timesS[i - 1];
                    double afterS = timesS[i + 1] - timesS[i];
                    before[i] = (chords[i - 1] * afterS + chords[i] * beforeS) / (beforeS + afterS);
                    after[i] = before[i];
                }
            }
            return new Slopes(before, after);
        }
    }

    /** @return la courbe entre les points {@code i} et {@code i + 1}, à l'instant donné */
    static double cubic(double[] timesS, double[] volts, Slopes slopes, int i, double timeS) {
        double lengthS = timesS[i + 1] - timesS[i];
        double u = (timeS - timesS[i]) / lengthS;
        double left = 1.0 - u;
        return left * left * (volts[i] * (1.0 + 2.0 * u) + slopes.after[i] * lengthS * u)
                + u * u * (volts[i + 1] * (3.0 - 2.0 * u) - slopes.before[i + 1] * lengthS * left);
    }

    /** @return pour chaque point, la plus grande tension, sans signe, à partir de lui */
    static double[] remaining(double[] volts) {
        double[] remainingV = new double[volts.length];
        double highestV = 0.0;
        for (int i = volts.length - 1; i >= 0; i--) {
            highestV = Math.max(highestV, Math.abs(volts[i]));
            remainingV[i] = highestV;
        }
        return remainingV;
    }

    private static double[] marks(double[] timesS, double[] volts, double[] remainingV) {
        double[] marksS = new double[timesS.length];
        int count = 1; // le premier cycle commence avec le coup
        boolean armed = false;
        double crossingS = 0.0;
        for (int i = 1; i < timesS.length; i++) {
            if (volts[i - 1] < 0.0 && volts[i] >= 0.0) {
                crossingS = timesS[i - 1] - volts[i - 1] / (volts[i] - volts[i - 1]) * (timesS[i] - timesS[i - 1]);
            }
            double marginV = HYSTERESIS * remainingV[i];
            if (volts[i] < -marginV) {
                armed = true;
            } else if (armed && volts[i] > marginV) {
                armed = false;
                if (crossingS - marksS[count - 1] >= MIN_CYCLE_S) {
                    marksS[count++] = crossingS;
                }
            }
        }
        return Arrays.copyOf(marksS, count);
    }

    /** @return la plus grande tension, sans signe et repos retiré, en volts */
    public double peakV() {
        return remainingV[0];
    }

    /** @return l'instant où il ne reste plus rien, en secondes */
    public double endS() {
        return timesS[timesS.length - 1];
    }

    /**
     * @param from un segment déjà passé, d'où chercher
     * @return le segment de cet instant, à donner à {@link #valueAt}
     */
    public int segmentAt(double timeS, int from) {
        int segment = from;
        while (segment < timesS.length - 2 && timeS >= timesS[segment + 1]) {
            segment++;
        }
        return segment;
    }

    /** @return la tension à cet instant, repos retiré, en volts ; 0 après la fin */
    public double valueAt(int segment, double timeS) {
        return timeS >= endS() ? 0.0 : cubic(timesS, volts, slopes, segment, timeS);
    }

    /** @return la plus grande tension, sans signe, à partir de ce segment, en volts : le niveau du moment */
    double remainingV(int segment) {
        return remainingV[segment];
    }

    // ---- Cycles ------------------------------------------------------------------------------------------------

    /** @return le début d'un cycle, en secondes ; après le dernier, tous durent autant que lui */
    public double markS(int cycle) {
        int last = marksS.length - 1;
        if (cycle <= last) {
            return marksS[cycle];
        }
        double lengthS = last > 0 ? marksS[last] - marksS[last - 1] : endS();
        return marksS[last] + (cycle - last) * lengthS;
    }

    /** @return le nombre de cycles qui commencent et finissent par un passage montant */
    public int cycles() {
        return marksS.length - 1 - firstCycle();
    }

    /** Un coup qui part vers le bas commence par une moitié de cycle : elle ne donne pas de note. */
    private int firstCycle() {
        double marginV = HYSTERESIS * peakV();
        for (double v : volts) {
            if (Math.abs(v) > marginV) {
                return v > 0.0 ? 0 : 1;
            }
        }
        return 1;
    }

    /** @return le début d'un cycle complet, en secondes, à partir de 0 */
    public double cycleStartS(int cycle) {
        return marksS[firstCycle() + cycle];
    }

    /** @return la fréquence d'un cycle complet, en hertz */
    public double frequencyHz(int cycle) {
        int mark = firstCycle() + cycle;
        return 1.0 / (marksS[mark + 1] - marksS[mark]);
    }

    /**
     * @param from un cycle complet déjà commencé, d'où chercher
     * @return le cycle complet de cet instant, ou le plus proche
     */
    int cycleAt(double timeS, int from) {
        int cycle = from;
        while (cycle < cycles() - 1 && timeS >= cycleStartS(cycle + 1)) {
            cycle++;
        }
        return cycle;
    }

    /** @return la note du premier cycle complet, en hertz ; il en faut un ({@link #cycles}) */
    public double startHz() {
        return frequencyHz(0);
    }

    /** @return la note de la fin, en hertz : la moyenne des derniers cycles qui s'entendent ; il en faut un */
    public double finalHz() {
        double heardS = lengthS(HEARD_SHARE);
        int last = 1;
        while (last < cycles() && cycleStartS(last) < heardS) {
            last++;
        }
        int first = Math.max(0, last - FINAL_CYCLES);
        return (last - first) / (markS(firstCycle() + last) - cycleStartS(first));
    }

    /** @return l'instant après lequel la tension reste sous cette part du sommet, en secondes */
    public double lengthS(double share) {
        for (int i = volts.length - 1; i >= 0; i--) {
            if (Math.abs(volts[i]) > share * peakV()) {
                return timesS[i];
            }
        }
        return 0.0;
    }
}
