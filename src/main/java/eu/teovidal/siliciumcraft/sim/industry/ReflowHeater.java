package eu.teovidal.siliciumcraft.sim.industry;

/**
 * Chauffage d'un four à refusion et son thermostat. La température suit une équation du premier ordre,
 * comme la tension d'un circuit RC : {@code C·dT/dt = P − G·(T − T_amb)}.
 */
public final class ReflowHeater {

    /** Capacité thermique, en joules par kelvin (valeur de jeu). */
    public static final double CAPACITY_J_PER_K = 120.0;
    /** Pertes vers l'air ambiant, en watts par kelvin (valeur de jeu). */
    public static final double LOSS_W_PER_K = 1.2;
    public static final double AMBIENT_C = 20.0;
    /** Fusion de la soudure SAC305, en degrés Celsius. */
    public static final double MELTING_C = 217.0;
    /** Un panneau n'entre pas en dessous. */
    public static final double ENTRY_C = 235.0;
    /** Le thermostat rallume en dessous. */
    public static final double THERMOSTAT_ON_C = 240.0;
    /** Le thermostat coupe au-dessus. */
    public static final double THERMOSTAT_OFF_C = 250.0;

    private double temperatureC = AMBIENT_C;
    private boolean heating;

    public double temperatureC() {
        return temperatureC;
    }

    /** @return vrai si les résistances sont sous tension */
    public boolean isHeating() {
        return heating;
    }

    /** @return vrai si la soudure fond */
    public boolean melts() {
        return temperatureC >= MELTING_C;
    }

    /** @return vrai si un panneau peut entrer */
    public boolean isReady() {
        return temperatureC >= ENTRY_C;
    }

    /** @return vrai si cette puissance, maintenue, suffit pour qu'un panneau puisse entrer */
    public static boolean canMelt(double powerW) {
        return AMBIENT_C + powerW / LOSS_W_PER_K >= ENTRY_C;
    }

    /**
     * Thermostat à hystérésis : entre les deux seuils, il garde son état. Sans cet écart, il basculerait
     * sans arrêt.
     */
    public void control(boolean enabled) {
        heating = enabled && temperatureC < (heating ? THERMOSTAT_OFF_C : THERMOSTAT_ON_C);
    }

    /**
     * Avance dans le temps. À puissance constante, l'équation a une solution exacte : la température
     * rejoint {@code T_amb + P/G} avec la constante de temps {@code C/G}.
     */
    public void step(double powerW, double seconds) {
        double finalC = AMBIENT_C + powerW / LOSS_W_PER_K;
        temperatureC = finalC + (temperatureC - finalC) * Math.exp(-seconds * LOSS_W_PER_K / CAPACITY_J_PER_K);
    }

    /** Remet un état enregistré ; une température impossible est ramenée dans les bornes. */
    public void restore(double savedC, boolean wasHeating) {
        temperatureC = Double.isFinite(savedC) ? Math.clamp(savedC, AMBIENT_C, 2 * THERMOSTAT_OFF_C) : AMBIENT_C;
        heating = wasHeating;
    }
}
