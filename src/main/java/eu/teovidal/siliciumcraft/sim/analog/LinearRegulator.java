package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Régulateur linéaire 5 V de type 7805, en macromodèle. Avec vi et vo les tensions d'entrée et de sortie
 * par rapport à la broche commune, et vd = vi − vo :
 *
 * <pre>
 *   e  = 5,0085 + (vi − 10)/7943 − vo                consigne moins sortie
 *   P  = 15,5 / ⁴√(vd⁺⁴ + 6,74⁴)                     limite de courant : 2,2 A, puis 15,5 W
 *   L  = P·(½ + ½·lissage(vo/4,5))·θ(T)              repliement en court-circuit, puis coupure thermique
 *   G  = max(0, vd − 1,7 V)/0,3 Ω                    tension de déchet : 2 V à 1 A
 *   I  = min(max(0, e)/17 mΩ, min(L, G))             avec les min et max arrondis de {@link Smooth}
 * </pre>
 *
 * <p>I va de l'entrée à la sortie : ce régulateur fournit du courant, il n'en absorbe pas. La broche
 * commune reçoit en plus 4,2 mA. La puce chauffe de 19 °C/W avec une constante de temps de 10 s ; vers
 * 150 °C elle réduit son courant, comme la vraie. Une surcharge ne la détruit donc pas, contrairement à
 * une tension d'entrée excessive.
 *
 * <p>Valeurs : TI µA7805C, SLVS056P, §7.1 (150 °C), §7.4 (boîtier KCS) et §7.5. L'instabilité d'un vrai
 * régulateur sans condensateurs n'est pas modélisée.
 *
 * @param in       entrée
 * @param out      sortie
 * @param common   broche commune
 * @param celsius  température de la puce, en degrés Celsius
 * @param powerW   puissance dissipée à la fin du pas précédent, en watts
 * @param inputV   point de fonctionnement vi de la linéarisation, en volts
 * @param outputV  point de fonctionnement vo de la linéarisation, en volts
 */
public record LinearRegulator(Node in, Node out, Node common, double celsius, double powerW, double inputV,
                              double outputV) implements NonlinearComponent, EvolvingComponent {

    /** Température ambiante, en degrés Celsius. */
    public static final double AMBIENT_C = 25.0;
    /** Température où la protection thermique a divisé le courant par deux, en degrés Celsius. */
    public static final double SHUTDOWN_C = 150.0;

    /** Consigne à vide sous 10 V : la sortie vaut 5,000 V à 0,5 A. */
    private static final double SETPOINT_V = 5.0085;
    private static final double SETPOINT_INPUT_V = 10.0;
    /** Réjection de l'entrée : 78 dB. */
    private static final double RIPPLE_REJECTION = 7943.0;
    private static final double OUTPUT_OHM = 0.017;
    /** Arrondi du passage à courant nul, en volts. */
    private static final double KNEE_V = 2.0e-3;

    private static final double LIMIT_W = 15.5;
    private static final double LIMIT_KNEE_V = 6.739;
    /** Tension de sortie au-dessus de laquelle le repliement n'agit plus, en volts. */
    private static final double FOLDBACK_V = 4.5;
    private static final double FOLDBACK_SHARE = 0.5;
    private static final double THERMAL_WIDTH_C = 2.0;

    private static final double DROPOUT_V = 1.7;
    private static final double DROPOUT_OHM = 0.3;
    private static final double DROPOUT_WIDTH_V = 0.05;

    /** Courant de la broche commune, atteint dès quelques volts d'entrée. */
    private static final double BIAS_A = 4.2e-3;
    private static final double BIAS_KNEE_V = 1.0;

    private static final double THERMAL_OHM_C_PER_W = 19.0;
    private static final double THERMAL_TIME_S = 10.0;
    /** Sous cette température finale, la protection n'agit pas : la carte peut s'endormir. */
    private static final double SAFE_C = 125.0;
    private static final double SETTLED_C = 0.05;

    public LinearRegulator {
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(common, "common");
        if (!Double.isFinite(celsius) || !Double.isFinite(powerW) || !Double.isFinite(inputV)
                || !Double.isFinite(outputV)) {
            throw new IllegalArgumentException("Régulateur invalide : " + celsius + " °C, " + powerW + " W, "
                    + inputV + " V, " + outputV + " V");
        }
    }

    /** Régulateur froid, calcul partant de 0 V. */
    public LinearRegulator(Node in, Node out, Node common) {
        this(in, out, common, AMBIENT_C, 0.0, 0.0, 0.0);
    }

    /** Un courant et ses pentes par rapport à vi et à vo. */
    record Slopes(double currentA, double inputS, double outputS) {
    }

    private static double setpointV(double vi) {
        return SETPOINT_V + (vi - SETPOINT_INPUT_V) / RIPPLE_REJECTION;
    }

    /** @return le courant I de l'entrée à la sortie, et ses pentes */
    static Slopes passAt(double vi, double vo, double celsius) {
        double vd = vi - vo;

        double errorV = setpointV(vi) - vo;
        double wantedA = Smooth.ramp(errorV, KNEE_V) / OUTPUT_OHM;
        double wantedS = Smooth.step(errorV, KNEE_V) / OUTPUT_OHM; // dI/de

        double positiveV = Math.max(0.0, vd);
        double fourth = Math.pow(positiveV, 4) + Math.pow(LIMIT_KNEE_V, 4);
        double safeA = LIMIT_W / Math.sqrt(Math.sqrt(fourth));
        double safeS = -safeA * Math.pow(positiveV, 3) / fourth; // d/dvd
        double t = Math.clamp(vo / FOLDBACK_V, 0.0, 1.0);
        double fold = 1.0 - FOLDBACK_SHARE + FOLDBACK_SHARE * t * t * (3.0 - 2.0 * t);
        double foldPerV = FOLDBACK_SHARE * 6.0 * t * (1.0 - t) / FOLDBACK_V;
        double thermal = Smooth.step(SHUTDOWN_C - celsius, THERMAL_WIDTH_C);
        double limitA = safeA * fold * thermal;

        double pathA = Smooth.ramp(vd - DROPOUT_V, DROPOUT_WIDTH_V) / DROPOUT_OHM;
        double pathS = Smooth.step(vd - DROPOUT_V, DROPOUT_WIDTH_V) / DROPOUT_OHM; // d/dvd

        double maxA = Smooth.min(limitA, pathA);
        double byLimit = Smooth.minSlope(limitA, pathA);
        double maxPerDrop = byLimit * safeS * fold * thermal + Smooth.minSlope(pathA, limitA) * pathS;
        double maxPerOutput = byLimit * safeA * foldPerV * thermal;

        double byError = Smooth.minSlope(wantedA, maxA) * wantedS;
        double byMax = Smooth.minSlope(maxA, wantedA);
        return new Slopes(Smooth.min(wantedA, maxA),
                byError / RIPPLE_REJECTION + byMax * maxPerDrop,
                -byError + byMax * (maxPerOutput - maxPerDrop));
    }

    private static double biasA(double vi) {
        return BIAS_A * Smooth.sign(vi / BIAS_KNEE_V);
    }

    private static double dissipatedW(double vi, double vo, double celsius) {
        return (vi - vo) * passAt(vi, vo, celsius).currentA() + vi * biasA(vi);
    }

    @Override
    public void stamp(MnaSystem system) {
        Slopes pass = passAt(inputV, outputV, celsius);
        system.stampConductance(in, common, Junction.GMIN_S);
        system.stampConductance(out, common, Junction.GMIN_S);
        system.stampTransconductance(in, out, in, common, pass.inputS());
        system.stampTransconductance(in, out, out, common, pass.outputS());
        system.stampCurrentSource(in, out,
                pass.currentA() - pass.inputS() * inputV - pass.outputS() * outputV);

        double biasS = BIAS_A / BIAS_KNEE_V * Smooth.signSlope(inputV / BIAS_KNEE_V);
        system.stampConductance(in, common, biasS);
        system.stampCurrentSource(in, common, biasA(inputV) - biasS * inputV);
    }

    private double inputVoltageV(Solution solution) {
        return solution.voltage(in) - solution.voltage(common);
    }

    private double outputVoltageV(Solution solution) {
        return solution.voltage(out) - solution.voltage(common);
    }

    @Override
    public LinearRegulator linearize(Solution solution) {
        double toInputV = inputVoltageV(solution);
        double nextInputV = Smooth.limitVoltageV(inputV, toInputV);
        double errorV = Smooth.limitErrorV(setpointV(inputV) - outputV,
                setpointV(toInputV) - outputVoltageV(solution));
        return new LinearRegulator(in, out, common, celsius, powerW, nextInputV,
                setpointV(nextInputV) - errorV);
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.max(Math.abs(inputVoltageV(solution) - inputV),
                Math.abs(outputVoltageV(solution) - outputV));
    }

    /** La puissance n'est pas une contrainte : la protection thermique s'en charge. */
    @Override
    public Stress stress(Solution solution) {
        double vi = inputVoltageV(solution);
        double vo = outputVoltageV(solution);
        return new Stress(dissipatedW(vi, vo, celsius), passAt(vi, vo, celsius).currentA(),
                Math.max(Math.abs(vi), Math.abs(vi - vo)), 0.0);
    }

    // ---- Évolution : la température de la puce ------------------------------------

    private double finalCelsius() {
        return AMBIENT_C + THERMAL_OHM_C_PER_W * powerW;
    }

    private LinearRegulator with(double newCelsius, double newPowerW) {
        return new LinearRegulator(in, out, common, newCelsius, newPowerW, inputV, outputV);
    }

    @Override
    public LinearRegulator begin() {
        return this;
    }

    @Override
    public LinearRegulator drift(double durationS) {
        double target = finalCelsius();
        double next = target + (celsius - target) * Math.exp(-durationS / THERMAL_TIME_S);
        return next == celsius ? this : with(next, powerW);
    }

    @Override
    public double nextEventS() {
        return Double.POSITIVE_INFINITY;
    }

    @Override
    public double redoS(EvolvingComponent start, double stepS) {
        return stepS;
    }

    /** Le point de fonctionnement est ici celui de la solution, au microvolt près. */
    @Override
    public LinearRegulator finish(EvolvingComponent start, double stepS) {
        return with(celsius, dissipatedW(inputV, outputV, celsius));
    }

    /** Seule une puce qui va vers sa protection thermique empêche la carte de dormir. */
    @Override
    public double change(EvolvingComponent start) {
        double remaining = Math.abs(finalCelsius() - celsius);
        return Math.max(finalCelsius(), celsius) < SAFE_C || remaining < SETTLED_C ? 0.0 : remaining;
    }

    @Override
    public LinearRegulator powered(double heaterV) {
        return this;
    }

    /** @return {température, puissance} */
    @Override
    public List<Double> memory() {
        return List.of(celsius, powerW);
    }

    @Override
    public LinearRegulator withMemory(List<Double> values) {
        if (values.size() != 2) {
            throw new IllegalArgumentException("État de régulateur invalide : " + values);
        }
        return with(values.get(0), values.get(1));
    }
}
