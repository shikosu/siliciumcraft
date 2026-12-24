package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Déclencheur d'un disjoncteur, courbe C de la norme IEC 60898-1 (article ABB « MCB trip curves ») : une partie
 * thermique (bilame) et une partie magnétique.
 *
 * <p>Thermique : l'image thermique x du bilame suit un premier ordre, avec r = I / I_n :
 * <pre>
 *   dx/dt = (r² − x) / τ       soit, sur un pas :  x' = r² + (x − r²)·exp(−Δt/τ)
 * </pre>
 * Il déclenche à x = 1,3² = 1,69 : jamais en dessous de 1,3 I_n (la norme impose : pas à 1,13 I_n), au bout de
 * t = τ·ln(r² / (r² − 1,69)) à partir du froid : 107 s à 1,45 I_n (norme : moins d'une heure) et 20 s à
 * 2,55 I_n (norme : entre 1 et 60 s). Le magnétique agit sans délai à partir de 7,5 I_n (norme : entre 5 et 10).
 */
public final class BreakerCurve {

    /** Constante de temps thermique, en secondes. */
    public static final double TIME_CONSTANT_S = 66.0;
    /** Image thermique qui fait déclencher, sans unité : 1,3². */
    public static final double TRIP_HEAT = 1.69;
    /** Image thermique au-dessus de laquelle on ne peut pas réarmer : celle du courant nominal. */
    public static final double REARM_HEAT = 1.0;
    /** Seuil magnétique, en multiples de I_n. */
    public static final double MAGNETIC_RATIO = 7.5;
    /** En dessous, un bilame sans courant est considéré froid : on arrête de le calculer. */
    private static final double COLD_HEAT = 1.0e-4;

    private BreakerCurve() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return image thermique après un pas de temps */
    public static double heatAfter(double heat, double currentA, double ratingA, double timeStepS) {
        double ratio = currentA / ratingA;
        double target = ratio * ratio;
        double after = target + (heat - target) * Math.exp(-timeStepS / TIME_CONSTANT_S);
        return after < COLD_HEAT && currentA == 0.0 ? 0.0 : after;
    }

    /** @return vrai si le disjoncteur doit s'ouvrir */
    public static boolean trips(double heat, double currentA, double ratingA) {
        return heat >= TRIP_HEAT || Math.abs(currentA) >= MAGNETIC_RATIO * ratingA;
    }
}
