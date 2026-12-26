package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Bobine entre {@code a} et {@code b}, en Euler implicite.
 *
 * <p>Avec {@code v = V(a) − V(b)}, {@code v = L·di/dt} donne
 * {@code i = i_prec + (Δt/L)·v}. Le courant de {@code a} vers {@code b} est donc
 * une conductance {@code g = Δt/L} entre {@code a} et {@code b}, en parallèle
 * avec une source de courant {@code i_prec} qui circule de {@code a} vers
 * {@code b} (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §4).
 *
 * <p>Le fil d'une vraie bobine a une résistance r, en série : {@code v = L·di/dt + r·i}, donc
 * {@code i = (i_prec + (Δt/L)·v) / (1 + r·Δt/L)}. Elle borne g à 1/r quand Δt est grand.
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
 * @param seriesOhm résistance du fil en ohms (0 : bobine idéale)
 */
public record Inductor(Node a, Node b, double henrys, double currentA, double seriesOhm)
        implements ReactiveComponent {

    /** Résistance d'une bobine idéale en régime continu, en ohms : un fil, sans rendre la matrice singulière. */
    private static final double SHORT_OHM = 1.0e-6;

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
        ReactiveComponent.checkSeriesOhm(seriesOhm);
    }

    /** Bobine idéale. */
    public Inductor(Node a, Node b, double henrys, double currentA) {
        this(a, b, henrys, currentA, 0.0);
    }

    /** Bobine idéale, initialement parcourue par un courant nul. */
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
        double damping = 1.0 + seriesOhm * timeStepS / henrys;
        system.stampConductance(a, b, timeStepS / henrys / damping); // g = Δt / L pour une bobine idéale
        // i_prec traverse la source de a vers b.
        system.stampCurrentSource(a, b, currentA / damping);
    }

    @Override
    public Inductor advance(Solution solution, double timeStepS) {
        double voltageV = solution.voltage(a) - solution.voltage(b);
        return withState((currentA + timeStepS / henrys * voltageV) / (1.0 + seriesOhm * timeStepS / henrys));
    }

    @Override
    public double state() {
        return currentA;
    }

    @Override
    public Inductor withState(double newCurrentA) {
        return new Inductor(a, b, henrys, newCurrentA, seriesOhm);
    }

    private double steadyOhm() {
        return Math.max(seriesOhm, SHORT_OHM);
    }

    /** @return cette bobine avec la résistance de {@link #steady} : sur un pas très long, Δt/L ne diverge plus */
    Inductor withSteadyResistance() {
        return new Inductor(a, b, henrys, currentA, steadyOhm());
    }

    @Override
    public List<Resistor> steady() {
        return List.of(new Resistor(a, b, steadyOhm()));
    }

    @Override
    public Inductor settled(Solution solution) {
        return withState((solution.voltage(a) - solution.voltage(b)) / steadyOhm());
    }

    /** Y = 1 / (r + jωL) */
    @Override
    public void stampAc(AcSystem system) {
        system.stampAdmittance(a, b, new Complex(seriesOhm, system.radPerS() * henrys).inverse());
    }

    /** C'est le courant maximal de la bobine qui dit quand son fil chauffe trop. */
    @Override
    public Stress stress(Solution solution) {
        return new Stress(0.0, Math.abs(currentA), 0.0, 0.0);
    }
}
