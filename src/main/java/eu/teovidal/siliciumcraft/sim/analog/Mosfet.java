package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Transistor MOSFET à trois broches (substrat relié à la source), sans capacités internes.
 *
 * <p>Son courant dépend de <b>deux</b> tensions. Sa tangente est donc un plan (voir
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §5) :
 * <pre>
 *   I_D ≈ g_m · V_GS + g_ds · V_DS + I_eq
 *         │            │             └ source de courant constante
 *         │            └ conductance entre drain et source
 *         └ source de courant commandée par la grille
 * </pre>
 * Aucun courant n'entre dans la grille : elle doit être reliée à autre chose, sinon son
 * nœud est flottant et le solveur le signale.
 *
 * @param gate         grille
 * @param drain        drain
 * @param source       source
 * @param model        paramètres du transistor
 * @param gateSourceV  V_GS autour de laquelle il est linéarisé, en volts
 * @param drainSourceV V_DS autour de laquelle il est linéarisé, en volts
 */
public record Mosfet(Node gate, Node drain, Node source, MosfetModel model,
                     double gateSourceV, double drainSourceV) implements NonlinearComponent {

    /** Variation toujours acceptée en une itération, en volts (voir {@link #limitStep}). */
    private static final double FREE_STEP_V = 1.0;

    public Mosfet {
        Objects.requireNonNull(gate, "gate");
        Objects.requireNonNull(drain, "drain");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(model, "model");
        if (!Double.isFinite(gateSourceV) || !Double.isFinite(drainSourceV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide (fini requis) : V_GS = "
                    + gateSourceV + " V, V_DS = " + drainSourceV + " V");
        }
    }

    /** MOSFET dont le calcul démarre bloqué, à 0 V. */
    public Mosfet(Node gate, Node drain, Node source, MosfetModel model) {
        this(gate, drain, source, model, 0.0, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        // 1. Se ramener au canal N : le signe vaut −1 pour un canal P.
        double sign = model.channel().sign();
        double vgs = sign * gateSourceV;
        double vds = sign * drainSourceV;

        // 2. Le MOSFET est symétrique : si V_DS < 0, drain et source échangent leurs rôles.
        Node effectiveDrain = drain;
        Node effectiveSource = source;
        if (vds < 0.0) {
            effectiveDrain = source;
            effectiveSource = drain;
            vgs -= vds; // V_GD devient le nouveau V_GS
            vds = -vds;
        }

        // 3. Écrire le plan tangent. G_min évite un nœud flottant entre deux MOSFET bloqués.
        MosfetModel.Tangent tangent = model.tangentAt(vgs, vds);
        system.stampConductance(effectiveDrain, effectiveSource,
                tangent.outputConductanceS() + Junction.GMIN_S);
        system.stampTransconductance(effectiveDrain, effectiveSource, gate, effectiveSource,
                tangent.transconductanceS());
        double offsetA = tangent.drainCurrentA() - tangent.transconductanceS() * vgs
                - tangent.outputConductanceS() * vds;
        system.stampCurrentSource(effectiveDrain, effectiveSource, sign * offsetA);
    }

    @Override
    public Mosfet linearize(Solution solution) {
        return new Mosfet(gate, drain, source, model,
                limitStep(gateSourceV, solution.voltage(gate) - solution.voltage(source)),
                limitStep(drainSourceV, solution.voltage(drain) - solution.voltage(source)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        double gateSourceErrorV =
                Math.abs(solution.voltage(gate) - solution.voltage(source) - gateSourceV);
        double drainSourceErrorV =
                Math.abs(solution.voltage(drain) - solution.voltage(source) - drainSourceV);
        return Math.max(gateSourceErrorV, drainSourceErrorV);
    }

    /**
     * Limite la variation d'une tension en une itération à {@code 1 V + |tension actuelle|}.
     * Une porte logique a un gain élevé : sans limite, Newton peut sauter d'un état bloqué
     * à un état saturé et inversement. Le pas double à chaque fois, donc même 100 V
     * s'atteignent en 7 itérations.
     */
    private static double limitStep(double fromV, double targetV) {
        double maxStepV = FREE_STEP_V + Math.abs(fromV);
        return fromV + Math.clamp(targetV - fromV, -maxStepV, maxStepV);
    }

    /** P = |V_DS|·I_D. La grille est isolée par un oxyde très fin : |V_GS| a sa propre limite. */
    @Override
    public Stress stress(Solution solution) {
        double sign = model.channel().sign();
        double vgs = sign * (solution.voltage(gate) - solution.voltage(source));
        double vds = sign * (solution.voltage(drain) - solution.voltage(source));
        double currentA = vds >= 0.0 ? model.tangentAt(vgs, vds).drainCurrentA()
                : model.tangentAt(vgs - vds, -vds).drainCurrentA(); // drain et source échangés
        return new Stress(Math.abs(vds) * currentA, currentA, Math.abs(vds), Math.abs(vgs));
    }
}
