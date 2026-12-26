package eu.teovidal.siliciumcraft.sim.industry;

/**
 * Chauffe d'une machine à souder, avec son thermostat : le four à refusion, ou le bain d'une machine à vague.
 *
 * <p>Modèle du premier ordre, comme un circuit RC : {@code C·dT/dt = P − G·(T − T_amb)}. La puissance joue le
 * rôle du courant, la température celui de la tension.
 */
public final class SolderHeater {

    public static final double AMBIENT_C = 20.0;
    /** Fusion de la soudure SAC305, en degrés Celsius. */
    public static final double MELTING_C = 217.0;

    /** Ce qui distingue deux machines. Les capacités et les pertes sont des valeurs de jeu. */
    public enum Profile {
        /** De l'air chaud : léger, il monte vite. Le pic d'une refusion SAC305 est vers 245 °C. */
        REFLOW(120.0, 1.2, 235.0, 240.0, 250.0),
        /** Un bac de métal fondu : lourd, il monte lentement. Une vague SAC305 se tient vers 255 °C. */
        WAVE(150.0, 1.2, 248.0, 252.0, 258.0);

        private final double capacityJPerK;
        private final double lossWPerK;
        private final double entryC;
        private final double thermostatOnC;
        private final double thermostatOffC;

        Profile(double capacityJPerK, double lossWPerK, double entryC, double thermostatOnC, double thermostatOffC) {
            this.capacityJPerK = capacityJPerK;
            this.lossWPerK = lossWPerK;
            this.entryC = entryC;
            this.thermostatOnC = thermostatOnC;
            this.thermostatOffC = thermostatOffC;
        }

        /** @return capacité thermique, en joules par kelvin */
        public double capacityJPerK() {
            return capacityJPerK;
        }

        /** @return pertes vers l'air ambiant, en watts par kelvin */
        public double lossWPerK() {
            return lossWPerK;
        }

        /** @return constante de temps {@code C/G}, en secondes */
        public double tauS() {
            return capacityJPerK / lossWPerK;
        }

        /** @return température en dessous de laquelle un panneau n'entre pas, en degrés Celsius */
        public double entryC() {
            return entryC;
        }

        /** @return température de consigne, au milieu des deux seuils du thermostat, en degrés Celsius */
        public double targetC() {
            return (thermostatOnC + thermostatOffC) / 2;
        }

        /** @return vrai si cette puissance, maintenue, suffit pour qu'un panneau puisse entrer */
        public boolean canReachEntry(double powerW) {
            return AMBIENT_C + powerW / lossWPerK >= entryC;
        }
    }

    private final Profile profile;
    private double temperatureC = AMBIENT_C;
    private boolean heating;

    public SolderHeater(Profile profile) {
        this.profile = profile;
    }

    public Profile profile() {
        return profile;
    }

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
        return temperatureC >= profile.entryC;
    }

    /**
     * Thermostat à hystérésis : entre les deux seuils, il garde son état. Sans cet écart, il basculerait
     * sans arrêt.
     */
    public void control(boolean enabled) {
        heating = enabled && temperatureC < (heating ? profile.thermostatOffC : profile.thermostatOnC);
    }

    /**
     * Avance dans le temps. À puissance constante, l'équation a une solution exacte : la température
     * rejoint {@code T_amb + P/G} avec la constante de temps {@code C/G}.
     */
    public void step(double powerW, double seconds) {
        double finalC = AMBIENT_C + powerW / profile.lossWPerK;
        temperatureC = finalC + (temperatureC - finalC) * Math.exp(-seconds / profile.tauS());
    }

    /** Remet un état enregistré ; une température impossible est ramenée dans les bornes. */
    public void restore(double savedC, boolean wasHeating) {
        temperatureC = Double.isFinite(savedC) ? Math.clamp(savedC, AMBIENT_C, 2 * profile.thermostatOffC) : AMBIENT_C;
        heating = wasHeating;
    }
}
