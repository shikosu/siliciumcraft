package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Condensateur idéal entre {@code a} et {@code b}, en Euler implicite.
 *
 * <p>Le courant qui traverse le condensateur de {@code a} vers {@code b} est
 * {@code i = C·dv/dt ≈ C·(v − v_prec)/Δt = g·v − g·v_prec}, avec {@code g = C/Δt}
 * et {@code v = V(a) − V(b)}. C'est une conductance {@code g} entre {@code a} et
 * {@code b}, en parallèle avec une source de courant {@code g·v_prec} injectée
 * dans {@code a} (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §4).
 *
 * <p>Il n'a pas de sens en régime continu pur (pas de temps nul) : utiliser
 * {@link TransientSolver}.
 *
 * @param a        première borne
 * @param b        seconde borne
 * @param farads   capacité en farads (finie et strictement positive)
 * @param voltageV tension V(a) − V(b) en volts à l'instant courant ; à la
 *                 construction, c'est la condition initiale (0 V : déchargé)
 */
public record Capacitor(Node a, Node b, double farads, double voltageV)
        implements ReactiveComponent {

    public Capacitor {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        if (!(farads > 0.0) || Double.isInfinite(farads)) {
            throw new IllegalArgumentException(
                    "Capacité invalide (finie et > 0 requis) : " + farads + " F");
        }
        if (!Double.isFinite(voltageV)) {
            throw new IllegalArgumentException(
                    "Tension initiale invalide (finie requise) : " + voltageV + " V");
        }
    }

    /** Condensateur initialement déchargé (0 V). */
    public Capacitor(Node a, Node b, double farads) {
        this(a, b, farads, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        double timeStepS = system.timeStepS();
        if (!(timeStepS > 0.0)) {
            throw new IllegalStateException(
                    "Condensateur en régime continu pur (pas de temps nul) : utiliser TransientSolver");
        }
        double conductanceS = farads / timeStepS; // g = C / Δt
        system.stampConductance(a, b, conductanceS);
        // g·v_prec est injecté dans a, prélevé sur b.
        system.stampCurrentSource(b, a, conductanceS * voltageV);
    }

    @Override
    public Capacitor advance(Solution solution, double timeStepS) {
        return new Capacitor(a, b, farads, solution.voltage(a) - solution.voltage(b));
    }

    /** Un condensateur idéal ne chauffe pas : seule sa tension compte. */
    @Override
    public Stress stress(Solution solution) {
        return new Stress(0.0, 0.0, Math.abs(solution.voltage(a) - solution.voltage(b)), 0.0);
    }
}
