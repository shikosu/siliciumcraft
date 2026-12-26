package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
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
    /** Une fin qui perd plus de 60 dB par période (logarithme, sans unité) n'est pas une oscillation. */
    private static final double MAX_CYCLE_DECAY = Math.log(1.0e3);
    /** La fin s'arrête à cette tension, en volts : 80 dB sous 5 V. */
    private static final double SILENCE_V = 5.0e-4;
    /** Copies du dernier cycle écrites après lui : la boucle est la troisième, dont les voisines sont pareilles. */
    private static final int COPIES = 4;
    private static final int LOOP_COPY = 2;
    /** Un passage montant compte si la courbe va de part et d'autre d'au moins cette part de ce qu'il reste à entendre. */
    private static final double HYSTERESIS = 0.1;
    /** Le coup est fini, pour l'oreille, sous cette part de son sommet : −20 dB. */
    public static final double HEARD_SHARE = 0.1;
    private static final int FINAL_CYCLES = 4;
    /** Deux passages plus proches que cette part de la période n'en font qu'un, vu à l'arrondi près. */
    private static final double SAME_INSTANT = 1.0e-6;
    /** Cycle le plus court, en secondes : un ultrason n'est pas une note. */
    private static final double MIN_CYCLE_S = 1.0 / AudioModule.HIGHEST_HZ;

    /** Points mesurés, puis {@link #COPIES} copies du dernier cycle. */
    private final double[] timesS;
    private final double[] volts;
    private final Slopes slopes;
    /** Pour chaque point, la plus grande tension, sans signe, à partir de lui. */
    private final double[] remainingV;

    /** Premier point de la boucle, et période de celle-ci, en secondes. Elle se répète jusqu'à la fin. */
    private final int loopStart;
    private final double loopS;
    /** Logarithme de la baisse d'un tour de boucle au suivant (sans unité). */
    private final double loopDecay;
    private final double loopPeakV;
    private final int loops;

    /** Début de chaque cycle, premier tour de boucle compris ; le premier est à t = 0, qu'il soit complet ou non. */
    private final double[] marksS;
    /** Cycles dans un tour de boucle : les derniers de {@link #marksS}. */
    private final int marksPerLoop;

    private HitTrace(double[] timesS, double[] volts, int measured, double loopS, double dampingPerS) {
        this.timesS = timesS;
        this.volts = volts;
        this.slopes = Slopes.of(timesS, volts);
        this.loopS = loopS;
        this.loopDecay = dampingPerS * loopS;
        int length = (timesS.length - measured) / COPIES;
        this.loopStart = measured - 1 + LOOP_COPY * length;
        this.loopPeakV = highest(volts, loopStart, loopStart + length);
        this.loops = Math.max(1, (int) Math.ceil(Math.log(loopPeakV / SILENCE_V) / loopDecay));
        this.remainingV = remaining(volts, Math.exp(-loopDecay) * highest(volts, volts.length - length, volts.length));
        double[] marks = marks(timesS, volts, remainingV);
        int first = 0;
        while (first < marks.length && marks[first] < timesS[loopStart]) {
            first++;
        }
        int after = first;
        while (after < marks.length && marks[after] < marks[first] + (1.0 - SAME_INSTANT) * loopS) {
            after++;
        }
        this.marksPerLoop = after - first;
        this.marksS = Arrays.copyOf(marks, after);
    }

    /**
     * La courbe mesurée, puis son dernier cycle, de période P, qui se répète. Un circuit qui déforme garde ainsi son
     * timbre.
     *
     * <pre>
     *   v(t + n·P) = ρⁿ · v(t)          ρ = e^(−α·P)          t dans le dernier cycle mesuré
     * </pre>
     *
     * Sans oscillation, la dernière tension s'efface en e^(−α·t).
     */
    public static HitTrace of(Hit hit) {
        List<Point> points = hit.points();
        Tail tail = hit.tail();
        int measured = points.size();
        double endS = points.getLast().timeS();
        double endV = points.getLast().volts();
        double periodS = tail.frequencyHz() > 0.0 ? 1.0 / tail.frequencyHz() : Double.POSITIVE_INFINITY;
        boolean oscillates = periodS <= endS && tail.dampingPerS() * periodS <= MAX_CYCLE_DECAY;
        if (!oscillates) {
            periodS = 1.0 / (TAIL_POINTS_PER_DECAY * tail.dampingPerS()); // un seul point par « cycle »
        }
        int first = measured - 1;
        // Un point à une période pile de la fin est le même que celui de la fin : il reste hors du cycle répété.
        while (oscillates && points.get(first - 1).timeS() > endS - periodS + Percussion.TIME_STEP_S / 2.0) {
            first--;
        }
        double ratio = Math.exp(-tail.dampingPerS() * periodS);
        // La courbe un cycle plus tôt devrait valoir endV/ρ : ce qui manque est ajouté en pente douce sur le cycle.
        double missingV = 0.0;
        if (oscillates) {
            Point before = points.get(first - 1);
            Point after = points.get(first);
            double share = (endS - periodS - before.timeS()) / (after.timeS() - before.timeS());
            missingV = endV / ratio - (before.volts() + share * (after.volts() - before.volts()));
        }
        int length = measured - first;
        double[] timesS = new double[measured + COPIES * length];
        double[] volts = new double[timesS.length];
        for (int i = 0; i < measured; i++) {
            timesS[i] = points.get(i).timeS();
            volts[i] = points.get(i).volts();
        }
        double level = 1.0;
        for (int copy = 1; copy <= COPIES; copy++) {
            level *= ratio;
            for (int i = 0; i < length; i++) {
                int from = first + i;
                timesS[from + copy * length] = timesS[from] + copy * periodS;
                volts[from + copy * length] = level * (volts[from] + missingV * (endS - timesS[from]) / periodS);
            }
        }
        return new HitTrace(timesS, volts, measured, periodS, tail.dampingPerS());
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

    /**
     * @param afterV la plus grande tension, sans signe, après le dernier point
     * @return pour chaque point, la plus grande tension, sans signe, à partir de lui
     */
    static double[] remaining(double[] volts, double afterV) {
        double[] remainingV = new double[volts.length];
        double highestV = afterV;
        for (int i = volts.length - 1; i >= 0; i--) {
            highestV = Math.max(highestV, Math.abs(volts[i]));
            remainingV[i] = highestV;
        }
        return remainingV;
    }

    private static double highest(double[] volts, int from, int to) {
        double highestV = 0.0;
        for (int i = from; i < to; i++) {
            highestV = Math.max(highestV, Math.abs(volts[i]));
        }
        return highestV;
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
        return timesS[loopStart] + loops * loopS;
    }

    /** @return le nombre de tours de boucle déjà faits à cet instant */
    private double turns(double timeS) {
        return Math.max(0.0, Math.floor((timeS - timesS[loopStart]) / loopS));
    }

    /**
     * @param from le segment lu juste avant, d'où chercher
     * @return le segment de cet instant, à donner à {@link #valueAt}
     */
    public int segmentAt(double timeS, int from) {
        double localS = timeS - turns(timeS) * loopS;
        int segment = localS >= timesS[from] ? from : localS >= timesS[loopStart] ? loopStart : 0;
        while (segment < timesS.length - 2 && localS >= timesS[segment + 1]) {
            segment++;
        }
        return segment;
    }

    /** @return la tension à cet instant, repos retiré, en volts ; 0 après la fin */
    public double valueAt(int segment, double timeS) {
        if (timeS >= endS()) {
            return 0.0;
        }
        double turns = turns(timeS);
        double v = cubic(timesS, volts, slopes, segment, timeS - turns * loopS);
        return turns > 0.0 ? v * Math.exp(-turns * loopDecay) : v;
    }

    /** @return la plus grande tension, sans signe, à partir de ce segment, en volts : le niveau du moment */
    double levelV(int segment, double timeS) {
        return remainingV[segment] * Math.exp(-turns(timeS) * loopDecay);
    }

    // ---- Cycles ------------------------------------------------------------------------------------------------

    /** @return le début d'un cycle, en secondes ; sans oscillation, les derniers cycles durent tous autant */
    public double markS(int cycle) {
        int last = marksS.length - 1;
        if (cycle <= last) {
            return marksS[cycle];
        }
        if (marksPerLoop > 0) {
            int turns = (cycle - last + marksPerLoop - 1) / marksPerLoop;
            return marksS[cycle - turns * marksPerLoop] + turns * loopS;
        }
        double lengthS = last > 0 ? marksS[last] - marksS[last - 1] : endS();
        return marksS[last] + (cycle - last) * lengthS;
    }

    /** @return le nombre de cycles qui commencent et finissent par un passage montant */
    public int cycles() {
        return marksS.length - 1 + (loops - 1) * marksPerLoop - firstCycle();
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
        return markS(firstCycle() + cycle);
    }

    /** @return la fréquence d'un cycle complet, en hertz */
    public double frequencyHz(int cycle) {
        int mark = firstCycle() + cycle;
        return 1.0 / (markS(mark + 1) - markS(mark));
    }

    /** @return le cycle complet de cet instant, ou le plus proche ; il en faut un ({@link #cycles}) */
    public int cycleAt(double timeS) {
        double loopMarkS = marksS[marksS.length - Math.max(1, marksPerLoop)];
        double turns = marksPerLoop > 0 ? Math.max(0.0, Math.floor((timeS - loopMarkS) / loopS)) : 0.0;
        int found = Arrays.binarySearch(marksS, timeS - turns * loopS);
        int mark = (found >= 0 ? found : -found - 2) + (int) turns * marksPerLoop;
        return Math.clamp(mark - firstCycle(), 0, cycles() - 1);
    }

    /** @return la note du premier cycle complet, en hertz ; il en faut un ({@link #cycles}) */
    public double startHz() {
        return frequencyHz(0);
    }

    /** @return la note de la fin, en hertz : la moyenne des derniers cycles qui s'entendent ; il en faut un */
    public double finalHz() {
        int last = cycleAt(lengthS(HEARD_SHARE)) + 1;
        int first = Math.max(0, last - FINAL_CYCLES);
        return (last - first) / (cycleStartS(last) - cycleStartS(first));
    }

    /** @return l'instant après lequel la tension reste sous cette part du sommet, en secondes */
    public double lengthS(double share) {
        double limitV = share * peakV();
        int last = timesS.length - 1;
        int turns = 0;
        if (loopPeakV > limitV) {
            turns = (int) Math.min(loops - 1.0, Math.floor(Math.log(loopPeakV / limitV) / loopDecay));
            limitV *= Math.exp(turns * loopDecay);
            last = loopStart + (timesS.length - loopStart) / (COPIES - LOOP_COPY);
        }
        for (int i = last; i >= 0; i--) {
            if (Math.abs(volts[i]) > limitV) {
                return timesS[i] + turns * loopS;
            }
        }
        return 0.0;
    }
}
