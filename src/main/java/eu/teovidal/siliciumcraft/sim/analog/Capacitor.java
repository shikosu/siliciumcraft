package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Condensateur entre {@code a} et {@code b}, en Euler implicite.
 *
 * <p>Le courant qui traverse le condensateur de {@code a} vers {@code b} est
 * {@code i = C·dv/dt ≈ C·(v − v_prec)/Δt = g·v − g·v_prec}, avec {@code g = C/Δt}
 * et {@code v = V(a) − V(b)}. C'est une conductance {@code g} entre {@code a} et
 * {@code b}, en parallèle avec une source de courant {@code g·v_prec} injectée
 * dans {@code a} (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §4).
 *
 * <p>Un vrai condensateur a aussi une résistance série r (ESR). Avec v_C la tension de l'armature, la
 * seule qui ait une mémoire : {@code v = v_C + r·i}, donc {@code g = 1/(Δt/C + r)}. Cette résistance
 * borne g à 1/r quand Δt tend vers 0 ; sans elle, un gros condensateur rend la matrice singulière.
 *
 * <p>Il n'a pas de sens en régime continu pur (pas de temps nul) : utiliser
 * {@link TransientSolver}.
 *
 * @param a        première borne
 * @param b        seconde borne
 * @param farads   capacité en farads (finie et strictement positive)
 * @param voltageV tension en volts à l'instant courant, sans la chute dans la résistance
 *                 série ; à la construction, c'est la condition initiale (0 V : déchargé)
 * @param seriesOhm résistance série en ohms (0 : condensateur idéal)
 */
public record Capacitor(Node a, Node b, double farads, double voltageV, double seriesOhm)
        implements ReactiveComponent {

    /**
     * Fuite de l'isolant en régime continu, en ohms. Elle ne sert qu'à donner une tension à un nœud tenu par des
     * condensateurs seulement ; SPICE prend la même valeur (G_min = 10⁻¹² S).
     */
    static final double LEAK_OHM = 1.0e12;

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
        ReactiveComponent.checkSeriesOhm(seriesOhm);
    }

    /** Condensateur idéal. */
    public Capacitor(Node a, Node b, double farads, double voltageV) {
        this(a, b, farads, voltageV, 0.0);
    }

    /** Condensateur idéal, initialement déchargé (0 V). */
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
        double conductanceS = conductanceS(timeStepS);
        system.stampConductance(a, b, conductanceS);
        // g·v_prec est injecté dans a, prélevé sur b.
        system.stampCurrentSource(b, a, conductanceS * voltageV);
    }

    /** g = 1 / (Δt/C + r) */
    private double conductanceS(double timeStepS) {
        return 1.0 / (timeStepS / farads + seriesOhm);
    }

    @Override
    public Capacitor advance(Solution solution, double timeStepS) {
        double acrossV = solution.voltage(a) - solution.voltage(b);
        if (seriesOhm == 0.0) {
            return withState(acrossV);
        }
        double currentA = conductanceS(timeStepS) * (acrossV - voltageV);
        return withState(voltageV + timeStepS / farads * currentA);
    }

    @Override
    public double state() {
        return voltageV;
    }

    @Override
    public Capacitor withState(double newVoltageV) {
        return new Capacitor(a, b, farads, newVoltageV, seriesOhm);
    }

    @Override
    public List<Resistor> steady() {
        return List.of(new Resistor(a, b, LEAK_OHM));
    }

    @Override
    public Capacitor settled(Solution solution) {
        return withState(solution.voltage(a) - solution.voltage(b));
    }

    /**
     * Y = jωC / (1 + jωrC). Avec x = ωrC, la partie réelle vaut ωC·x/(1 + x²) et la partie imaginaire ωC/(1 + x²).
     */
    @Override
    public void stampAc(AcSystem system) {
        double susceptanceS = system.radPerS() * farads;
        double x = susceptanceS * seriesOhm;
        double scaledS = susceptanceS / (1.0 + x * x);
        system.stampAdmittance(a, b, new Complex(scaledS * x, scaledS));
    }

    /** Un condensateur ne chauffe presque pas : seule sa tension compte. */
    @Override
    public Stress stress(Solution solution) {
        return new Stress(0.0, 0.0, Math.abs(solution.voltage(a) - solution.voltage(b)), 0.0);
    }
}
