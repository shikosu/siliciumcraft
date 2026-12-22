package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Bobine idéale entre {@code a} et {@code b}, en Euler implicite.
 *
 * <p>Avec {@code v = V(a) − V(b)}, {@code v = L·di/dt} donne
 * {@code i = i_prec + (Δt/L)·v}. Le courant de {@code a} vers {@code b} est donc
 * une conductance {@code g = Δt/L} entre {@code a} et {@code b}, en parallèle
 * avec une source de courant {@code i_prec} qui circule de {@code a} vers
 * {@code b} (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §4).
 *
 * <p>Il n'a pas de sens en régime continu pur (pas de temps nul) : utiliser
 * {@link TransientSolver}.
 *
 * @param a        première borne
 * @param b        seconde borne
 * @param henrys   inductance en henrys (finie et strictement positive)
 * @param currentA courant de {@code a} vers {@code b} en ampères à l'instant
 *                 courant ; à la construction, c'est la condition initiale
 *                 (0 A)
 */
public record Inductor(Node a, Node b, double henrys, double currentA)
        implements ReactiveComponent {

    public Inductor {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        if (!(henrys > 0.0) || Double.isInfinite(henrys)) {
            throw new IllegalArgumentException(
                    "Inductance invalide (finie et > 0 requis) : " + henrys + " H");
        }
        if (!Double.isFinite(currentA)) {
            throw new IllegalArgumentException(
                    "Courant initial invalide (fini requis) : " + currentA + " A");
        }
    }

    /** Bobine initialement parcourue par un courant nul. */
    public Inductor(Node a, Node b, double henrys) {
        this(a, b, henrys, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        double timeStepS = system.timeStepS();
        if (!(timeStepS > 0.0)) {
            throw new IllegalStateException(
                    "Bobine en régime continu pur (pas de temps nul) : utiliser TransientSolver");
        }
        double conductanceS = timeStepS / henrys; // g = Δt / L
        system.stampConductance(a, b, conductanceS);
        // i_prec traverse la source de a vers b.
        system.stampCurrentSource(a, b, currentA);
    }

    @Override
    public Inductor advance(Solution solution, double timeStepS) {
        double voltageV = solution.voltage(a) - solution.voltage(b);
        return new Inductor(a, b, henrys, currentA + timeStepS / henrys * voltageV);
    }

    /** Une bobine idéale ne dissipe rien : c'est son courant maximal qui dit quand le fil chauffe. */
    @Override
    public Stress stress(Solution solution) {
        return new Stress(0.0, Math.abs(currentA), 0.0, 0.0);
    }
}
