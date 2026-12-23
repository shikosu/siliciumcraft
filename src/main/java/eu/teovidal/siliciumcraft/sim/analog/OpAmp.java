package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Amplificateur opérationnel de type LM358 (une des deux moitiés), en macromodèle. Les tensions sont
 * prises par rapport à V− : p et n les entrées, s l'alimentation, c le nœud de compensation, o la sortie.
 *
 * <pre>
 *   étage d'entrée   I = 15 µA · signe((p − n)/66 mV) · échelon(s − min(p, n) − 1,2 V)       V− → c
 *   compensation     30 pF en parallèle avec 619 MΩ                                         c → V−
 *   butées           c reste entre 0 et s − 1,34 V
 *   sortie, source   min(max(0, c − o)/30 Ω, 30 mA)                                         V+ → o
 *   sortie, puits    min(max(0, o − c)/30 Ω, M(o))                                          o → V−
 *                    M(o) = 100 µA·signe(o/0,17 V) + min(max(0, o − 0,7 V)/30 Ω, 20 mA)
 * </pre>
 *
 * <p>Tout en découle : pente de 15 µA / 30 pF = 0,5 V/µs, produit gain-bande 227 µS / (2π·30 pF) =
 * 1,2 MHz, gain continu 140 000. La sortie descend à quelques millivolts de V− sur une charge reliée à
 * V−, mais ne monte pas à moins de 1,35 V de V+ ; près de V−, elle n'absorbe que 100 µA. Ce sont les deux
 * surprises classiques d'un vrai LM358.
 *
 * <p>Le condensateur de compensation n'est pas compris : c'est un {@link Capacitor} de
 * {@link #COMPENSATION_F} entre {@code comp} et {@code negative}, à placer à côté.
 *
 * <p>Valeurs : TI SLOS068AB, §5.5 (LM358B). Non modélisés : décalage d'entrée, bruit, distorsion de
 * croisement.
 *
 * @param plus     entrée non inverseuse
 * @param minus    entrée inverseuse
 * @param out      sortie
 * @param positive alimentation V+
 * @param negative alimentation V−
 * @param comp     nœud interne de compensation
 * @param at       point de fonctionnement de la linéarisation
 */
public record OpAmp(Node plus, Node minus, Node out, Node positive, Node negative, Node comp, Point at)
        implements NonlinearComponent {

    /** Condensateur de compensation interne, en farads. */
    public static final double COMPENSATION_F = 30.0e-12;

    private static final double GAIN_BANDWIDTH_HZ = 1.2e6;
    private static final double SLEW_V_PER_S = 0.5e6;
    private static final double OPEN_LOOP_GAIN = 1.4e5;
    private static final double INPUT_A = SLEW_V_PER_S * COMPENSATION_F;
    private static final double INPUT_S = 2.0 * Math.PI * GAIN_BANDWIDTH_HZ * COMPENSATION_F;
    /** Écart d'entrée qui sature le premier étage : 66 mV. */
    private static final double INPUT_RANGE_V = INPUT_A / INPUT_S;
    private static final double LEAK_S = INPUT_S / OPEN_LOOP_GAIN;
    /** Marge du mode commun sous V+ : nulle à 1,2 V, entière à 1,5 V. */
    private static final double COMMON_MODE_V = 1.2;
    private static final double COMMON_MODE_WIDTH_V = 0.05;

    /** Impédance différentielle de 10 MΩ et polarisation de 10 nA, qui sort des entrées. */
    private static final double DIFFERENTIAL_S = 1.0e-7;
    private static final double BIAS_A = 10.0e-9;
    /** Une broche plus basse que V− conduit par la diode du substrat. */
    private static final double SUBSTRATE_V = 0.5;
    private static final double SUBSTRATE_WIDTH_V = 0.026;
    private static final double SUBSTRATE_S = 1.0e-2;

    private static final double TOP_MARGIN_V = 1.34;
    private static final double TOP_WIDTH_V = 0.05;
    /** Butées de c : 15 µA les repoussent de 10 mV. */
    private static final double STOP_S = 1.5e-3;
    private static final double STOP_WIDTH_V = 5.0e-3;

    private static final double OUTPUT_S = 1.0 / 30.0;
    private static final double OUTPUT_WIDTH_V = 1.0e-3;
    private static final double SOURCE_A = 30.0e-3;
    private static final double SINK_A = 20.0e-3;
    private static final double SINK_V = 0.7;
    private static final double SINK_WIDTH_V = 0.03;
    private static final double WEAK_SINK_A = 100.0e-6;
    private static final double WEAK_SINK_V = 0.17;

    private static final double QUIESCENT_A = 300.0e-6;
    private static final double QUIESCENT_KNEE_V = 1.0;

    /**
     * Tensions par rapport à V−, en volts.
     *
     * @param p entrée non inverseuse
     * @param n entrée inverseuse
     * @param s alimentation
     * @param c compensation
     * @param o sortie
     */
    public record Point(double p, double n, double s, double c, double o) {

        static final Point ZERO = new Point(0.0, 0.0, 0.0, 0.0, 0.0);

        boolean isFinite() {
            return Double.isFinite(p + n + s + c + o);
        }
    }

    public OpAmp {
        Objects.requireNonNull(plus, "plus");
        Objects.requireNonNull(minus, "minus");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(positive, "positive");
        Objects.requireNonNull(negative, "negative");
        Objects.requireNonNull(comp, "comp");
        if (!at.isFinite()) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + at);
        }
    }

    /** Amplificateur dont le calcul part de 0 V. */
    public OpAmp(Node plus, Node minus, Node out, Node positive, Node negative, Node comp) {
        this(plus, minus, out, positive, negative, comp, Point.ZERO);
    }

    /** Un courant et ses cinq pentes, une par tension de {@link Point}. */
    record Slopes(double currentA, double p, double n, double s, double c, double o) {

        /** @return la valeur en 0 V de la tangente prise au point {@code at} */
        double interceptA(Point at) {
            return currentA - p * at.p - n * at.n - s * at.s - c * at.c - o * at.o;
        }
    }

    /** Étage d'entrée, de V− vers c. */
    static Slopes input(Point at) {
        double x = (at.p - at.n) / INPUT_RANGE_V;
        double roomV = at.s - Math.min(at.p, at.n) - COMMON_MODE_V;
        double room = Smooth.step(roomV, COMMON_MODE_WIDTH_V);
        double perError = INPUT_S * Smooth.signSlope(x) * room;
        double currentA = INPUT_A * Smooth.sign(x) * room;
        double perRoom = currentA * (1.0 - room) / COMMON_MODE_WIDTH_V;
        boolean plusIsLower = at.p < at.n;
        return new Slopes(currentA, perError - (plusIsLower ? perRoom : 0.0),
                -perError - (plusIsLower ? 0.0 : perRoom), perRoom, 0.0, 0.0);
    }

    /** Résistance de fuite et butées, de c vers V−. */
    static Slopes stops(Point at) {
        double topV = Smooth.ramp(at.s - TOP_MARGIN_V, TOP_WIDTH_V);
        double topPerS = Smooth.step(at.s - TOP_MARGIN_V, TOP_WIDTH_V);
        double above = STOP_S * Smooth.step(at.c - topV, STOP_WIDTH_V);
        double below = STOP_S * Smooth.step(-at.c - STOP_WIDTH_V, STOP_WIDTH_V);
        double currentA = LEAK_S * at.c + STOP_S * (Smooth.ramp(at.c - topV, STOP_WIDTH_V)
                - Smooth.ramp(-at.c - STOP_WIDTH_V, STOP_WIDTH_V));
        return new Slopes(currentA, 0.0, 0.0, -above * topPerS, LEAK_S + above + below, 0.0);
    }

    /** Transistor du haut, de V+ vers la sortie. */
    static Slopes source(Point at) {
        double x = at.c - at.o;
        double wantedA = OUTPUT_S * Smooth.ramp(x, OUTPUT_WIDTH_V);
        double slope = OUTPUT_S * Smooth.step(x, OUTPUT_WIDTH_V) * Smooth.minSlope(wantedA, SOURCE_A);
        return new Slopes(Smooth.min(wantedA, SOURCE_A), 0.0, 0.0, 0.0, slope, -slope);
    }

    /** Transistor du bas, de la sortie vers V−. */
    static Slopes sink(Point at) {
        double x = at.o - at.c;
        double wantedA = OUTPUT_S * Smooth.ramp(x, OUTPUT_WIDTH_V);
        double strongA = OUTPUT_S * Smooth.ramp(at.o - SINK_V, SINK_WIDTH_V);
        double aboveV = Math.max(0.0, at.o); // sous V−, plus rien ne tire vers le bas
        double maxA = WEAK_SINK_A * Smooth.sign(aboveV / WEAK_SINK_V) + Smooth.min(strongA, SINK_A);
        double maxPerO = (at.o > 0.0 ? WEAK_SINK_A / WEAK_SINK_V * Smooth.signSlope(aboveV / WEAK_SINK_V) : 0.0)
                + Smooth.minSlope(strongA, SINK_A) * OUTPUT_S * Smooth.step(at.o - SINK_V, SINK_WIDTH_V);
        double slope = OUTPUT_S * Smooth.step(x, OUTPUT_WIDTH_V) * Smooth.minSlope(wantedA, maxA);
        return new Slopes(Smooth.min(wantedA, maxA), 0.0, 0.0, 0.0, -slope,
                slope + Smooth.minSlope(maxA, wantedA) * maxPerO);
    }

    /** Courant propre du circuit, de V+ vers V−. */
    static Slopes quiescent(Point at) {
        double x = at.s / QUIESCENT_KNEE_V;
        return new Slopes(QUIESCENT_A * Smooth.sign(x), 0.0, 0.0,
                QUIESCENT_A / QUIESCENT_KNEE_V * Smooth.signSlope(x), 0.0, 0.0);
    }

    /** Diode du substrat d'une broche à la tension {@code v}, de V− vers la broche. */
    private static double substrateA(double v) {
        return SUBSTRATE_S * Smooth.ramp(-SUBSTRATE_V - v, SUBSTRATE_WIDTH_V);
    }

    @Override
    public void stamp(MnaSystem system) {
        stamp(system, negative, comp, input(at));
        stamp(system, comp, negative, stops(at));
        stamp(system, positive, out, source(at));
        stamp(system, out, negative, sink(at));
        stamp(system, positive, negative, quiescent(at));
        // Pas de G_min sur le nœud de compensation : elle doublerait presque sa fuite, donc réduirait le gain.
        system.stampConductance(comp, negative, 0.0);
        system.stampConductance(out, negative, Junction.GMIN_S);
        system.stampConductance(plus, minus, DIFFERENTIAL_S);
        stampSubstrate(system, plus, at.p);
        stampSubstrate(system, minus, at.n);
        stampSubstrate(system, positive, at.s); // alimentation branchée à l'envers
        system.stampCurrentSource(negative, plus, BIAS_A);
        system.stampCurrentSource(negative, minus, BIAS_A);
    }

    private void stamp(MnaSystem system, Node from, Node to, Slopes slopes) {
        system.stampTransconductance(from, to, plus, negative, slopes.p);
        system.stampTransconductance(from, to, minus, negative, slopes.n);
        system.stampTransconductance(from, to, positive, negative, slopes.s);
        system.stampTransconductance(from, to, comp, negative, slopes.c);
        system.stampTransconductance(from, to, out, negative, slopes.o);
        system.stampCurrentSource(from, to, slopes.interceptA(at));
    }

    private void stampSubstrate(MnaSystem system, Node pin, double v) {
        double siemens = SUBSTRATE_S * Smooth.step(-SUBSTRATE_V - v, SUBSTRATE_WIDTH_V);
        system.stampConductance(pin, negative, siemens + Junction.GMIN_S);
        system.stampCurrentSource(negative, pin, substrateA(v) + siemens * v);
    }

    private Point pointOf(Solution solution) {
        double reference = solution.voltage(negative);
        return new Point(solution.voltage(plus) - reference, solution.voltage(minus) - reference,
                solution.voltage(positive) - reference, solution.voltage(comp) - reference,
                solution.voltage(out) - reference);
    }

    /** Les deux écarts qui commandent un étage saturable, p − n et c − o, ont leur propre limite. */
    @Override
    public OpAmp linearize(Solution solution) {
        Point to = pointOf(solution);
        double p = Smooth.limitVoltageV(at.p, to.p);
        double c = Smooth.limitVoltageV(at.c, to.c);
        return new OpAmp(plus, minus, out, positive, negative, comp, new Point(p,
                p - Smooth.limitErrorV(at.p - at.n, to.p - to.n), Smooth.limitVoltageV(at.s, to.s), c,
                c - Smooth.limitErrorV(at.c - at.o, to.c - to.o)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        Point to = pointOf(solution);
        return Math.max(Math.max(Math.max(Math.abs(to.p - at.p), Math.abs(to.n - at.n)),
                Math.max(Math.abs(to.s - at.s), Math.abs(to.c - at.c))), Math.abs(to.o - at.o));
    }

    /** La tension est celle de l'alimentation ; la commande, la plus grande tension vue par une entrée. */
    @Override
    public Stress stress(Solution solution) {
        Point v = pointOf(solution);
        double sourceA = source(v).currentA();
        double sinkA = sink(v).currentA();
        double powerW = v.s * quiescent(v).currentA() + (v.s - v.o) * sourceA + v.o * sinkA
                - v.p * substrateA(v.p) - v.n * substrateA(v.n) - v.s * substrateA(v.s);
        double substrateA = Math.max(substrateA(v.s), Math.max(substrateA(v.p), substrateA(v.n)));
        return new Stress(powerW, Math.max(substrateA, Math.max(sourceA, sinkA)),
                Math.abs(v.s), Math.max(Math.abs(v.p - v.n), Math.max(Math.abs(v.p), Math.abs(v.n))));
    }
}
