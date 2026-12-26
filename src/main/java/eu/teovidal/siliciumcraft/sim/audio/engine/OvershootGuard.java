package eu.teovidal.siliciumcraft.sim.audio.engine;

/**
 * Empêche une commande montée à 96 kHz de dépasser ce que l'entrée vient de valoir.
 *
 * <p>Après un saut, un filtre de changement de cadence dépasse son but de 11 %, et une loi exponentielle de 80 dB en fait
 * 12 dB de trop. La commande montée est donc bornée entre les extrêmes des derniers échantillons d'entrée. Un signal qui
 * n'a rien au-dessus de 20 kHz sort au plus de la marge : il n'est pas touché.
 *
 * <p>Relire toute la fenêtre à chaque échantillon coûterait autant que l'ampli. On garde les extrêmes de la tranche en
 * cours et des deux précédentes : la fenêtre compte 33 à 48 échantillons, et le coût ne dépend pas de sa longueur.
 */
final class OvershootGuard {

    /** Échantillons d'une tranche. Deux tranches font 0,67 ms : le temps que les oscillations du filtre s'éteignent. */
    private static final int SLICE = 16;
    /** Dépassement permis, en part de l'écart entre les extrêmes : un sinus passe un peu au-delà de ses échantillons. */
    private static final double MARGIN = 0.02;

    /** Extrêmes de la tranche en cours. */
    private double lowV;
    private double highV;
    /** Extrêmes de la tranche précédente, puis des deux précédentes ensemble. */
    private double previousLowV;
    private double previousHighV;
    private double pastLowV;
    private double pastHighV;
    private int seen;

    /**
     * @param input  {@code count} échantillons, tels que le module les reçoit
     * @param raised les mêmes, deux fois plus nombreux après le filtre ; corrigés sur place
     */
    void limit(double[] input, double[] raised, int count) {
        for (int i = 0; i < count; i++) {
            double volts = SampleGuard.jack(input[i]);
            if (seen == SLICE) {
                pastLowV = Math.min(previousLowV, lowV);
                pastHighV = Math.max(previousHighV, highV);
                previousLowV = lowV;
                previousHighV = highV;
                lowV = volts;
                highV = volts;
                seen = 0;
            }
            seen++;
            lowV = Math.min(lowV, volts);
            highV = Math.max(highV, volts);
            double from = Math.min(pastLowV, lowV);
            double to = Math.max(pastHighV, highV);
            double marginV = MARGIN * (to - from);
            for (int k = 2 * i; k < 2 * i + 2; k++) {
                raised[k] = Math.max(from - marginV, Math.min(to + marginV, raised[k]));
            }
        }
    }
}
