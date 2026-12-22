package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Diode idéale à jonction PN (loi de Shockley), sans résistance série ni capacité.
 *
 * <pre>
 *   I_D = I_S · (exp(V_D / (n·V_T)) − 1)        V_D = V(anode) − V(cathode)
 * </pre>
 *
 * <p>Tangente autour de V_k (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §5) :
 * <pre>
 *   G_d  = (I_S / (n·V_T)) · exp(V_k / (n·V_T))       pente au point V_k
 *   I_eq = I_D(V_k) − G_d · V_k                       ordonnée à l'origine
 * </pre>
 *
 * @param anode               anode (le courant direct entre ici)
 * @param cathode             cathode (le courant direct sort ici)
 * @param saturationCurrentA  courant de saturation I_S en ampères (fini et > 0)
 * @param emissionCoefficient coefficient d'émission n, sans unité (fini et > 0,
 *                            en général entre 1 et 2)
 * @param operatingPointV     tension V_k autour de laquelle la diode est
 *                            linéarisée, en volts ; mise à jour par le solveur
 */
public record Diode(Node anode, Node cathode, double saturationCurrentA,
                    double emissionCoefficient, double operatingPointV)
        implements NonlinearComponent {

    /** Tension thermique V_T = k·T/q à 300 K, en volts (docs/04 §5). */
    static final double THERMAL_VOLTAGE_V = 25.85e-3;

    /**
     * Hausse de tension acceptée sans limitation, en multiples de n·V_T (sans
     * unité). Au-delà, la tangente est trop loin de l'exponentielle pour être fiable.
     */
    private static final double MAX_FREE_RISE = 2.0;

    public Diode {
        Objects.requireNonNull(anode, "anode");
        Objects.requireNonNull(cathode, "cathode");
        if (!(saturationCurrentA > 0.0) || Double.isInfinite(saturationCurrentA)) {
            throw new IllegalArgumentException(
                    "Courant de saturation invalide (fini et > 0 requis) : " + saturationCurrentA + " A");
        }
        if (!(emissionCoefficient > 0.0) || Double.isInfinite(emissionCoefficient)) {
            throw new IllegalArgumentException(
                    "Coefficient d'émission invalide (fini et > 0 requis) : " + emissionCoefficient);
        }
        if (!Double.isFinite(operatingPointV)) {
            throw new IllegalArgumentException(
                    "Point de fonctionnement invalide (fini requis) : " + operatingPointV + " V");
        }
    }

    /** Diode dont le calcul démarre à 0 V (non polarisée). */
    public Diode(Node anode, Node cathode, double saturationCurrentA, double emissionCoefficient) {
        this(anode, cathode, saturationCurrentA, emissionCoefficient, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        double slopeV = slopeV();
        double conductanceS = saturationCurrentA / slopeV * Math.exp(operatingPointV / slopeV);
        // expm1(x) = exp(x) − 1, calculé sans perte de précision quand x est proche de 0.
        double currentA = saturationCurrentA * Math.expm1(operatingPointV / slopeV);

        system.stampConductance(anode, cathode, conductanceS);
        // I_eq circule dans le même sens que I_D : de l'anode vers la cathode.
        system.stampCurrentSource(anode, cathode, currentA - conductanceS * operatingPointV);
    }

    @Override
    public Diode linearize(Solution solution) {
        return new Diode(anode, cathode, saturationCurrentA, emissionCoefficient,
                limitRise(junctionVoltage(solution)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.abs(junctionVoltage(solution) - operatingPointV);
    }

    /**
     * Limitation de jonction. Une tangente presque plate (diode bloquée) peut
     * annoncer plusieurs volts aux bornes de la diode ; exp(5 V / 45 mV) vaut alors
     * ~1e48. On avance donc seulement jusqu'à la tension où la <b>vraie</b>
     * exponentielle fournit le courant prévu par la tangente :
     * <pre>
     *   exp(δ / nV_T) = 1 + Δ / nV_T    ⇒    δ = nV_T · ln(1 + Δ / nV_T)
     * </pre>
     * avec Δ la hausse demandée et δ la hausse accordée. Une baisse n'est jamais
     * limitée : l'exponentielle y décroît, elle ne peut pas diverger.
     *
     * @param targetV tension de jonction demandée par la solution, en volts
     * @return tension à utiliser pour la prochaine tangente, en volts
     */
    private double limitRise(double targetV) {
        double slopeV = slopeV();
        // En inverse, on mesure la hausse depuis 0 V : l'exponentielle est négligeable en dessous.
        double startV = Math.max(operatingPointV, 0.0);
        double riseV = targetV - startV;
        if (riseV <= MAX_FREE_RISE * slopeV) {
            return targetV;
        }
        return startV + slopeV * Math.log1p(riseV / slopeV); // log1p(x) = ln(1 + x)
    }

    /** @return V(anode) − V(cathode) dans la solution, en volts */
    private double junctionVoltage(Solution solution) {
        return solution.voltage(anode) - solution.voltage(cathode);
    }

    /** @return n·V_T en volts : hausse de tension qui multiplie le courant par e */
    private double slopeV() {
        return emissionCoefficient * THERMAL_VOLTAGE_V;
    }
}
