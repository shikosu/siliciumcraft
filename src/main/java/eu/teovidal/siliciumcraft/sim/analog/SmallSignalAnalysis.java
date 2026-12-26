package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.DoubleStream;

/**
 * Analyse en petits signaux, le « .ac » de SPICE : une source d'essai de 1 V ou 1 A est ajoutée à une source du
 * circuit, toutes les autres sont figées, et on résout {@code (G + Y(ω))·x = b} à chaque fréquence (voir
 * {@code docs/04} §10).
 *
 * <p>L'essai vaut 1, mais le circuit est remplacé par sa tangente au point de repos : tout se passe comme si l'essai
 * était infiniment petit. Un écrêtage, ou la pente maximale d'un AOP, n'apparaît donc jamais ici.
 *
 * <p>Un objet sert pour un circuit et une source ; il n'est pas prévu pour plusieurs fils à la fois.
 */
public final class SmallSignalAnalysis {

    /** Une phase qui tourne de plus que ceci entre deux points fait ajouter un point entre eux, en degrés. */
    private static final double SMOOTH_TURN_DEG = 20.0;
    /** Coupures successives d'un même intervalle : assez pour suivre une résonance de facteur de qualité 100 000. */
    private static final int MAX_DEPTH = 20;
    /** Plafond de points ajoutés à la grille. */
    private static final int MAX_ADDED_POINTS = 1_000;
    /** Une résonance plus molle que ce facteur de qualité n'a pas besoin de son propre point. */
    private static final double SHARP_QUALITY = 2.0;
    /** Deux fréquences plus proches que cette fraction (sans unité) n'en font qu'une. */
    private static final double SAME_FREQUENCY = 1.0e-9;
    /** Sous cette fraction de la plus grande grandeur du circuit, une sortie n'est faite que d'arrondis. */
    private static final double NOISE_REL = 1.0e-14;

    /** Itérations d'une recherche de fréquence : l'intervalle y est divisé par 2 (ou 1,6) à chaque fois. */
    private static final int SEARCH_ITERATIONS = 40;
    /** Largeur sur laquelle une pente est mesurée, en décades. */
    private static final double SLOPE_DECADES = 0.01;
    /** Deux gains plus proches que ceci sont égaux, en décibels : un plateau commence à sa première fréquence. */
    private static final double SAME_GAIN_DB = 1.0e-6;
    /**
     * Un gain qui penche moins que ceci a atteint son plateau, en décibels par décade. Pour un premier ordre, la coupure
     * comptée depuis cet endroit est alors juste à 0,1 % près.
     */
    private static final double PLATEAU_DB_PER_DEC = 0.02;
    /** Pas de la recherche d'un plateau au-delà de la plage, en décades. */
    private static final double SEARCH_DECADES = 0.25;
    /** Un gain ne franchit 0 dB que s'il est d'abord monté plus haut que ceci, en décibels : 1, arrondi, n'y suffit pas. */
    private static final double ABOVE_UNITY_DB = 0.1;
    /** Perte à la coupure, en décibels : la moitié de la puissance. */
    private static final double CUTOFF_DB = 10.0 * Math.log10(2.0);

    private final OperatingPoint rest;
    private final MnaSystem frozen;
    private final AcSystem system;
    private final Runnable beforeSolve;
    /** Solution à {@link #solvedHz} : parties réelle et imaginaire, dans l'ordre de {@link MnaSystem}. */
    private final double[] xRe;
    private final double[] xIm;
    private double solvedHz = Double.NaN;
    private final Probe source;

    /**
     * @param rest        point de repos du circuit
     * @param sourceIndex indice de la source à faire varier : {@link VoltageSource} (1 V) ou {@link CurrentSource} (1 A)
     */
    public SmallSignalAnalysis(OperatingPoint rest, int sourceIndex) {
        this(rest, sourceIndex, MnaSolver.UNWATCHED);
    }

    /**
     * @param beforeSolve appelé avant chaque fréquence ; s'il lève une exception, le calcul est abandonné
     * @throws IllegalArgumentException si le composant désigné n'est pas une source
     */
    public SmallSignalAnalysis(OperatingPoint rest, int sourceIndex, Runnable beforeSolve) {
        this.rest = rest;
        this.beforeSolve = beforeSolve;
        List<Component> components = rest.components();
        Component excited = sourceIndex >= 0 && sourceIndex < components.size() ? components.get(sourceIndex) : null;
        this.source = switch (excited) {
            case VoltageSource voltage -> new Probe.Voltage(voltage.plus(), voltage.minus());
            case CurrentSource current -> null; // sa valeur, 1 A, est la référence
            case null, default -> throw new IllegalArgumentException("Pas de source à l'indice " + sourceIndex);
        };

        this.frozen = new MnaSystem(rest.nodeCount(), SteadyCircuit.sourcesOf(components),
                MnaSolver.DC_TIME_STEP_S, 0.0);
        for (Component component : components) {
            if (!(component instanceof ReactiveComponent || component instanceof VoltageSource)) {
                component.stamp(frozen);
            }
        }
        frozen.clearSources(); // les tangentes restent dans G, leurs ordonnées à l'origine disparaissent
        for (int i = 0; i < components.size(); i++) {
            double trial = i == sourceIndex ? 1.0 : 0.0;
            if (components.get(i) instanceof VoltageSource voltage) {
                frozen.stampVoltageSource(voltage.plus(), voltage.minus(), trial);
            } else if (components.get(i) instanceof CurrentSource current) {
                frozen.stampCurrentSource(current.from(), current.to(), trial);
            }
        }
        this.system = new AcSystem(frozen);
        this.xRe = new double[frozen.rhs().length];
        this.xIm = new double[frozen.rhs().length];
    }

    // ---- Une fréquence -------------------------------------------------------------------

    private void solveAt(double hertz) {
        if (hertz == solvedHz) {
            return;
        }
        beforeSolve.run();
        solvedHz = Double.NaN;
        system.begin(2.0 * Math.PI * hertz);
        for (Component component : rest.components()) {
            if (component instanceof ReactiveComponent reactive) {
                reactive.stampAc(system);
            }
        }
        system.factor().solve(frozen.rhs(), xRe, xIm);
        solvedHz = hertz;
    }

    /** @return ce que lit la sonde à la fréquence résolue ; exactement 0 si ce ne sont que des arrondis */
    private Complex read(Probe probe) {
        Complex value = switch (probe) {
            case Probe.Voltage voltage -> voltage(voltage.plus()).minus(voltage(voltage.minus()));
            case Probe.Current current -> {
                current.source(rest.components()); // vérifie l'indice
                int order = (int) rest.components().subList(0, current.sourceIndex()).stream()
                        .filter(VoltageSource.class::isInstance).count();
                yield new Complex(frozen.sourceCurrent(xRe, order), frozen.sourceCurrent(xIm, order));
            }
        };
        int nodes = rest.nodeCount() - 1;
        boolean isVoltage = probe instanceof Probe.Voltage;
        double largest = 0.0;
        for (int i = isVoltage ? 0 : nodes; i < (isVoltage ? nodes : xRe.length); i++) {
            largest = Math.max(largest, Math.abs(xRe[i]) + Math.abs(xIm[i]));
        }
        return value.magnitude() <= NOISE_REL * largest ? Complex.ZERO : value;
    }

    private Complex voltage(Node node) {
        return new Complex(frozen.nodeVoltage(xRe, node), frozen.nodeVoltage(xIm, node));
    }

    /**
     * @param hertz     fréquence, en hertz
     * @param output    grandeur mesurée
     * @param reference grandeur à laquelle on la compare, ou {@code null} pour la source d'essai. Deux sondes placées
     *                  de part et d'autre d'une source en série dans une boucle donnent le gain de cette boucle,
     *                  sans l'ouvrir
     * @return leur rapport : V/V, A/V, V/A ou A/A ; ses composantes sont NaN si la référence est nulle
     */
    public Complex transfer(double hertz, Probe output, Probe reference) {
        if (!(hertz > 0.0) || Double.isInfinite(hertz)) {
            throw new IllegalArgumentException("Fréquence invalide (finie et > 0 requise) : " + hertz + " Hz");
        }
        solveAt(hertz);
        Complex value = read(output);
        if (reference == null || reference.equals(source)) {
            return value;
        }
        Complex over = read(reference);
        return over.magnitude() == 0.0 ? new Complex(Double.NaN, Double.NaN) : value.dividedBy(over);
    }

    // ---- Balayage ------------------------------------------------------------------------

    /** Un point du diagramme. */
    private record Sample(double hertz, Complex gain) {

        double decibels() {
            return BodeCurve.decibels(gain.magnitude());
        }

        /** @return l'angle parcouru depuis un autre point, au plus court, en degrés ; 0 si l'un des deux est nul */
        double turnFrom(Sample other) {
            if (!(gain.magnitude() > 0.0 && other.gain.magnitude() > 0.0)) {
                return 0.0;
            }
            return Math.IEEEremainder(Math.toDegrees(gain.angle() - other.gain.angle()), 360.0);
        }
    }

    /**
     * Trace le diagramme de Bode. Chaque résonance du circuit a son point, même entre deux fréquences de la grille.
     *
     * @param reference voir {@link #transfer}
     * @throws SingularMatrixException si le système n'a pas de solution à une fréquence
     */
    public BodeCurve sweep(FrequencyGrid grid, Probe output, Probe reference) {
        double[] hertz = withResonances(grid);
        List<Sample> samples = new ArrayList<>();
        samples.add(new Sample(hertz[0], transfer(hertz[0], output, reference)));
        int budget = hertz.length + MAX_ADDED_POINTS;
        for (int i = 1; i < hertz.length; i++) {
            Sample next = new Sample(hertz[i], transfer(hertz[i], output, reference));
            refine(samples, next, output, reference, MAX_DEPTH, budget);
            samples.add(next);
        }
        return new BodeCurve(samples.stream().mapToDouble(Sample::hertz).toArray(),
                samples.stream().mapToDouble(Sample::decibels).toArray(), unfolded(samples));
    }

    /** @return la phase de chaque point, au plus près de celle du point d'avant ; NaN là où la sortie est nulle */
    private static double[] unfolded(List<Sample> samples) {
        double[] phaseDeg = new double[samples.size()];
        int before = -1; // dernier point qui a une phase
        for (int i = 0; i < phaseDeg.length; i++) {
            Sample sample = samples.get(i);
            if (!(sample.gain.magnitude() > 0.0)) {
                phaseDeg[i] = Double.NaN;
                continue;
            }
            phaseDeg[i] = before < 0 ? angleDeg(sample.gain)
                    : phaseDeg[before] + sample.turnFrom(samples.get(before));
            before = i;
        }
        return phaseDeg;
    }

    private double[] withResonances(FrequencyGrid grid) {
        DoubleStream resonances = rest.modes().stream()
                .filter(mode -> mode.im() > 0.0 && mode.magnitude() > -2.0 * SHARP_QUALITY * mode.re())
                .mapToDouble(mode -> mode.im() / (2.0 * Math.PI))
                .filter(hertz -> hertz > grid.startHz() && hertz < grid.stopHz());
        double[] sorted = DoubleStream.concat(Arrays.stream(grid.hertz()), resonances).sorted().toArray();
        List<Double> distinct = new ArrayList<>();
        for (double hertz : sorted) {
            if (distinct.isEmpty() || hertz > distinct.getLast() * (1.0 + SAME_FREQUENCY)) {
                distinct.add(hertz);
            }
        }
        return distinct.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /** Ajoute à {@code samples} les points utiles entre son dernier et {@code next}, qui n'est pas ajouté. */
    private void refine(List<Sample> samples, Sample next, Probe output, Probe reference, int depth, int budget) {
        Sample previous = samples.getLast();
        if (depth == 0 || samples.size() >= budget || Math.abs(next.turnFrom(previous)) <= SMOOTH_TURN_DEG) {
            return;
        }
        double hertz = Math.sqrt(previous.hertz * next.hertz);
        Sample middle = new Sample(hertz, transfer(hertz, output, reference));
        refine(samples, middle, output, reference, depth - 1, budget);
        samples.add(middle);
        refine(samples, next, output, reference, depth - 1, budget);
    }

    /**
     * @return l'angle dans ]−180°, +180°]. −180° et +180° sont le même angle, et un arrondi choisit entre les deux : un
     *         montage inverseur part de +180°
     */
    private static double angleDeg(Complex gain) {
        double degrees = Math.toDegrees(gain.angle());
        return degrees < -180.0 + 1.0e-6 ? degrees + 360.0 : degrees;
    }

    // ---- Mesures -------------------------------------------------------------------------

    /** Comme {@link #measure(BodeCurve, Probe, Probe, boolean)}, pour un gain compté avant la soustraction. */
    public BodeMeasures measure(BodeCurve curve, Probe output, Probe reference) {
        return measure(curve, output, reference, false);
    }

    /**
     * Mesure une courbe tracée par {@link #sweep} avec les mêmes sondes.
     *
     * @param returned pour une boucle à contre-réaction de gain T, ce que compare la courbe : vrai si c'est un signal et
     *                 ce qui en revient après un tour complet, donc −T, comme de part et d'autre d'une source en série
     *                 dans le retour ; faux si c'est T, mesuré avant la soustraction. Sert à la marge de phase : elle
     *                 ne se devine pas d'après la courbe, dont le début dépend de la plage
     */
    public BodeMeasures measure(BodeCurve curve, Probe output, Probe reference, boolean returned) {
        double[] gain = curve.gainDb();
        double[] hertz = curve.hertz();
        int last = curve.size() - 1;
        double highest = Arrays.stream(gain).max().orElseThrow();
        int top = 0;
        while (!(gain[top] >= highest - SAME_GAIN_DB)) {
            if (top++ == last) {
                throw new IllegalArgumentException("Courbe sans aucune valeur : la référence est nulle");
            }
        }
        double topHz = top == 0 || top == last ? hertz[top]
                : summit(hertz[top - 1], hertz[top + 1], output, reference);
        double topDb = gainAt(topHz, output, reference);
        if (topDb < gain[top]) {
            topHz = hertz[top];
            topDb = gain[top];
        }

        double ratio = Math.pow(10.0, SLOPE_DECADES);
        double startSlope = slope(gain[0], gainAt(hertz[0] * ratio, output, reference));
        double endSlope = slope(gainAt(hertz[last] / ratio, output, reference), gain[last]);
        double plateauDb = topDb;
        if (top == 0 && Math.abs(startSlope) > PLATEAU_DB_PER_DEC) {
            plateauDb = plateauBeyond(hertz[0], -SEARCH_DECADES, output, reference);
        } else if (top == last && Math.abs(endSlope) > PLATEAU_DB_PER_DEC) {
            plateauDb = plateauBeyond(hertz[last], SEARCH_DECADES, output, reference);
        }

        double levelDb = plateauDb - CUTOFF_DB; // NaN sans plateau : aucun gain n'est alors en dessous
        List<BodeMeasures.Cutoff> cutoffs = new ArrayList<>();
        Optional<BodeMeasures.UnityGain> unity = Optional.empty();
        double crestDb = Double.NEGATIVE_INFINITY; // gain maximal depuis le dernier passage de 0 dB
        for (int i = 0; i < last; i++) {
            if (gain[i] < levelDb != gain[i + 1] < levelDb && cutoffs.size() < BodeMeasures.MAX_CUTOFFS) {
                cutoffs.add(new BodeMeasures.Cutoff(crossing(hertz[i], hertz[i + 1], levelDb, output, reference),
                        gain[i] < levelDb));
            }
            crestDb = Math.max(crestDb, gain[i]);
            if (gain[i] >= 0.0 && gain[i + 1] < 0.0) {
                if (crestDb > ABOVE_UNITY_DB) {
                    double unityHz = crossing(hertz[i], hertz[i + 1], 0.0, output, reference);
                    // La boucle fermée oscille quand le signal revient tel quel : −T = 1. La marge est l'angle qui
                    // sépare −T de 1, soit 180° + arg T.
                    Complex around = transfer(unityHz, output, reference).times(returned ? 1.0 : -1.0);
                    unity = Optional.of(new BodeMeasures.UnityGain(unityHz, angleDeg(around)));
                }
                crestDb = Double.NEGATIVE_INFINITY;
            }
        }
        return new BodeMeasures(topDb, topHz, plateauDb, cutoffs, startSlope, endSlope, unity);
    }

    /**
     * Suit le gain au-delà de la plage tant qu'il monte : jusqu'à son plateau, ou son sommet s'il redescend.
     *
     * @param decades pas, en décades : négatif vers les basses fréquences
     * @return ce gain, en décibels ; NaN s'il monte encore à la dernière fréquence calculable
     */
    private double plateauBeyond(double edgeHz, double decades, Probe output, Probe reference) {
        double ratio = Math.pow(10.0, decades);
        double hertz = edgeHz;
        double gainDb = gainAt(hertz, output, reference);
        while (true) {
            double nextHz = hertz * ratio;
            if (nextHz < FrequencyGrid.MIN_HZ || nextHz > FrequencyGrid.MAX_HZ) {
                return Double.NaN;
            }
            double nextDb = gainAt(nextHz, output, reference);
            if (nextDb < gainDb) {
                double beforeHz = hertz / ratio;
                return gainAt(summit(Math.min(beforeHz, nextHz), Math.max(beforeHz, nextHz), output, reference),
                        output, reference);
            }
            if (nextDb - gainDb < PLATEAU_DB_PER_DEC * SEARCH_DECADES) {
                return nextDb;
            }
            hertz = nextHz;
            gainDb = nextDb;
        }
    }

    /** @return la pente entre deux gains à {@link #SLOPE_DECADES} l'un de l'autre ; NaN si l'un est au plancher */
    private static double slope(double beforeDb, double afterDb) {
        return beforeDb > BodeCurve.FLOOR_DB && afterDb > BodeCurve.FLOOR_DB ? (afterDb - beforeDb) / SLOPE_DECADES
                : Double.NaN;
    }

    private double gainAt(double hertz, Probe output, Probe reference) {
        return BodeCurve.decibels(transfer(hertz, output, reference).magnitude());
    }

    /** @return la fréquence où le gain passe par ce niveau, par dichotomie sur une échelle logarithmique */
    private double crossing(double fromHz, double toHz, double levelDb, Probe output, Probe reference) {
        boolean belowAtStart = gainAt(fromHz, output, reference) < levelDb;
        double low = fromHz;
        double high = toHz;
        for (int i = 0; i < SEARCH_ITERATIONS && high > low * (1.0 + SAME_FREQUENCY); i++) {
            double middle = Math.sqrt(low * high);
            if (gainAt(middle, output, reference) < levelDb == belowAtStart) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return Math.sqrt(low * high);
    }

    /** @return la fréquence du gain maximal entre deux points, par la méthode du nombre d'or */
    private double summit(double fromHz, double toHz, Probe output, Probe reference) {
        double share = (Math.sqrt(5.0) - 1.0) / 2.0;
        double low = Math.log(fromHz);
        double high = Math.log(toHz);
        double left = high - share * (high - low);
        double right = low + share * (high - low);
        double leftDb = gainAt(Math.exp(left), output, reference);
        double rightDb = gainAt(Math.exp(right), output, reference);
        for (int i = 0; i < SEARCH_ITERATIONS; i++) {
            if (leftDb >= rightDb) {
                high = right;
                right = left;
                rightDb = leftDb;
                left = high - share * (high - low);
                leftDb = gainAt(Math.exp(left), output, reference);
            } else {
                low = left;
                left = right;
                leftDb = rightDb;
                right = low + share * (high - low);
                rightDb = gainAt(Math.exp(right), output, reference);
            }
        }
        return Math.exp((low + high) / 2.0);
    }
}
