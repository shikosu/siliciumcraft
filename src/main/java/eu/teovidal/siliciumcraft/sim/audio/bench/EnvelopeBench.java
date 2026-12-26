package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Essai d'un générateur d'enveloppe : repos, porte ouverte jusqu'au maintien, porte fermée jusqu'au repos. S'il y a un
 * déclin, une seconde note, coupée au sommet, montre ce que devient une note courte.
 */
final class EnvelopeBench {

    /** Montée minimale de la sortie, en volts. */
    static final double MIN_RISE_V = 1.0;
    /** La sortie est revenue au repos s'il lui reste moins que cette fraction de sa montée. */
    static final double RETURN_SHARE = 0.1;
    /** Porte ouverte, en volts (décision D129). */
    private static final double GATE_V = 5.0;
    /** Fin d'une phase : le temps de réponse à 5 %. */
    private static final double RESPONSE_SHARE = 0.05;

    private static final double TOLERANCE_SCALE = 1.0e-2;
    private static final double REST_TOLERANCE_V = 1.0e-3;
    private static final double MAX_POWER_UP_S = 1.0e6;
    /** Durée maximale d'une note, puis de sa fin, en secondes simulées. */
    static final double MAX_PHASE_S = 60.0;

    private final TestBoard board;

    EnvelopeBench(TestBoard board) {
        this.board = board;
    }

    Envelope measure() {
        Trial start = new Trial(board, board.powerUp(), 0.0, 1.0);
        if (!start.settle(REST_TOLERANCE_V, MAX_POWER_UP_S)) {
            throw new RejectedException(Reason.OSCILLATES);
        }
        start.requireEndurance();
        double restV = start.output().last();

        Trial opened = gate(start.state(), GATE_V);
        double peakV = opened.output().highest(0.0, opened.timeS());
        double riseV = peakV - restV;
        if (riseV < MIN_RISE_V) {
            throw new RejectedException(Reason.NO_RISE, RejectedException.number(riseV),
                    RejectedException.number(MIN_RISE_V));
        }
        double sustainV = opened.output().last();

        Trial closed = gate(opened.state(), 0.0);
        double endV = closed.output().last();
        if (Math.abs(endV - restV) > RETURN_SHARE * riseV) {
            throw new RejectedException(Reason.NEVER_RETURNS, RejectedException.number(endV),
                    RejectedException.number(restV));
        }

        double bandV = RESPONSE_SHARE * riseV;
        double attackS = firstAbove(opened.output(), peakV - bandV);
        double topS = timeOfPeak(opened.output(), peakV);
        double decayS = 0.0;
        if (peakV - sustainV > bandV) {
            decayS = lastOutside(opened.output(), sustainV, RESPONSE_SHARE * (peakV - sustainV)) - topS;
        }
        // Sans déclin, le sommet et le maintien ne font qu'un : l'essai est déjà fait.
        Trial closedAtPeak = peakV - sustainV > REST_TOLERANCE_V ? gate(openedUntil(start.state(), topS), 0.0) : closed;
        double releaseS = lastOutside(closed.output(), endV, RESPONSE_SHARE * Math.max(riseV * RESPONSE_SHARE,
                Math.abs(sustainV - endV)));
        double powerW = Math.max(start.finalPowerW(), Math.max(opened.finalPowerW(), closed.finalPowerW()));
        return new Envelope(restV, peakV, sustainV, attackS, decayS, releaseS, outline(opened.output()),
                outline(closed.output()), outline(closedAtPeak.output()), powerW);
    }

    private Trial move(Trial.State from, double gateV) {
        List<Component> components = new ArrayList<>(from.components());
        board.setInput(components, JackSignal.GATE, new Waveform.Constant(gateV));
        return new Trial(board, components, from.outputV(), TOLERANCE_SCALE);
    }

    /** @return la carte {@code durationS} secondes après l'ouverture de la porte */
    private Trial.State openedUntil(Trial.State rest, double durationS) {
        Trial trial = move(rest, GATE_V);
        do {
            trial.step(Math.max(durationS - trial.timeS(), Trial.JUMP_S));
        } while (durationS - trial.timeS() > Trial.JUMP_S);
        return trial.state();
    }

    private Trial gate(Trial.State from, double gateV) {
        Trial trial = move(from, gateV);
        // Un maintien qui dérive encore après une minute reste un maintien : on mesure ce qu'on a vu.
        trial.settle(REST_TOLERANCE_V, MAX_PHASE_S);
        trial.requireEndurance();
        return trial;
    }

    // ---- Lecture d'une courbe -----------------------------------------------------------------------------------

    /** @return l'instant où la courbe atteint cette tension pour la première fois, interpolé, en secondes */
    private static double firstAbove(Curve curve, double volts) {
        for (int i = 1; i < curve.size(); i++) {
            if (curve.value(i) >= volts) {
                return crossingS(curve, i, volts);
            }
        }
        return curve.endS();
    }

    private static double timeOfPeak(Curve curve, double peakV) {
        for (int i = 0; i < curve.size(); i++) {
            if (curve.value(i) >= peakV) {
                return curve.timeS(i);
            }
        }
        return curve.endS();
    }

    /** @return l'instant après lequel la courbe reste à moins de {@code bandV} de {@code finalV}, en secondes */
    static double lastOutside(Curve curve, double finalV, double bandV) {
        for (int i = curve.size() - 1; i > 0; i--) {
            double offsetV = curve.value(i - 1) - finalV;
            if (Math.abs(offsetV) > bandV) {
                return crossingS(curve, i, finalV + Math.copySign(bandV, offsetV));
            }
        }
        return 0.0;
    }

    /** @return l'instant où le segment qui finit au point {@code index} passe par cette tension, en secondes */
    private static double crossingS(Curve curve, int index, double volts) {
        double beforeV = curve.value(index - 1);
        double afterV = curve.value(index);
        double share = afterV == beforeV ? 1.0 : Math.clamp((volts - beforeV) / (afterV - beforeV), 0.0, 1.0);
        return curve.timeS(index - 1) + share * (curve.timeS(index) - curve.timeS(index - 1));
    }

    /**
     * Résume une courbe : on part de ses deux bouts et on ajoute à chaque fois le point le plus mal rendu.
     *
     * @return au plus {@link AudioModule#MAX_CURVE_POINTS} points
     */
    private static List<Envelope.Point> outline(Curve curve) {
        TreeSet<Integer> kept = new TreeSet<>(List.of(0, curve.size() - 1));
        while (kept.size() < AudioModule.MAX_CURVE_POINTS) {
            int worst = -1;
            double worstV = REST_TOLERANCE_V;
            int from = kept.first();
            for (int to : kept.tailSet(from, false)) {
                double slope = (curve.value(to) - curve.value(from)) / (curve.timeS(to) - curve.timeS(from));
                for (int i = from + 1; i < to; i++) {
                    double errorV = Math.abs(curve.value(i) - curve.value(from)
                            - slope * (curve.timeS(i) - curve.timeS(from)));
                    if (errorV > worstV) {
                        worstV = errorV;
                        worst = i;
                    }
                }
                from = to;
            }
            if (worst < 0) {
                break;
            }
            kept.add(worst);
        }
        return kept.stream().map(i -> new Envelope.Point(curve.timeS(i), curve.value(i))).toList();
    }
}
