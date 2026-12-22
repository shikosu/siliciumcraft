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
 * Le calcul de l'exponentielle et sa limitation sont dans {@link Junction}, qui ajoute aussi
 * une très faible conductance de fuite G_min.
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
        Junction junction = junction();
        double conductanceS = junction.conductanceS(operatingPointV);
        double currentA = junction.currentA(operatingPointV);

        system.stampConductance(anode, cathode, conductanceS);
        // I_eq circule dans le même sens que I_D : de l'anode vers la cathode.
        system.stampCurrentSource(anode, cathode, currentA - conductanceS * operatingPointV);
    }

    @Override
    public Diode linearize(Solution solution) {
        return new Diode(anode, cathode, saturationCurrentA, emissionCoefficient,
                junction().limitRiseV(operatingPointV, junctionVoltage(solution)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.abs(junctionVoltage(solution) - operatingPointV);
    }

    /** @return V(anode) − V(cathode) dans la solution, en volts */
    private double junctionVoltage(Solution solution) {
        return solution.voltage(anode) - solution.voltage(cathode);
    }

    private Junction junction() {
        return new Junction(saturationCurrentA, emissionCoefficient * Junction.THERMAL_VOLTAGE_V);
    }

    /** En direct, la diode chauffe ; en inverse, elle bloque la tension jusqu'au claquage. */
    @Override
    public Stress stress(Solution solution) {
        double voltageV = junctionVoltage(solution);
        double currentA = junction().currentA(voltageV);
        return new Stress(voltageV * currentA, Math.abs(currentA), Math.max(0.0, -voltageV), 0.0);
    }
}
