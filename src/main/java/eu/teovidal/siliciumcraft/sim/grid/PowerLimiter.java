package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Régulation d'une source : tension presque constante jusqu'à la puissance maximale, puis limitation,
 * comme un groupe électrogène qui peine ou une alimentation stabilisée en limitation.
 *
 * <p>La source reste une f.é.m. E derrière une résistance interne R, ce que sait calculer le réseau. En
 * régime normal, R est petite et la tension chute de {@link #REGULATION} à pleine puissance. En surcharge,
 * on cherche R telle que E·I = P_max, en répétant à chaque tick :
 * <pre>
 *   R ← R · E·I / P_max
 * </pre>
 *
 * <p>Pourquoi cela converge : vu de la source, le reste du réseau est un équivalent de Thévenin (V_t, R_t),
 * donc I = (E − V_t) / (R + R_t). Au point d'équilibre, la pente de cette règle vaut R_t / (R + R_t), toujours
 * entre 0 et 1 : l'écart diminue à chaque pas, sans dépasser. Calculer R = E²/P_max − U/I irait plus vite
 * avec une simple résistance, mais oscille sans fin face à une autre source, qui impose presque la tension.
 */
public final class PowerLimiter {

    /** Chute de tension à pleine puissance, sans unité : 5 %, courant pour un petit groupe électrogène. */
    private static final double REGULATION = 0.05;
    /** Écart relatif en dessous duquel on garde la résistance : évite de recalculer le réseau pour rien. */
    private static final double DEAD_BAND = 0.02;

    private final double maxPowerW;
    /** Résistance interne, en multiples de E²/P_max : elle ne dépend plus de la consigne de tension. */
    private double share = REGULATION;

    public PowerLimiter(double maxPowerW) {
        this.maxPowerW = maxPowerW;
    }

    /** @return la résistance interne actuelle, en ohms */
    public double internalOhm(double emfV) {
        return share * emfV * emfV / maxPowerW;
    }

    /**
     * Ajuste la résistance d'après la dernière mesure.
     *
     * @param amps courant fourni ; négatif ou nul si la source ne fournit rien
     * @return vrai si la résistance a changé : le réseau est à recalculer
     */
    public boolean update(double emfV, double amps) {
        double wanted = Math.max(REGULATION, share * emfV * amps / maxPowerW);
        if (Math.abs(wanted - share) <= DEAD_BAND * share) {
            return false;
        }
        share = wanted;
        return true;
    }
}
