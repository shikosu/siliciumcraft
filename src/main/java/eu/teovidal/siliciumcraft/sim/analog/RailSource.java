package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Rail d'une alimentation à découpage, entre un nœud et la masse : une source de tension qui ne donne pas plus
 * qu'un courant limite. Avec e l'écart entre la consigne et la tension du nœud :
 *
 * <pre>
 *   I = I_max · lissage(e / (r · I_max))        lissage(x) = x / √(1 + x²), de −1 à +1
 * </pre>
 *
 * <p>Loin de la limite, c'est une source de résistance interne r : I ≈ e / r. En court-circuit, I tend vers
 * I_max et la tension s'effondre. Le rail négatif a une consigne négative, et le même calcul lui va.
 *
 * <p>Contrairement à {@link VoltageSource}, ce composant n'ajoute aucune inconnue au système. Il peut absorber
 * du courant comme il en fournit : un vrai rail ne le ferait pas, mais sa tension monterait alors sans fin.
 *
 * @param node      nœud alimenté
 * @param setpointV consigne, en volts, positive ou négative
 * @param limitA    courant limite, en ampères
 * @param at        tension du nœud autour de laquelle le rail est linéarisé, en volts
 */
public record RailSource(Node node, double setpointV, double limitA, double at) implements NonlinearComponent {

    /** Résistance interne, en ohms : avec 550 mA de limite, 28 mV de chute à 250 mA et 0,12 V à 500 mA. */
    static final double SERIES_OHM = 0.1;

    public RailSource {
        Objects.requireNonNull(node, "node");
        if (!Double.isFinite(setpointV) || !Double.isFinite(at) || !(limitA > 0.0) || Double.isInfinite(limitA)) {
            throw new IllegalArgumentException("Rail invalide : " + setpointV + " V, " + limitA + " A, " + at + " V");
        }
    }

    /** Rail dont le calcul part de sa consigne : le bon point de départ, sauf en surcharge. */
    public RailSource(Node node, double setpointV, double limitA) {
        this(node, setpointV, limitA, setpointV);
    }

    private double currentA(double volts) {
        return limitA * Smooth.sign((setpointV - volts) / (SERIES_OHM * limitA));
    }

    /** @return le courant qui sort du rail vers le circuit, en ampères ; négatif sur un rail négatif */
    public double deliveredA(Solution solution) {
        return currentA(solution.voltage(node));
    }

    @Override
    public void stamp(MnaSystem system) {
        double slopeS = Smooth.signSlope((setpointV - at) / (SERIES_OHM * limitA)) / SERIES_OHM;
        system.stampConductance(node, Node.GROUND, slopeS + Junction.GMIN_S);
        // I(v) ≈ I(at) − pente · (v − at), et ce courant entre dans le nœud.
        system.stampCurrentSource(Node.GROUND, node, currentA(at) + slopeS * at);
    }

    /** L'écart à la consigne commande un étage saturable : même limitation que l'erreur d'un régulateur. */
    @Override
    public RailSource linearize(Solution solution) {
        double errorV = Smooth.limitErrorV(setpointV - at, setpointV - solution.voltage(node));
        return new RailSource(node, setpointV, limitA, setpointV - errorV);
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.abs(solution.voltage(node) - at);
    }

    /** Un appareil protégé : sa limite de courant suffit. */
    @Override
    public Stress stress(Solution solution) {
        return Stress.NONE;
    }
}
