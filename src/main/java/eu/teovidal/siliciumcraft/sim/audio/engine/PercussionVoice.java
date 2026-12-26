package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.HitTrace;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Percussion rejouée d'après les coups du banc (voir {@code docs/15-AUDIO.md} §7). Un front montant de la porte lit
 * l'accent et la hauteur, puis joue un mélange des coups mesurés les plus proches : deux par entrée, quatre au plus.
 *
 * <p>Mélanger deux coups à la même date les ferait battre, car leurs notes diffèrent. On les mélange donc <b>au même
 * endroit de leur cycle</b> : le cycle n dure la moyenne géométrique des deux, et chacun y lit sa propre courbe.
 *
 * <pre>
 *   coup A   |──cycle 0──|───cycle 1───|────cycle 2────|          D = D_A^(1−w) · D_B^w
 *   coup B   |─cycle 0─|─cycle 1─|──cycle 2──|                    v = (1 − w)·v_A(x) + w·v_B(x)
 *   joué     |─cycle 0──|──cycle 1──|──cycle 2───|                x : place dans le cycle, de 0 à 1
 * </pre>
 *
 * Au réglage exact d'un coup mesuré, c'est ce coup, sans aucune approximation.
 */
public final class PercussionVoice implements ModuleVoice {

    private static final double SAMPLE_S = 1.0 / RATE_HZ;
    /** Un nouveau coup efface le précédent en cette durée, en secondes. Les fronts qui suivent de plus près sont perdus. */
    private static final double FADE_S = 5.0e-3;
    private static final double FADE_STEP = SAMPLE_S / FADE_S;
    private static final int NO_JACK = -1;

    private final List<JackSignal> inputs;
    private final int accentJack;
    private final int pitchJack;
    private final double restV;
    private final double[] accentsV;
    private final double[] pitchesV;
    /** Rangés par accent, puis par hauteur. */
    private final HitTrace[] hits;

    private Strike current = new Strike();
    private Strike previous = new Strike();
    /** Ce qu'il reste du coup précédent, de 1 à 0. */
    private double fade;
    private boolean gateOpen;

    PercussionVoice(Percussion percussion) {
        List<JackSignal> jacks = new ArrayList<>(List.of(JackSignal.GATE));
        jacks.addAll(percussion.commands());
        inputs = List.copyOf(jacks);
        accentJack = inputs.indexOf(JackSignal.CONTROL);
        pitchJack = inputs.indexOf(JackSignal.PITCH);
        restV = SampleGuard.jack(percussion.restV());
        accentsV = percussion.accentsV().stream().mapToDouble(Double::doubleValue).toArray();
        pitchesV = percussion.pitchesV().stream().mapToDouble(Double::doubleValue).toArray();
        hits = percussion.hits().stream().map(HitTrace::of).toArray(HitTrace[]::new);
    }

    @Override
    public List<JackSignal> inputs() {
        return inputs;
    }

    @Override
    public void process(double[][] lines, double[] output, int count) {
        double[] gate = lines[0];
        for (int i = 0; i < count; i++) {
            double gateV = gate[i];
            boolean open = gateV > EnvelopeVoice.GATE_THRESHOLD_V && gateV < Double.POSITIVE_INFINITY;
            if (open && !gateOpen && fade == 0.0) {
                Strike next = previous;
                previous = current;
                current = next;
                fade = previous.playing ? 1.0 : 0.0;
                current.start(jackV(lines, accentJack, i), jackV(lines, pitchJack, i));
            }
            gateOpen = open;
            double v = restV + current.next();
            if (fade > 0.0) {
                fade = Math.max(0.0, fade - FADE_STEP);
                v += previous.next() * fade * fade * (3.0 - 2.0 * fade); // arrive à zéro sans cassure
            }
            output[i] = SampleGuard.clampToRails(v);
        }
    }

    private static double jackV(double[][] lines, int jack, int sample) {
        return jack == NO_JACK ? 0.0 : SampleGuard.jack(lines[jack][sample]);
    }

    /** Un coup en cours reprend au même endroit de son cycle, avec les nouvelles mesures. */
    @Override
    public void continueFrom(ModuleVoice before) {
        if (!(before instanceof PercussionVoice old)) {
            return;
        }
        gateOpen = old.gateOpen;
        if (old.current.playing) {
            current.start(old.current.accentV, old.current.pitchV);
            current.enter(old.current.cycle);
            current.place = old.current.place;
        }
    }

    /** Un coup qui joue. Il ne sert qu'à cette voix : le redémarrer n'alloue rien. */
    private final class Strike {

        /** Deux coups voisins par entrée. */
        private static final int MAX_PARTS = 4;

        private final HitTrace[] parts = new HitTrace[MAX_PARTS];
        private final double[] weights = new double[MAX_PARTS];
        /** Début et durée du cycle en cours dans chaque coup, en secondes. */
        private final double[] startsS = new double[MAX_PARTS];
        private final double[] lengthsS = new double[MAX_PARTS];
        private final int[] segments = new int[MAX_PARTS];
        private int count;
        private boolean playing;
        private double accentV;
        private double pitchV;

        private int cycle;
        /** Durée jouée de ce cycle, en secondes. */
        private double cycleS;
        /** Place dans ce cycle, de 0 à 1. */
        private double place;

        void start(double accent, double pitch) {
            accentV = accent;
            pitchV = pitch;
            int lowAccent = below(accentsV, accent);
            int lowPitch = below(pitchesV, pitch);
            double accentShare = share(accentsV, lowAccent, accent);
            double pitchShare = share(pitchesV, lowPitch, pitch);
            count = 0;
            add(lowAccent, lowPitch, (1.0 - accentShare) * (1.0 - pitchShare));
            add(lowAccent, lowPitch + 1, (1.0 - accentShare) * pitchShare);
            add(lowAccent + 1, lowPitch, accentShare * (1.0 - pitchShare));
            add(lowAccent + 1, lowPitch + 1, accentShare * pitchShare);
            playing = true;
            place = 0.0;
            enter(0);
        }

        private void add(int accent, int pitch, double weight) {
            if (weight > 0.0) {
                parts[count] = hits[accent * pitchesV.length + pitch];
                segments[count] = 0;
                weights[count++] = weight;
            }
        }

        private void enter(int next) {
            cycle = next;
            double logS = 0.0;
            for (int k = 0; k < count; k++) {
                startsS[k] = parts[k].markS(next);
                lengthsS[k] = parts[k].markS(next + 1) - startsS[k];
                logS += weights[k] * Math.log(lengthsS[k]);
            }
            cycleS = Math.exp(logS);
        }

        /** @return la tension de cet échantillon, repos retiré, en volts */
        double next() {
            if (!playing) {
                return 0.0;
            }
            double v = 0.0;
            boolean heard = false;
            for (int k = 0; k < count; k++) {
                double timeS = startsS[k] + place * lengthsS[k];
                if (timeS < parts[k].endS()) {
                    heard = true;
                    segments[k] = parts[k].segmentAt(timeS, segments[k]);
                    v += weights[k] * parts[k].valueAt(segments[k], timeS);
                }
            }
            playing = heard;
            place += SAMPLE_S / cycleS;
            while (place >= 1.0) { // un cycle dure plus de deux échantillons : un seul tour
                double lateS = (place - 1.0) * cycleS;
                enter(cycle + 1);
                place = lateS / cycleS;
            }
            return v;
        }
    }

    /** @return le rang de la valeur mesurée juste en dessous, ou de la première ; {@code valuesV} croît */
    private static int below(double[] valuesV, double volts) {
        int index = 0;
        while (index < valuesV.length - 1 && valuesV[index + 1] <= volts) {
            index++;
        }
        return index;
    }

    /** @return la part de la valeur suivante, de 0 à 1 ; hors des valeurs mesurées, la plus proche compte seule */
    private static double share(double[] valuesV, int index, double volts) {
        return index == valuesV.length - 1 || volts <= valuesV[index] ? 0.0
                : (volts - valuesV[index]) / (valuesV[index + 1] - valuesV[index]);
    }
}
