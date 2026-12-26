package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Diode zener (série BZX55) : en direct, une diode silicium (les constantes de la 1N4148) ; en
 * inverse, une seconde exponentielle centrée sur la tension zener.
 *
 * <pre>
 *   I(v) = I_S·(exp(v / nV_T) − 1) + G_min·v − 5 mA·(exp((−v − V_z)/V_K) − exp(−V_z/V_K))
 * </pre>
 *
 * <p>V_K fixe la raideur du coude : à 5 mA, la résistance dynamique vaut V_K / 5 mA. Il dépend de V_z
 * ({@link #kneeV}) : le coude d'une zener de moins de 6 V est mou, celui d'une 7,5 V est raide.
 *
 * @param anode     anode
 * @param cathode   cathode (reliée au côté positif pour réguler)
 * @param zenerV    tension zener V_z à 5 mA, en volts
 * @param junctionV point de fonctionnement V(anode) − V(cathode) de la linéarisation, en volts
 */
public record Zener(Node anode, Node cathode, double zenerV, double junctionV)
        implements NonlinearComponent {

    /** Bornes de la tension zener, en volts. */
    public static final double MIN_ZENER_V = 2.4;
    public static final double MAX_ZENER_V = 47.0;
    /** Courant inverse auquel la fiche définit V_z, en ampères. */
    private static final double TEST_CURRENT_A = 5.0e-3;
    /** Jonction directe : I_S et n·V_T de la 1N4148. */
    private static final Junction FORWARD = new Junction(2.52e-9, 1.752 * Junction.THERMAL_VOLTAGE_V);

    /*
     * V_K = min(Z_z·5 mA, Z_zk·1 mA), d'après les maxima de la fiche Vishay BZX55 (doc. 85604, p. 2) :
     * tensions zener et V_K correspondants, en volts.
     */
    private static final double[] TABLE_ZENER_V =
            {2.4, 4.3, 4.7, 5.1, 5.6, 6.2, 6.8, 7.5, 8.2, 9.1, 10, 12, 15, 18, 24, 36, 47};
    private static final double[] TABLE_KNEE_V = {0.425, 0.375, 0.300, 0.175, 0.125, 0.050, 0.040, 0.035,
            0.035, 0.050, 0.070, 0.090, 0.110, 0.170, 0.220, 0.220, 0.275};

    public Zener {
        Objects.requireNonNull(anode, "anode");
        Objects.requireNonNull(cathode, "cathode");
        if (!(zenerV >= MIN_ZENER_V && zenerV <= MAX_ZENER_V)) {
            throw new IllegalArgumentException("Tension zener hors limites : " + zenerV + " V");
        }
        if (!Double.isFinite(junctionV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + junctionV + " V");
        }
    }

    /** Zener dont le calcul démarre à 0 V. */
    public Zener(Node anode, Node cathode, double zenerV) {
        this(anode, cathode, zenerV, 0.0);
    }

    /** @return V_K pour cette tension zener, interpolé dans la table et constant au-delà, en volts */
    public static double kneeV(double zenerV) {
        if (zenerV <= TABLE_ZENER_V[0]) {
            return TABLE_KNEE_V[0];
        }
        for (int i = 1; i < TABLE_ZENER_V.length; i++) {
            if (zenerV <= TABLE_ZENER_V[i]) {
                double fraction = (zenerV - TABLE_ZENER_V[i - 1]) / (TABLE_ZENER_V[i] - TABLE_ZENER_V[i - 1]);
                return TABLE_KNEE_V[i - 1] + fraction * (TABLE_KNEE_V[i] - TABLE_KNEE_V[i - 1]);
            }
        }
        return TABLE_KNEE_V[TABLE_KNEE_V.length - 1];
    }

    /** @return I(v), de l'anode vers la cathode, en ampères */
    double currentA(double v) {
        double kneeV = kneeV(zenerV);
        double reverseA = TEST_CURRENT_A * (Math.exp((-v - zenerV) / kneeV) - Math.exp(-zenerV / kneeV));
        return FORWARD.currentA(v) - reverseA;
    }

    /** @return dI/dv, en siemens */
    double conductanceS(double v) {
        double kneeV = kneeV(zenerV);
        return FORWARD.conductanceS(v) + TEST_CURRENT_A / kneeV * Math.exp((-v - zenerV) / kneeV);
    }

    @Override
    public void stamp(MnaSystem system) {
        double conductanceS = conductanceS(junctionV);
        system.stampConductance(anode, cathode, conductanceS);
        system.stampCurrentSource(anode, cathode, currentA(junctionV) - conductanceS * junctionV);
    }

    private double voltageV(Solution solution) {
        return solution.voltage(anode) - solution.voltage(cathode);
    }

    /** Chacune des deux exponentielles limite la montée de son côté. */
    @Override
    public Zener linearize(Solution solution) {
        double next = FORWARD.limitRiseV(junctionV, voltageV(solution));
        // Côté inverse, la tension qui fait monter le courant est x = −v − V_z.
        double x = -next - zenerV;
        double limitedX = new Junction(TEST_CURRENT_A, kneeV(zenerV)).limitRiseV(-junctionV - zenerV, x);
        return new Zener(anode, cathode, zenerV, limitedX == x ? next : -limitedX - zenerV);
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.abs(voltageV(solution) - junctionV);
    }

    /** La zener est faite pour conduire en inverse : seule la chaleur la détruit. */
    @Override
    public Stress stress(Solution solution) {
        double v = voltageV(solution);
        double currentA = currentA(v);
        return new Stress(v * currentA, Math.abs(currentA), 0.0, 0.0);
    }
}
