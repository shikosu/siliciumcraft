package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;

/**
 * Réponse de la sortie à un petit échelon sur l'entrée : elle contient le gain à toutes les fréquences.
 *
 * <pre>
 *   H(jω) = (1/ΔV) · ∫ (dv_s/dt) · e^(−jωt) dt
 * </pre>
 *
 * @param curve sortie, du saut de l'entrée (t = 0) au nouveau repos
 * @param stepV hauteur de l'échelon ΔV, en volts
 */
record StepResponse(Curve curve, double stepV) {

    /**
     * Gain le plus faible annoncé : −120 dB. En dessous, c'est l'erreur du calcul qu'on mesurerait, et un gain nul n'a
     * pas de décibels.
     */
    static final double FLOOR = 1.0e-6;

    /** @return le module de H à cette fréquence, au moins {@link #FLOOR} */
    double gain(double hz) {
        return Math.max(FLOOR, curve.slopeTransform(hz, 0.0, curve.endS()).magnitude() / Math.abs(stepV));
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
