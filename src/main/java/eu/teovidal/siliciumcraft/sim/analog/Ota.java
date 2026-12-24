package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Amplificateur à transconductance (OTA), un des deux d'un LM13700 (TI SNOSBW2F, rév. F). Sa sortie est un
 * <b>courant</b>, et son gain se règle par un autre courant, I_ABC, que le joueur fixe avec une résistance :
 *
 * <pre>
 *   I_out = I_ABC · tanh((v+ − v−) / (2·V_T))        g_m = I_ABC / (2·V_T)
 * </pre>
 *
 * <p>Le modèle suit le schéma interne (fig. 16, p. 9). Tensions prises par rapport à V− : p et n les entrées,
 * b la commande, o la sortie, s l'alimentation.
 *
 * <pre>
 *   commande         I_ABC = 2,2 fA · (exp(b / 55,4 mV) − 1)              b → V−     deux jonctions, 1,2 V à 10 µA
 *   paire d'entrée   I_p = I · a     I_n = I · (1 − a)                    a = 1 / (1 + e^(−(p − n)/V_T))
 *                    I = I_ABC · échelon(h − 1,65 V) · échelon(s − 1 V − h)     h = la plus haute des entrées
 *   miroir du haut   I_p · tanh((s − o − 0,8 V)/w) · (1 + (s/2 − o)/V_A)  V+ → o
 *   miroir du bas    I_n · tanh((o − 0,6 V)/w) · (1 + (o − s/2)/V_A)      o → V−
 *   alimentation     I + I_n + 0,3 mA                                     V+ → V−
 *   bases            I_p / 125 et I_n / 125                               p → V− et n → V−
 * </pre>
 *
 * <p>I_p − I_n donne la tangente hyperbolique. Près d'un rail, le miroir de ce côté se sature et la sortie
 * s'arrête ; tirée plus loin, elle alimente elle-même ce miroir et le courant change de sens.
 *
 * <p>Le composant n'a ni les diodes de linéarisation ni les suiveurs Darlington du boîtier : un pont diviseur
 * qui garde l'entrée sous 20 mV et un AOP en suiveur les remplacent. Non modélisés non plus : décalage d'entrée,
 * bruit, inversion de phase quand une entrée approche trop V+.
 *
 * @param plus     entrée non inverseuse
 * @param minus    entrée inverseuse
 * @param bias     commande I_ABC : le courant y entre
 * @param out      sortie en courant
 * @param positive alimentation V+
 * @param negative alimentation V−
 * @param at       point de fonctionnement de la linéarisation
 */
public record Ota(Node plus, Node minus, Node bias, Node out, Node positive, Node negative, Point at)
        implements NonlinearComponent {

    /**
     * Capacité de sortie, en farads (fig. 11, p. 7). Elle n'est pas comprise dans le composant : c'est un
     * {@link Capacitor} entre {@code out} et {@code negative}, à placer à côté. Sans elle, un OTA rebouclé en bascule
     * changerait d'état en un temps nul, et Newton n'aurait aucun chemin entre les deux.
     */
    public static final double OUTPUT_F = 5.0e-12;

    /**
     * Entrée de commande, lue sur la figure 10 (p. 7, 25 °C) : 0,98 V à 0,1 µA, 1,23 V à 10 µA, 1,49 V à 1 mA,
     * soit 127 mV par décade pour les deux jonctions en série.
     */
    static final Junction BIAS = new Junction(2.2e-15, 55.4e-3);
    /**
     * Au-delà de 10 mA, cinq fois la limite, l'exponentielle est prolongée par sa tangente (5,5 Ω). Une commande
     * reliée sans résistance à un rail donne alors 2 A au lieu d'un nombre sans signification (choix de calcul).
     */
    private static final double BIAS_KNEE_A = 10.0e-3;
    private static final double BIAS_KNEE_V = BIAS.slopeV() * Math.log1p(BIAS_KNEE_A / BIAS.saturationCurrentA());

    /** Mode commun, fig. 5 (p. 6) : de −13,35 V à +14 V sous ±15 V. */
    private static final double INPUT_BOTTOM_V = 1.65;
    private static final double INPUT_TOP_V = 1.0;
    private static final double COMMON_MODE_WIDTH_V = 0.05;

    /** Sortie à vide, §6.4 (p. 5) : +14,2 V et −14,4 V sous ±15 V. */
    private static final double OUTPUT_TOP_V = 0.8;
    private static final double OUTPUT_BOTTOM_V = 0.6;
    /** w, douceur de l'arrêt de la sortie, en volts (choix de jeu). */
    private static final double OUTPUT_WIDTH_V = 0.1;
    /** V_A : la figure 12 (p. 7) donne une résistance de sortie de 1,6 kV / I_ABC, soit 1,6 MΩ à 1 mA. */
    private static final double EARLY_V = 1.6e3;

    /** Gain en courant de la paire : 26 kΩ entre les entrées à 500 µA (§6.4, p. 5) valent 4·β·V_T / I_ABC. */
    private static final double INPUT_GAIN = 125.0;

    /**
     * §6.4 (p. 5) : 2,6 mA pour les deux amplificateurs à 500 µA, donc 1,3 mA chacun. Le schéma interne en
     * explique 2·I_ABC ; le reste est supposé fixe.
     */
    private static final double QUIESCENT_A = 0.3e-3;
    private static final double QUIESCENT_KNEE_V = 1.0;

    /** Une broche plus basse que V− conduit par la diode du substrat, comme dans {@link OpAmp}. */
    private static final double SUBSTRATE_V = 0.5;
    private static final double SUBSTRATE_WIDTH_V = 0.026;
    private static final double SUBSTRATE_S = 1.0e-2;
    /** Fuite de chaque broche : 12 pA sous 12 V (fiche, fig. 7, p. 7 : 20 pA). */
    private static final double LEAK_S = 1.0e-12;

    /**
     * Tensions par rapport à V−, en volts.
     *
     * @param p entrée non inverseuse
     * @param n entrée inverseuse
     * @param b commande
     * @param o sortie
     * @param s alimentation
     */
    public record Point(double p, double n, double b, double o, double s) {

        static final Point ZERO = new Point(0.0, 0.0, 0.0, 0.0, 0.0);

        boolean isFinite() {
            return Double.isFinite(p + n + b + o + s);
        }
    }

    public Ota {
        Objects.requireNonNull(plus, "plus");
        Objects.requireNonNull(minus, "minus");
        Objects.requireNonNull(bias, "bias");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(positive, "positive");
        Objects.requireNonNull(negative, "negative");
        if (!at.isFinite()) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + at);
        }
    }

    /** Amplificateur dont le calcul part de 0 V. */
    public Ota(Node plus, Node minus, Node bias, Node out, Node positive, Node negative) {
        this(plus, minus, bias, out, positive, negative, Point.ZERO);
    }

    /** Un courant et ses cinq pentes, une par tension de {@link Point}. */
    record Slopes(double currentA, double p, double n, double b, double o, double s) {

        Slopes plus(Slopes other) {
            return new Slopes(currentA + other.currentA, p + other.p, n + other.n, b + other.b, o + other.o,
                    s + other.s);
        }

        /** Produit par un facteur sans unité qui ne dépend que de la sortie et de l'alimentation. */
        Slopes times(double factor, double perO, double perS) {
            return new Slopes(currentA * factor, p * factor, n * factor, b * factor,
                    o * factor + currentA * perO, s * factor + currentA * perS);
        }

        /** @return la valeur en 0 V de la tangente prise au point {@code at} */
        double interceptA(Point at) {
            return currentA - p * at.p - n * at.n - b * at.b - o * at.o - s * at.s;
        }
    }

    /** Les courants du circuit, un par branche. */
    record Branches(Slopes control, Slopes plusBase, Slopes minusBase, Slopes source, Slopes sink, Slopes supply) {
    }

    static Branches branches(Point at) {
        boolean linear = at.b > BIAS_KNEE_V;
        double exponentV = linear ? BIAS_KNEE_V : at.b;
        double biasS = BIAS.conductanceS(exponentV) - Junction.GMIN_S;
        double biasA = BIAS.currentA(exponentV) - Junction.GMIN_S * exponentV + biasS * (at.b - exponentV);

        // Part de l'entrée + ; ln(e^p + e^n), adouci sur V_T, est aussi ce que voit l'émetteur commun.
        double share = Smooth.step(at.p - at.n, Junction.THERMAL_VOLTAGE_V);
        double higherV = at.n + Smooth.ramp(at.p - at.n, Junction.THERMAL_VOLTAGE_V);
        double bottom = Smooth.step(higherV - INPUT_BOTTOM_V, COMMON_MODE_WIDTH_V);
        double top = Smooth.step(at.s - INPUT_TOP_V - higherV, COMMON_MODE_WIDTH_V);
        double tailA = biasA * bottom * top;
        double perHigher = tailA * (top - bottom) / COMMON_MODE_WIDTH_V;
        Slopes tail = new Slopes(tailA, perHigher * share, perHigher * (1.0 - share), biasS * bottom * top, 0.0,
                tailA * (1.0 - top) / COMMON_MODE_WIDTH_V);
        double steer = tailA * share * (1.0 - share) / Junction.THERMAL_VOLTAGE_V;
        Slopes plusPart = new Slopes(tailA * share, tail.p * share + steer, tail.n * share - steer,
                tail.b * share, 0.0, tail.s * share);
        Slopes minusPart = new Slopes(tailA * (1.0 - share), tail.p * (1.0 - share) - steer,
                tail.n * (1.0 - share) + steer, tail.b * (1.0 - share), 0.0, tail.s * (1.0 - share));

        double high = Math.tanh((at.s - at.o - OUTPUT_TOP_V) / OUTPUT_WIDTH_V);
        double highSlope = (1.0 - high * high) / OUTPUT_WIDTH_V;
        double low = Math.tanh((at.o - OUTPUT_BOTTOM_V) / OUTPUT_WIDTH_V);
        double lowSlope = (1.0 - low * low) / OUTPUT_WIDTH_V;
        double early = (at.s / 2.0 - at.o) / EARLY_V;
        Slopes source = plusPart.times(high * (1.0 + early), -highSlope * (1.0 + early) - high / EARLY_V,
                highSlope * (1.0 + early) + high / (2.0 * EARLY_V));
        Slopes sink = minusPart.times(low * (1.0 - early), lowSlope * (1.0 - early) + low / EARLY_V,
                -low / (2.0 * EARLY_V));

        double x = at.s / QUIESCENT_KNEE_V;
        Slopes quiescent = new Slopes(QUIESCENT_A * Smooth.sign(x), 0.0, 0.0, 0.0, 0.0,
                QUIESCENT_A / QUIESCENT_KNEE_V * Smooth.signSlope(x));
        return new Branches(new Slopes(biasA, 0.0, 0.0, biasS, 0.0, 0.0),
                plusPart.times(1.0 / INPUT_GAIN, 0.0, 0.0), minusPart.times(1.0 / INPUT_GAIN, 0.0, 0.0), source, sink,
                quiescent.plus(tail).plus(minusPart));
    }

    /** Diode du substrat d'une broche à la tension {@code v}, de V− vers la broche. */
    private static double substrateA(double v) {
        return SUBSTRATE_S * Smooth.ramp(-SUBSTRATE_V - v, SUBSTRATE_WIDTH_V);
    }

    @Override
    public void stamp(MnaSystem system) {
        Branches branches = branches(at);
        stamp(system, bias, negative, branches.control);
        stamp(system, plus, negative, branches.plusBase);
        stamp(system, minus, negative, branches.minusBase);
        stamp(system, positive, out, branches.source);
        stamp(system, out, negative, branches.sink);
        stamp(system, positive, negative, branches.supply);
        stampSubstrate(system, plus, at.p);
        stampSubstrate(system, minus, at.n);
        stampSubstrate(system, bias, at.b);
        stampSubstrate(system, out, at.o);
        stampSubstrate(system, positive, at.s);
    }

    private void stamp(MnaSystem system, Node from, Node to, Slopes slopes) {
        system.stampTransconductance(from, to, plus, negative, slopes.p);
        system.stampTransconductance(from, to, minus, negative, slopes.n);
        system.stampTransconductance(from, to, bias, negative, slopes.b);
        system.stampTransconductance(from, to, out, negative, slopes.o);
        system.stampTransconductance(from, to, positive, negative, slopes.s);
        system.stampCurrentSource(from, to, slopes.interceptA(at));
    }

    private void stampSubstrate(MnaSystem system, Node pin, double v) {
        double siemens = SUBSTRATE_S * Smooth.step(-SUBSTRATE_V - v, SUBSTRATE_WIDTH_V);
        system.stampConductance(pin, negative, siemens + LEAK_S);
        system.stampCurrentSource(negative, pin, substrateA(v) + siemens * v);
    }

    private Point pointOf(Solution solution) {
        double reference = solution.voltage(negative);
        return new Point(solution.voltage(plus) - reference, solution.voltage(minus) - reference,
                solution.voltage(bias) - reference, solution.voltage(out) - reference,
                solution.voltage(positive) - reference);
    }

    /** L'écart d'entrée et la distance de la sortie à chacun de ses deux arrêts commandent un étage saturable. */
    @Override
    public Ota linearize(Solution solution) {
        Point to = pointOf(solution);
        double p = Smooth.limitVoltageV(at.p, to.p);
        double n = p - Smooth.limitErrorV(at.p - at.n, to.p - to.n);
        double s = Smooth.limitVoltageV(at.s, to.s);
        double o = Smooth.limitVoltageV(at.o, to.o);
        o = OUTPUT_BOTTOM_V + Smooth.limitErrorV(at.o - OUTPUT_BOTTOM_V, o - OUTPUT_BOTTOM_V);
        o = s - OUTPUT_TOP_V - Smooth.limitErrorV(at.s - OUTPUT_TOP_V - at.o, s - OUTPUT_TOP_V - o);
        // Au-delà du coude, la commande est une droite : plus rien à limiter.
        double b = at.b >= BIAS_KNEE_V ? to.b : BIAS.limitRiseV(at.b, to.b);
        return new Ota(plus, minus, bias, out, positive, negative, new Point(p, n, b, o, s));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        Point to = pointOf(solution);
        return Math.max(Math.max(Math.max(Math.abs(to.p - at.p), Math.abs(to.n - at.n)),
                Math.max(Math.abs(to.b - at.b), Math.abs(to.o - at.o))), Math.abs(to.s - at.s));
    }

    /**
     * Le courant surveillé est I_ABC, ou celui d'une broche tirée sous V−. La tension de commande est l'écart
     * entre les deux entrées, que la fiche limite.
     */
    @Override
    public Stress stress(Solution solution) {
        Point v = pointOf(solution);
        Branches branches = branches(v);
        double powerW = v.b * branches.control.currentA + v.p * branches.plusBase.currentA
                + v.n * branches.minusBase.currentA + (v.s - v.o) * branches.source.currentA
                + v.o * branches.sink.currentA + v.s * branches.supply.currentA;
        double currentA = branches.control.currentA;
        for (double pin : new double[] {v.p, v.n, v.b, v.o, v.s}) {
            powerW -= pin * substrateA(pin);
            currentA = Math.max(currentA, substrateA(pin));
        }
        return new Stress(powerW, currentA, Math.abs(v.s), Math.abs(v.p - v.n));
    }
}
