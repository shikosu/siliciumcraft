package eu.teovidal.siliciumcraft.sim.scope;

/**
 * Ce que montre l'écran de l'oscilloscope. N'est plus modifiée après sa création : les deux fils
 * peuvent la lire sans verrou.
 *
 * @param timesS   dates des points, croissantes ; le premier et le dernier peuvent dépasser de l'écran
 * @param values   {@code values[voie][point]}, en volts ou en ampères ; {@code NaN} pour une sonde qui
 *                 ne touche rien
 * @param current  {@code true} pour une voie en ampères
 * @param startS   date du bord gauche de l'écran
 * @param windowS  durée montrée
 * @param triggerS date du déclenchement ; {@code NaN} sans déclenchement
 * @param level    niveau de déclenchement utilisé ; {@code NaN} s'il n'y en a pas
 * @param state    état de l'acquisition
 */
public record ScopeCapture(double[] timesS, double[][] values, boolean[] current, double startS,
                           double windowS, double triggerS, double level, State state) {

    public enum State {
        /** L'écran défile : pas de déclenchement. */
        ROLL,
        /** Trace calée sur un déclenchement. */
        TRIGGERED,
        /** En attente du premier déclenchement ; l'écran défile. */
        WAITING,
        /** Monocoup fait : la trace est figée. */
        STOPPED
    }

    public static final ScopeCapture EMPTY = new ScopeCapture(new double[0], new double[0][0],
            new boolean[0], 0.0, 0.0, Double.NaN, Double.NaN, State.ROLL);

    public int channels() {
        return values.length;
    }

    public double endS() {
        return startS + windowS;
    }

    /** @return la valeur d'une voie à une date, interpolée ; {@code NaN} hors des points */
    public double valueAt(int channel, double timeS) {
        int high = 0;
        while (high < timesS.length && timesS[high] < timeS) {
            high++;
        }
        if (high == timesS.length) {
            return Double.NaN;
        }
        if (timesS[high] == timeS) {
            return values[channel][high];
        }
        if (high == 0) {
            return Double.NaN;
        }
        double share = (timeS - timesS[high - 1]) / (timesS[high] - timesS[high - 1]);
        return values[channel][high - 1] + share * (values[channel][high] - values[channel][high - 1]);
    }

    /** @return la dernière valeur d'une voie ; {@code NaN} sans aucun point */
    public double last(int channel) {
        return timesS.length == 0 ? Double.NaN : values[channel][timesS.length - 1];
    }
}
