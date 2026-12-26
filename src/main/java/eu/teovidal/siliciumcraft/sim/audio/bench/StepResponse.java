package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Complex;

/**
 * Réponse de la sortie à un petit échelon sur l'entrée : elle contient le gain à toutes les fréquences.
 *
 * <pre>
 *   H(jω) = (1/ΔV) · ∫ (dv_s/dt) · e^(−jωt) dt
 * </pre>
 *
 * @param curve sortie, du saut de l'entrée (t = 0) au nouveau repos, ou jusqu'à ce qu'il ne reste qu'une résonance
 * @param stepV hauteur de l'échelon ΔV, en volts
 * @param tail  la résonance qui prolonge la courbe
 */
record StepResponse(Curve curve, double stepV, Optional<Ringing> tail) {

    /**
     * Gain le plus faible annoncé : −120 dB. En dessous, c'est l'erreur du calcul qu'on mesurerait, et un gain nul n'a
     * pas de décibels.
     */
    static final double FLOOR = 1.0e-6;

    /** Réponse suivie jusqu'au repos. */
    StepResponse(Curve curve, double stepV) {
        this(curve, stepV, Optional.empty());
    }

    /** @return le module de H à cette fréquence, au moins {@link #FLOOR} */
    double gain(double hz) {
        Complex measured = curve.slopeTransform(hz, 0.0, curve.endS());
        Complex whole = tail.map(ringing -> measured.plus(ringing.transform(hz))).orElse(measured);
        return Math.max(FLOOR, whole.magnitude() / Math.abs(stepV));
    }

    /** @return le gain aux fréquences {@link AudioModule#responseHz} */
    List<Double> gains() {
        List<Double> gains = new ArrayList<>(AudioModule.RESPONSE_POINTS);
        for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
            gains.add(gain(AudioModule.responseHz(i)));
        }
        return gains;
    }

    static double decibels(double gain) {
        return 20.0 * Math.log10(gain);
    }
}
