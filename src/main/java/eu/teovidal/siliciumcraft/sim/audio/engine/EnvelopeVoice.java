package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Enveloppe rejouée d'après les trois courbes du banc (voir {@code docs/15-AUDIO.md} §7). La sortie vaut
 *
 * <pre>
 *   y = courbe(t) + e·fondu(t)
 * </pre>
 *
 * À chaque mouvement de la porte, on choisit la courbe et l'instant t de départ, celui où elle vaut la tension
 * actuelle : c'est exact pour un circuit dont tout l'état tient dans la charge d'un condensateur, même à travers des
 * diodes. Si la courbe n'y passe pas, l'écart e s'efface en ligne droite. La sortie est donc continue par
 * construction.
 */
public final class EnvelopeVoice implements ModuleVoice {

    /** La porte est ouverte au-dessus de cette tension (décision D129), en volts. */
    static final double GATE_THRESHOLD_V = 2.5;

    private static final double SAMPLE_S = 1.0 / RATE_HZ;
    /** Deux tensions plus proches que cela sont au même niveau, en volts. */
    private static final double SAME_LEVEL_V = 1.0e-3;
    /**
     * La porte se ferme « au maintien » si la tension en est à moins de cette part de l'écart entre le sommet et le
     * maintien. Les 32 points d'une courbe passent à côté du vrai maintien de cet ordre de grandeur (0,1 %, et plus si la
     * note n'a pas tout à fait fini son déclin).
     */
    private static final double HELD_SHARE = 0.03;
    /** Durée minimale d'effacement d'un écart, pour ne pas faire de « clic », en secondes. */
    private static final double MIN_FADE_S = 2.0e-3;

    private static final List<JackSignal> INPUTS = List.of(JackSignal.GATE);

    private final Trace opened;
    private final Trace closed;
    private final Trace closedAtPeak;
    /** Plus près du maintien que cela, en volts, une note est une longue note. */
    private final double heldV;
    private final double openFadeS;
    private final double closeFadeS;

    private boolean gateOpen;
    private Trace trace;
    private double timeS;
    private int segment;
    private double offsetV;
    private double fade;
    private double fadeStep;
    private double levelV;

    public EnvelopeVoice(Envelope envelope) {
        opened = Trace.of(envelope.opened());
        closed = Trace.of(envelope.closed());
        closedAtPeak = Trace.of(envelope.closedAtPeak());
        heldV = Math.max(SAME_LEVEL_V, HELD_SHARE * Math.abs(closedAtPeak.volts[0] - closed.volts[0]));
        openFadeS = fadeS(envelope.attackS());
        closeFadeS = fadeS(envelope.releaseS());
        // Au repos : la fin du relâchement, et un écart qui ne s'efface pas.
        levelV = bounded(envelope.restV());
        start(closed, closed.endS(), Double.POSITIVE_INFINITY);
    }

    @Override
    public List<JackSignal> inputs() {
        return INPUTS;
    }

    @Override
    public void process(double[][] inputs, double[] output, int count) {
        double[] gate = inputs[0];
        for (int i = 0; i < count; i++) {
            double gateV = gate[i];
            boolean open = gateV > GATE_THRESHOLD_V && gateV < Double.POSITIVE_INFINITY;
            if (open != gateOpen) {
                gateOpen = open;
                if (open) {
                    open();
                } else {
                    close();
                }
            }
            output[i] = next();
        }
    }

    /** Repart de la même tension, dans la même partie de la note. */
    @Override
    public void continueFrom(ModuleVoice before) {
        if (!(before instanceof EnvelopeVoice old)) {
            return;
        }
        gateOpen = old.gateOpen;
        levelV = old.levelV;
        if (!gateOpen) {
            fall(old.trace == old.closed ? closed : closedAtPeak, 0, closeFadeS);
        } else if (old.segment < old.opened.peak) {
            open();
        } else {
            fall(opened, opened.peak, openFadeS);
        }
    }

    private double next() {
        timeS = Math.min(timeS + SAMPLE_S, trace.endS());
        while (segment < trace.last() && timeS >= trace.timesS[segment + 1]) {
            segment++;
        }
        fade = Math.max(0.0, fade - fadeStep);
        levelV = bounded(trace.valueAt(segment, timeS) + offsetV * fade);
        return levelV;
    }

    /** Porte ouverte : on reprend la montée là où elle vaut la tension actuelle. */
    private void open() {
        double v = levelV;
        double atS = 0.0;
        if (Math.abs(v - opened.volts[0]) > SAME_LEVEL_V) {
            atS = opened.timeOf(v, 0, opened.peak, Slope.RISING);
            if (Double.isNaN(atS)) {
                // Plus haut que le sommet : on en part. Plus bas que la montée : on la reprend du début.
                atS = v > opened.volts[opened.peak] ? opened.timesS[opened.peak] : 0.0;
            }
        }
        start(opened, atS, openFadeS);
    }

    /** Reprend la descente d'une courbe, à partir de ce point, là où elle vaut la tension actuelle ; sinon, sa fin. */
    private void fall(Trace next, int from, double fadeS) {
        double atS = next.timeOf(levelV, from, next.last(), Slope.FALLING);
        if (Double.isNaN(atS)) {
            atS = levelV > next.volts[from] ? next.timesS[from] : next.endS();
        }
        start(next, atS, fadeS);
    }

    /** Porte fermée au maintien : la fin d'une longue note. Ailleurs, dans la montée ou le déclin : celle d'une courte. */
    private void close() {
        double v = levelV;
        if (Math.abs(v - closed.volts[0]) <= heldV) {
            start(closed, 0.0, closeFadeS);
            return;
        }
        double atS = closedAtPeak.timeOf(v, 0, closedAtPeak.last(), Slope.FALLING);
        if (Double.isNaN(atS)) {
            // Plus haut que le sommet : on en part. Plus bas que toute la courbe : on va droit au repos.
            atS = v > closedAtPeak.volts[0] ? 0.0 : closedAtPeak.endS();
        }
        start(closedAtPeak, atS, closeFadeS);
    }

    private void start(Trace next, double atS, double fadeS) {
        trace = next;
        timeS = atS;
        segment = next.segmentAt(atS);
        offsetV = levelV - next.valueAt(segment, atS);
        fade = 1.0;
        fadeStep = SAMPLE_S / fadeS;
    }

    private static double fadeS(double durationS) {
        return durationS > MIN_FADE_S && durationS < Double.POSITIVE_INFINITY ? durationS : MIN_FADE_S;
    }

    private static double bounded(double volts) {
        return Double.isFinite(volts) ? Math.clamp(volts, -RAIL_V, RAIL_V) : 0.0;
    }

    private enum Slope { RISING, FALLING }

    /** Courbe en segments de droite, à instants strictement croissants. */
    private static final class Trace {

        private final double[] timesS;
        private final double[] volts;
        /** Rang du premier point le plus haut. */
        private final int peak;

        private Trace(double[] timesS, double[] volts) {
            this.timesS = timesS;
            this.volts = volts;
            int highest = 0;
            for (int i = 1; i < volts.length; i++) {
                if (volts[i] > volts[highest]) {
                    highest = i;
                }
            }
            peak = highest;
        }

        /** Un item peut être faux : un instant qui n'avance pas remplace le point précédent. */
        static Trace of(List<Envelope.Point> points) {
            double[] timesS = new double[points.size()];
            double[] volts = new double[points.size()];
            int size = 0;
            for (Envelope.Point point : points) {
                if (size > 0 && !(point.timeS() > timesS[size - 1])) {
                    volts[size - 1] = bounded(point.volts());
                    continue;
                }
                timesS[size] = Double.isFinite(point.timeS()) ? point.timeS() : 0.0;
                volts[size++] = bounded(point.volts());
            }
            return new Trace(Arrays.copyOf(timesS, size), Arrays.copyOf(volts, size));
        }

        int last() {
            return volts.length - 1;
        }

        double endS() {
            return timesS[last()];
        }

        /** @return le rang du dernier point à cet instant ou avant */
        int segmentAt(double atS) {
            int index = 0;
            while (index < last() && atS >= timesS[index + 1]) {
                index++;
            }
            return index;
        }

        double valueAt(int index, double atS) {
            if (index == last() || atS <= timesS[index]) {
                return volts[index];
            }
            double share = (atS - timesS[index]) / (timesS[index + 1] - timesS[index]);
            return volts[index] + share * (volts[index + 1] - volts[index]);
        }

        /** @return le premier instant, entre deux points, où la courbe vaut {@code v} dans ce sens ; sinon NaN */
        double timeOf(double v, int from, int to, Slope slope) {
            for (int i = from; i < to; i++) {
                double a = volts[i];
                double b = volts[i + 1];
                boolean wanted = slope == Slope.RISING ? b > a : b < a;
                if (wanted && v >= Math.min(a, b) && v <= Math.max(a, b)) {
                    return timesS[i] + (v - a) / (b - a) * (timesS[i + 1] - timesS[i]);
                }
            }
            return Double.NaN;
        }
    }
}
