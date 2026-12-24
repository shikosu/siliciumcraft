package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Amplificateur opérationnel, en macromodèle. Les tensions sont prises par rapport à V− : p et n les
 * entrées, s l'alimentation, c le nœud de compensation, o la sortie. Les valeurs ci-dessous sont celles du
 * LM358 ; {@link OpAmpModel} porte celles de chaque type.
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
 * <p>Un type prévu pour une alimentation symétrique ({@link OpAmpModel#TL072}) a deux différences : son
 * étage d'entrée s'éteint aussi quand ses deux entrées sont près de V−, et sa sortie s'arrête avant V− comme avant V+.
 *
 * <p>Non modélisés : décalage d'entrée, bruit, distorsion de croisement, inversion de phase d'un vieux
 * TL072 dont une entrée s'approche trop de V−, diodes des entrées vers V+.
 *
 * @param plus     entrée non inverseuse
 * @param minus    entrée inverseuse
 * @param out      sortie
 * @param positive alimentation V+
 * @param negative alimentation V−
 * @param comp     nœud interne de compensation
 * @param model    valeurs de la fiche technique
 * @param at       point de fonctionnement de la linéarisation
 */
public record OpAmp(Node plus, Node minus, Node out, Node positive, Node negative, Node comp, OpAmpModel model,
                    Point at) implements NonlinearComponent {

    /** Condensateur de compensation interne, en farads. */
    public static final double COMPENSATION_F = 30.0e-12;

    /** Arrondi des limites du mode commun, en volts. */
    private static final double COMMON_MODE_WIDTH_V = 0.05;

    /** Une broche plus basse que V− conduit par la diode du substrat. */
    private static final double SUBSTRATE_V = 0.5;
    private static final double SUBSTRATE_WIDTH_V = 0.026;
    private static final double SUBSTRATE_S = 1.0e-2;

    private static final double TOP_WIDTH_V = 0.05;
    /** Dépassement des butées de c quand tout le courant du premier étage pousse dessus, en volts. */
    private static final double STOP_OVERRUN_V = 1.0e-2;
    private static final double STOP_WIDTH_V = 5.0e-3;
    /** Alimentation qui établit la moitié de la butée basse : elle s'efface sur un boîtier éteint, en volts. */
    private static final double BOTTOM_KNEE_V = 3.0;

    private static final double OUTPUT_WIDTH_V = 1.0e-3;
    private static final double SINK_V = 0.7;
    private static final double SINK_WIDTH_V = 0.03;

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
        Objects.requireNonNull(model, "model");
        if (!at.isFinite()) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + at);
        }
    }

    /** Amplificateur dont le calcul part de 0 V. */
    public OpAmp(Node plus, Node minus, Node out, Node positive, Node negative, Node comp, OpAmpModel model) {
        this(plus, minus, out, positive, negative, comp, model, Point.ZERO);
    }

    /** Amplificateur de type LM358 dont le calcul part de 0 V. */
    public OpAmp(Node plus, Node minus, Node out, Node positive, Node negative, Node comp) {
        this(plus, minus, out, positive, negative, comp, OpAmpModel.LM358);
    }

    /** Un courant et ses cinq pentes, une par tension de {@link Point}. */
    record Slopes(double currentA, double p, double n, double s, double c, double o) {

        /** @return la valeur en 0 V de la tangente prise au point {@code at} */
        double interceptA(Point at) {
            return currentA - p * at.p - n * at.n - s * at.s - c * at.c - o * at.o;
        }
    }

    /** Étage d'entrée, de V− vers c. */
    Slopes input(Point at) {
        double inputA = model.inputA();
        double inputS = model.inputS();
        double x = (at.p - at.n) * inputS / inputA;
        // Une entrée dans la plage suffit : l'autre bloque ou sature son transistor, dans le bon sens. C'est ce
        // qui fait démarrer un suiveur, dont l'entrée − part de V− avec la sortie.
        double lowerV = Math.min(at.p, at.n);
        double higherV = Math.max(at.p, at.n);
        double top = Smooth.step(at.s - lowerV - model.inputTopV(), COMMON_MODE_WIDTH_V);
        double bottom = Smooth.step(higherV - model.inputBottomV(), COMMON_MODE_WIDTH_V);
        double perError = inputS * Smooth.signSlope(x) * top * bottom;
        double currentA = inputA * Smooth.sign(x) * top * bottom;
        double perSupply = currentA * (1.0 - top) / COMMON_MODE_WIDTH_V;
        double perLower = -perSupply;
        double perHigher = currentA * (1.0 - bottom) / COMMON_MODE_WIDTH_V;
        boolean plusIsLower = at.p < at.n;
        return new Slopes(currentA, perError + (plusIsLower ? perLower : perHigher),
                -perError + (plusIsLower ? perHigher : perLower), perSupply, 0.0, 0.0);
    }

    /** Résistance de fuite et butées, de c vers V−. */
    Slopes stops(Point at) {
        double leakS = model.inputS() / model.openLoopGain();
        double topV = Smooth.ramp(at.s - model.outputTopV(), TOP_WIDTH_V);
        double topPerS = Smooth.step(at.s - model.outputTopV(), TOP_WIDTH_V);
        double supplyV = Math.max(0.0, at.s);
        double spread = supplyV * supplyV + BOTTOM_KNEE_V * BOTTOM_KNEE_V;
        double bottomV = model.outputBottomV() * supplyV * supplyV / spread;
        double bottomPerS = model.outputBottomV() * 2.0 * supplyV * BOTTOM_KNEE_V * BOTTOM_KNEE_V
                / (spread * spread);
        double stopS = model.inputA() / STOP_OVERRUN_V;
        double above = stopS * Smooth.step(at.c - topV, STOP_WIDTH_V);
        double below = stopS * Smooth.step(bottomV - at.c - STOP_WIDTH_V, STOP_WIDTH_V);
        double currentA = leakS * at.c + stopS * (Smooth.ramp(at.c - topV, STOP_WIDTH_V)
                - Smooth.ramp(bottomV - at.c - STOP_WIDTH_V, STOP_WIDTH_V));
        return new Slopes(currentA, 0.0, 0.0, -above * topPerS - below * bottomPerS, leakS + above + below, 0.0);
    }

    /** Transistor du haut, de V+ vers la sortie. */
    Slopes source(Point at) {
        double outputS = 1.0 / model.outputOhm();
        double x = at.c - at.o;
        double wantedA = outputS * Smooth.ramp(x, OUTPUT_WIDTH_V);
        double slope = outputS * Smooth.step(x, OUTPUT_WIDTH_V) * Smooth.minSlope(wantedA, model.sourceA());
        return new Slopes(Smooth.min(wantedA, model.sourceA()), 0.0, 0.0, 0.0, slope, -slope);
    }

    /** Transistor du bas, de la sortie vers V−. */
    Slopes sink(Point at) {
        double outputS = 1.0 / model.outputOhm();
        double x = at.o - at.c;
        double wantedA = outputS * Smooth.ramp(x, OUTPUT_WIDTH_V);
        double strongA = outputS * Smooth.ramp(at.o - SINK_V, SINK_WIDTH_V);
        double aboveV = Math.max(0.0, at.o); // sous V−, plus rien ne tire vers le bas
        double near = aboveV / model.nearSinkV();
        double maxA = model.nearSinkA() * Smooth.sign(near) + Smooth.min(strongA, model.sinkA());
        double maxPerO = (at.o > 0.0 ? model.nearSinkA() / model.nearSinkV() * Smooth.signSlope(near) : 0.0)
                + Smooth.minSlope(strongA, model.sinkA()) * outputS * Smooth.step(at.o - SINK_V, SINK_WIDTH_V);
        double slope = outputS * Smooth.step(x, OUTPUT_WIDTH_V) * Smooth.minSlope(wantedA, maxA);
        return new Slopes(Smooth.min(wantedA, maxA), 0.0, 0.0, 0.0, -slope,
                slope + Smooth.minSlope(maxA, wantedA) * maxPerO);
    }

    /** Courant propre du circuit, de V+ vers V−. */
    Slopes quiescent(Point at) {
        double x = at.s / QUIESCENT_KNEE_V;
        return new Slopes(model.quiescentA() * Smooth.sign(x), 0.0, 0.0,
                model.quiescentA() / QUIESCENT_KNEE_V * Smooth.signSlope(x), 0.0, 0.0);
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
        system.stampConductance(plus, minus, model.differentialS());
        stampSubstrate(system, plus, at.p, model.pinLeakS());
        stampSubstrate(system, minus, at.n, model.pinLeakS());
        stampSubstrate(system, positive, at.s, Junction.GMIN_S); // alimentation branchée à l'envers
        system.stampCurrentSource(negative, plus, model.biasA());
        system.stampCurrentSource(negative, minus, model.biasA());
    }

    private void stamp(MnaSystem system, Node from, Node to, Slopes slopes) {
        system.stampTransconductance(from, to, plus, negative, slopes.p);
        system.stampTransconductance(from, to, minus, negative, slopes.n);
        system.stampTransconductance(from, to, positive, negative, slopes.s);
        system.stampTransconductance(from, to, comp, negative, slopes.c);
        system.stampTransconductance(from, to, out, negative, slopes.o);
        system.stampCurrentSource(from, to, slopes.interceptA(at));
    }

    private void stampSubstrate(MnaSystem system, Node pin, double v, double leakS) {
        double siemens = SUBSTRATE_S * Smooth.step(-SUBSTRATE_V - v, SUBSTRATE_WIDTH_V);
        system.stampConductance(pin, negative, siemens + leakS);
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
        return new OpAmp(plus, minus, out, positive, negative, comp, model, new Point(p,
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
