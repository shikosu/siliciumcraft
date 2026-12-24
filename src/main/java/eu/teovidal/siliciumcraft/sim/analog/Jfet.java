package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Transistor à effet de champ à jonction (JFET), sans capacités internes. Trois branches (canal N) :
 *
 * <pre>
 *   canal         drain → source    loi de {@link JfetModel}
 *   jonctions     grille → source   I_S · (exp(V_GS/V_T) − 1)
 *                 grille → drain    I_S · (exp(V_GD/V_T) − 1)
 * </pre>
 *
 * <p>La grille n'est pas isolée, contrairement à celle d'un {@link Mosfet} : elle ne prend aucun courant tant
 * que ses jonctions sont en inverse, mais une V_GS au-dessus de 0,5 V environ les fait conduire.
 *
 * @param gate        grille
 * @param drain       drain
 * @param source      source
 * @param model       paramètres du transistor
 * @param gateSourceV V_GS autour de laquelle il est linéarisé, en volts
 * @param gateDrainV  V_GD autour de laquelle il est linéarisé, en volts
 */
public record Jfet(Node gate, Node drain, Node source, JfetModel model,
                   double gateSourceV, double gateDrainV) implements NonlinearComponent {

    /**
     * Jonctions de la grille : I_S = 10⁻¹⁴ A, la valeur par défaut de SPICE, soit 0,65 V pour 1 mA (choix de
     * jeu : les fiches ne donnent pas cette chute).
     */
    private static final Junction GATE = new Junction(1.0e-14, Junction.THERMAL_VOLTAGE_V);

    /**
     * Fuite de chaque branche, en siemens : 15 pA sous 15 V. La fiche admet 1 nA (I_GSS), que {@link Junction#GMIN_S}
     * dépasserait : une grille sert souvent à lire un condensateur sans le vider.
     */
    private static final double LEAK_S = 1.0e-12;

    public Jfet {
        Objects.requireNonNull(gate, "gate");
        Objects.requireNonNull(drain, "drain");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(model, "model");
        if (!Double.isFinite(gateSourceV) || !Double.isFinite(gateDrainV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide (fini requis) : V_GS = "
                    + gateSourceV + " V, V_GD = " + gateDrainV + " V");
        }
    }

    /** JFET dont le calcul part de 0 V : passant. */
    public Jfet(Node gate, Node drain, Node source, JfetModel model) {
        this(gate, drain, source, model, 0.0, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        double sign = model.channel().sign();
        double vgs = sign * gateSourceV;
        double vgd = sign * gateDrainV;
        stampJunction(system, source, sign, vgs);
        stampJunction(system, drain, sign, vgd);

        // Le canal est symétrique : si V_DS < 0, drain et source échangent leurs rôles.
        boolean forward = vgs >= vgd;
        Node high = forward ? drain : source;
        Node low = forward ? source : drain;
        double control = Math.max(vgs, vgd);
        double across = Math.abs(vgs - vgd);
        MosfetModel.Tangent channel = model.tangentAt(control, across);
        double gm = channel.transconductanceS();
        double gds = channel.outputConductanceS();
        system.stampConductance(high, low, gds + LEAK_S);
        system.stampTransconductance(high, low, gate, low, gm);
        system.stampCurrentSource(high, low, sign * (channel.drainCurrentA() - gm * control - gds * across));
    }

    private void stampJunction(MnaSystem system, Node terminal, double sign, double v) {
        double slopeS = gateSlopeS(v);
        system.stampConductance(gate, terminal, slopeS);
        system.stampCurrentSource(gate, terminal, sign * (gateA(v) - slopeS * v));
    }

    /** Courant d'une jonction ; la fuite commune {@link Junction#GMIN_S} est remplacée par celle du JFET. */
    static double gateA(double v) {
        return GATE.currentA(v) + (LEAK_S - Junction.GMIN_S) * v;
    }

    /** @return la pente de {@link #gateA}, en siemens */
    static double gateSlopeS(double v) {
        return GATE.conductanceS(v) + LEAK_S - Junction.GMIN_S;
    }

    @Override
    public Jfet linearize(Solution solution) {
        return new Jfet(gate, drain, source, model, limit(gateSourceV, across(solution, source)),
                limit(gateDrainV, across(solution, drain)));
    }

    /** @return V(grille) − V(broche), en volts */
    private double across(Solution solution, Node terminal) {
        return solution.voltage(gate) - solution.voltage(terminal);
    }

    /** Une tension bouge d'un pas borné, comme dans un MOSFET, et ne s'enfonce que peu à peu dans la jonction. */
    private double limit(double fromV, double toV) {
        double sign = model.channel().sign();
        return sign * GATE.limitRiseV(sign * fromV, Smooth.limitVoltageV(sign * fromV, sign * toV));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.max(Math.abs(across(solution, source) - gateSourceV),
                Math.abs(across(solution, drain) - gateDrainV));
    }

    /**
     * Le courant surveillé est celui de la <b>grille</b>, le seul que les fiches limitent : le canal limite le
     * sien tout seul. La tension de commande est la plus grande tension inverse des deux jonctions.
     */
    @Override
    public Stress stress(Solution solution) {
        double sign = model.channel().sign();
        double vgs = sign * across(solution, source);
        double vgd = sign * across(solution, drain);
        double vds = Math.abs(vgs - vgd);
        double sourceA = gateA(vgs);
        double drainA = gateA(vgd);
        double channelA = model.tangentAt(Math.max(vgs, vgd), vds).drainCurrentA() + LEAK_S * vds;
        return new Stress(vds * channelA + vgs * sourceA + vgd * drainA, Math.max(0.0, sourceA + drainA), vds,
                Math.max(0.0, -Math.min(vgs, vgd)));
    }
}
