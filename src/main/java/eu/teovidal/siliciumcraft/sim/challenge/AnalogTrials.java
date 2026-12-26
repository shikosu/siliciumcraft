package eu.teovidal.siliciumcraft.sim.challenge;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.BodeMeasures;
import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.SmallSignalAnalysis;
import eu.teovidal.siliciumcraft.sim.analog.SweepAxis;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Conditions;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Load;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Trace;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Transfer;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Check;

/** Essais des défis analogiques. Chaque constante est une ligne de l'énoncé : la changer change le défi. */
final class AnalogTrials {

    /** Tolérance commune des défis : ±5 %, celle des composants courants. */
    private static final double TOLERANCE = 0.05;

    private static final double NO_LIMIT = Double.POSITIVE_INFINITY;
    /** Gain en dessous duquel une sortie est muette ; il évite le logarithme de zéro. */
    private static final double TINY_GAIN = 1.0e-20;

    /** Alimentations des défis, en volts ; un défi « Audio » a aussi l'opposé, sur VEE. */
    private static final double LOGIC_SUPPLY_V = 5.0;
    private static final double AUDIO_SUPPLY_V = 12.0;

    private AnalogTrials() {
    }

    // ---- Outils --------------------------------------------------------------------------------

    /** Refuse une valeur hors de [min ; max]. */
    private static double require(Check check, String condition, double value, double min, double max) {
        if (!(value >= min && value <= max)) { // NaN compris
            throw new ChallengeException(new ChallengeFailure.OutOfRange(check, condition, value, min, max));
        }
        return value;
    }

    /** @return l'écart relatif à la cible, après avoir refusé une valeur hors tolérance */
    private static double error(Check check, String condition, double value, double target) {
        require(check, condition, value, target * (1.0 - TOLERANCE), target * (1.0 + TOLERANCE));
        return Math.abs(value / target - 1.0);
    }

    private static String number(double value) {
        return new BigDecimal(value).round(new MathContext(4)).stripTrailingZeros().toPlainString();
    }

    private static String hertz(double value) {
        if (value >= 1.0e6) {
            return "f = " + number(value / 1.0e6) + " MHz";
        }
        return value >= 1.0e3 ? "f = " + number(value / 1.0e3) + " kHz" : "f = " + number(value) + " Hz";
    }

    private static String milliamps(double amps) {
        return "I = " + number(amps * 1.0e3) + " mA";
    }

    private static double gainDb(SmallSignalAnalysis analysis, AnalogRig rig, double hertz) {
        return decibels(Math.max(TINY_GAIN, analysis.transfer(hertz, rig.outputProbe(), null).magnitude()));
    }

    private static double decibels(double gain) {
        return 20.0 * Math.log10(gain);
    }

    private static BodeCurve curve(SmallSignalAnalysis analysis, AnalogRig rig, FrequencyGrid grid) {
        return analysis.sweep(grid, rig.outputProbe(), null);
    }

    private static BodeMeasures measures(SmallSignalAnalysis analysis, AnalogRig rig, FrequencyGrid grid) {
        return analysis.measure(curve(analysis, rig, grid), rig.outputProbe(), null);
    }

    /** @return la grandeur à cette date, interpolée entre deux pas de l'enregistrement */
    private static double at(Trace trace, double[] values, double timeS) {
        int low = 0;
        int high = trace.timeS().length - 1;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (trace.timeS()[middle] <= timeS) {
                low = middle;
            } else {
                high = middle;
            }
        }
        double share = (timeS - trace.timeS()[low]) / (trace.timeS()[high] - trace.timeS()[low]);
        return values[low] + share * (values[high] - values[low]);
    }

    /** @return l'énergie que le circuit a prise à ses condensateurs et à ses bobines entre deux dates, en joules */
    private static double drainedJ(Trace trace, double fromS, double toS) {
        return at(trace, trace.storedJ(), fromS) - at(trace, trace.storedJ(), toS);
    }

    /**
     * Énergie consommée entre deux dates, en joules : celle que l'alimentation a fournie, plus celle que le circuit a
     * prise à ses réserves. Sans ce bilan, un circuit qui vit sur un gros condensateur ne consommerait rien.
     */
    private static double consumedJ(Trace trace, double fromS, double toS) {
        return at(trace, trace.energyJ(), toS) - at(trace, trace.energyJ(), fromS) + drainedJ(trace, fromS, toS);
    }

    // ---- Pont diviseur chargé ----------------------------------------------------------------------

    private static final double DIVIDER_V = 2.5;
    /** Courants tirés de la sortie, en ampères. */
    private static final double[] DIVIDER_LOADS_A = {0.0, 2.5e-4, 5.0e-4};

    /** 2,5 V ± 5 % à partir de 5 V, sans charge et jusqu'à 0,5 mA. */
    static Map<Metric, Double> loadedDivider(AnalogRig rig) {
        double worst = 0.0;
        double power = 0.0;
        for (double amps : DIVIDER_LOADS_A) {
            Conditions conditions = Conditions.of(LOGIC_SUPPLY_V, new Load.Amps(amps), milliamps(amps));
            OperatingPoint rest = rig.rest(conditions);
            worst = Math.max(worst, error(Check.OUTPUT_VOLTAGE, conditions.text(), rig.outputV(rest), DIVIDER_V));
            power = Math.max(power, rig.supplyPowerW(rest));
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, power);
    }

    // ---- Référence de tension -------------------------------------------------------------------------

    private static final double REFERENCE_V = 3.3;
    private static final double[] REFERENCE_SUPPLIES_V = {9.0, 12.0, 15.0};
    /** Courants tirés de la sortie, en ampères. */
    private static final double[] REFERENCE_LOADS_A = {0.0, 5.0e-3};

    /** 3,3 V ± 5 % pour une alimentation de 9 à 15 V, et de 0 à 5 mA. */
    static Map<Metric, Double> voltageReference(AnalogRig rig) {
        double worst = 0.0;
        double power = 0.0;
        for (double volts : REFERENCE_SUPPLIES_V) {
            for (double amps : REFERENCE_LOADS_A) {
                Conditions conditions = Conditions.of(volts, new Load.Amps(amps),
                        "VCC = " + number(volts) + " V, " + milliamps(amps));
                OperatingPoint rest = rig.rest(conditions);
                worst = Math.max(worst, error(Check.OUTPUT_VOLTAGE, conditions.text(), rig.outputV(rest), REFERENCE_V));
                power = Math.max(power, rig.supplyPowerW(rest));
            }
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, power);
    }

    // ---- Filtres ------------------------------------------------------------------------------------------

    private static final double FILTER_HZ = 1.0e3;
    private static final Load FILTER_LOAD = new Load.Ohms(1.0e5);
    /** Bande balayée, en hertz. L'énoncé l'écrit : au-delà, un filtre fait ce qu'il veut. */
    private static final double LOWEST_HZ = 10.0;
    private static final double HIGHEST_HZ = 1.0e6;
    /** Un point tous les 6 % : une résonance ne passe pas entre deux. */
    private static final int POINTS_PER_DECADE = 40;
    private static final FrequencyGrid FILTER_GRID = new FrequencyGrid(LOWEST_HZ, HIGHEST_HZ, POINTS_PER_DECADE);
    /** Ce qu'un filtre doit arrêter commence à une décade de 1 kHz ; pour un passe-bande, des deux côtés. */
    private static final FrequencyGrid STOP_ABOVE = new FrequencyGrid(1.0e4, HIGHEST_HZ, POINTS_PER_DECADE);
    private static final FrequencyGrid STOP_BELOW = new FrequencyGrid(LOWEST_HZ, 100.0, POINTS_PER_DECADE);

    /** Écart admis sur le gain d'un passe-bas à 10 Hz, puis hauteur permise à une bosse, en décibels. */
    private static final double PASS_GAIN_DB = 1.0;
    /** Coupure : la moitié de la puissance, soit 3,01 dB. */
    private static final double CUTOFF_DB = 10.0 * Math.log10(2.0);
    /** Moitiés successives de l'intervalle d'une coupure : 6 % / 2²⁰, bien plus fin qu'une tolérance de 5 %. */
    private static final int CUTOFF_HALVINGS = 20;

    /**
     * Passe-bas : gain de 0 dB à 10 Hz, sans bosse, et 3 dB de moins à 1 kHz. On mesure ce qui reste de pire de 10 kHz
     * à 1 MHz : un réjecteur, qui n'arrête bien qu'une fréquence, n'y gagne rien.
     */
    static Map<Metric, Double> lowPass(AnalogRig rig) {
        SmallSignalAnalysis analysis =
                rig.smallSignals(rig.rest(Conditions.of(AUDIO_SUPPLY_V, FILTER_LOAD, "")));
        double passDb = require(Check.GAIN, hertz(LOWEST_HZ), gainDb(analysis, rig, LOWEST_HZ), -PASS_GAIN_DB,
                PASS_GAIN_DB);
        BodeCurve curve = curve(analysis, rig, FILTER_GRID);
        BodeMeasures bode = analysis.measure(curve, rig.outputProbe(), null);
        require(Check.GAIN, hertz(bode.maxGainHz()), bode.maxGainDb(), passDb - PASS_GAIN_DB, passDb + PASS_GAIN_DB);
        double cutoffHz = lastFallHz(curve, passDb - CUTOFF_DB, analysis, rig);
        double error = error(Check.CUTOFF, "", cutoffHz, FILTER_HZ);
        BodeMeasures leak = measures(analysis, rig, STOP_ABOVE);
        require(Check.GAIN, hertz(leak.maxGainHz()), leak.maxGainDb(), -NO_LIMIT, passDb - CUTOFF_DB);
        return Map.of(Metric.ERROR, error, Metric.REJECTION, passDb - leak.maxGainDb());
    }

    /**
     * Dernier passage du gain sous ce niveau : une ondulation qui repasserait au-dessus compte. Le niveau se compte
     * depuis le gain à 10 Hz, et non depuis le sommet comme le fait {@link SmallSignalAnalysis#measure} : la bosse
     * permise ne doit pas déplacer la coupure.
     *
     * @return la fréquence, en hertz ; NaN si le gain ne passe jamais sous ce niveau
     */
    private static double lastFallHz(BodeCurve curve, double levelDb, SmallSignalAnalysis analysis, AnalogRig rig) {
        double[] gainDb = curve.gainDb();
        for (int i = curve.size() - 1; i > 0; i--) {
            if (gainDb[i - 1] >= levelDb && gainDb[i] < levelDb) {
                double above = curve.hertz()[i - 1];
                double below = curve.hertz()[i];
                for (int halving = 0; halving < CUTOFF_HALVINGS; halving++) {
                    double middle = Math.sqrt(above * below);
                    if (gainDb(analysis, rig, middle) >= levelDb) {
                        above = middle;
                    } else {
                        below = middle;
                    }
                }
                return Math.sqrt(above * below);
            }
        }
        return Double.NaN;
    }

    private static final double BAND_QUALITY = 10.0;
    private static final double BAND_QUALITY_TOLERANCE = 0.2;
    /** Écart admis sur le gain au sommet, en décibels. */
    private static final double BAND_GAIN_DB = 3.0;

    /**
     * Passe-bande : centre à 1 kHz, Q = 10 ± 20 %, gain de 0 dB ± 3 dB au centre. On mesure ce qui reste de pire à
     * plus d'une décade du centre, de 10 à 100 Hz et de 10 kHz à 1 MHz.
     */
    static Map<Metric, Double> bandPass(AnalogRig rig) {
        SmallSignalAnalysis analysis =
                rig.smallSignals(rig.rest(Conditions.of(AUDIO_SUPPLY_V, FILTER_LOAD, "")));
        BodeMeasures bode = measures(analysis, rig, FILTER_GRID);
        double centreHz = bode.maxGainHz();
        double error = error(Check.CENTRE, "", centreHz, FILTER_HZ);
        require(Check.GAIN, hertz(centreHz), bode.maxGainDb(), -BAND_GAIN_DB, BAND_GAIN_DB);
        double quality = bode.bandwidthHz().map(width -> centreHz / width).orElse(Double.NaN);
        require(Check.QUALITY, "", quality, BAND_QUALITY * (1.0 - BAND_QUALITY_TOLERANCE),
                BAND_QUALITY * (1.0 + BAND_QUALITY_TOLERANCE));
        double leakDb = Math.max(measures(analysis, rig, STOP_BELOW).maxGainDb(),
                measures(analysis, rig, STOP_ABOVE).maxGainDb());
        return Map.of(Metric.ERROR, error, Metric.REJECTION, bode.maxGainDb() - leakDb);
    }

    // ---- Amplificateur --------------------------------------------------------------------------------------

    private static final double GAIN = 10.0;
    private static final Load AMPLIFIER_LOAD = new Load.Ohms(1.0e4);
    private static final double[] AUDIO_BAND_HZ = {20.0, 100.0, 1.0e3, 5.0e3, 2.0e4};
    /** Grand signal : 0,5 V à l'entrée, donc 5 V à la sortie. */
    private static final double DRIVE_V = 0.5;
    private static final double DRIVE_HZ = 1.0e3;
    /** On laisse passer 8 périodes, puis on en mesure 2. */
    private static final int SKIPPED_PERIODS = 8;
    private static final int MEASURED_PERIODS = 2;
    private static final int STEPS_PER_PERIOD = 200;
    private static final int HARMONICS = 5;
    private static final double MAX_DISTORTION_PERCENT = 1.0;

    /**
     * Gain de 10 ± 5 % de 20 Hz à 20 kHz, inverseur ou non, et moins de 1 % de distorsion à 5 V. Sa puissance est la
     * plus grande des deux : au repos, ou en moyenne pendant l'essai à 5 V.
     */
    static Map<Metric, Double> amplifier(AnalogRig rig) {
        Conditions quiet = Conditions.of(AUDIO_SUPPLY_V, AMPLIFIER_LOAD, "");
        OperatingPoint rest = rig.rest(quiet);
        SmallSignalAnalysis analysis = rig.smallSignals(rest);
        double worst = 0.0;
        for (double hertz : AUDIO_BAND_HZ) {
            double gainDb = gainDb(analysis, rig, hertz);
            require(Check.GAIN, hertz(hertz), gainDb, decibels(GAIN * (1.0 - TOLERANCE)),
                    decibels(GAIN * (1.0 + TOLERANCE)));
            worst = Math.max(worst, Math.abs(Math.pow(10.0, gainDb / 20.0) / GAIN - 1.0));
        }
        Conditions loud = new Conditions(quiet.supplyV(), new Waveform.Sine(0.0, DRIVE_V, DRIVE_HZ), quiet.load(),
                "IN = " + number(DRIVE_V) + " V, " + hertz(DRIVE_HZ));
        double periodS = 1.0 / DRIVE_HZ;
        Trace trace = rig.drive(rest, loud, (SKIPPED_PERIODS + MEASURED_PERIODS) * periodS,
                periodS / STEPS_PER_PERIOD);
        double fromS = SKIPPED_PERIODS * periodS;
        double[] harmonics = harmonics(trace, fromS, periodS);
        double targetV = GAIN * DRIVE_V;
        require(Check.SWING, loud.text(), harmonics[1], targetV * (1.0 - TOLERANCE), targetV * (1.0 + TOLERANCE));
        double square = 0.0;
        for (int k = 2; k <= HARMONICS; k++) {
            square += harmonics[k] * harmonics[k];
        }
        require(Check.DISTORTION, loud.text(), 100.0 * Math.sqrt(square) / harmonics[1], 0.0, MAX_DISTORTION_PERCENT);
        double measuredS = MEASURED_PERIODS * periodS;
        double loudW = consumedJ(trace, fromS, fromS + measuredS) / measuredS;
        return Map.of(Metric.ERROR, worst, Metric.POWER, Math.max(rig.supplyPowerW(rest), loudW));
    }

    /** @return l'amplitude de chaque harmonique, en volts, sur les {@value #MEASURED_PERIODS} dernières périodes */
    private static double[] harmonics(Trace trace, double fromS, double periodS) {
        int count = MEASURED_PERIODS * STEPS_PER_PERIOD;
        double[] amplitudes = new double[HARMONICS + 1];
        for (int k = 1; k <= HARMONICS; k++) {
            double cos = 0.0;
            double sin = 0.0;
            for (int i = 0; i < count; i++) {
                double angle = 2.0 * Math.PI * k * i / STEPS_PER_PERIOD;
                double volts = at(trace, trace.outputV(), fromS + i * periodS / STEPS_PER_PERIOD);
                cos += volts * Math.cos(angle);
                sin += volts * Math.sin(angle);
            }
            amplitudes[k] = 2.0 * Math.hypot(cos, sin) / count;
        }
        return amplitudes;
    }

    // ---- Oscillateur --------------------------------------------------------------------------------------------

    private static final double OSCILLATOR_HZ = 1.0e3;
    private static final Load OSCILLATOR_LOAD = new Load.Ohms(1.0e5);
    /** Une pile de 5 V, à ± 10 %. */
    private static final double[] OSCILLATOR_SUPPLIES_V = {4.5, 5.0, 5.5};
    /** Il a 20 ms pour démarrer ; on mesure les 10 suivantes. */
    private static final double START_S = 0.020;
    private static final double OBSERVED_S = 0.010;
    private static final double OSCILLATOR_STEP_S = 1.0 / OSCILLATOR_HZ / 50.0;
    private static final double MIN_SWING_V = 2.0;
    /** Deux périodes d'un oscillateur en régime établi ne diffèrent pas de plus de 1 %. */
    private static final double MAX_JITTER = 0.01;
    private static final int MIN_PERIODS = 5;
    /**
     * Part de l'énergie consommée qu'un oscillateur peut prendre à ses réserves. En régime établi, elle est nulle d'une
     * période à l'autre ; un dixième laisse finir le démarrage.
     */
    private static final double MAX_DRAINED_SHARE = 0.1;

    /**
     * 1 kHz ± 5 %, au moins 2 V crête à crête, avec une pile de 4,5 à 5,5 V. La puissance se compte sur des périodes
     * entières, réserves comprises, et un circuit qui vide les siennes est refusé : il va s'arrêter.
     */
    static Map<Metric, Double> oscillator(AnalogRig rig) {
        double worst = 0.0;
        double powerW = 0.0;
        for (double volts : OSCILLATOR_SUPPLIES_V) {
            Conditions conditions = Conditions.of(volts, OSCILLATOR_LOAD, "VCC = " + number(volts) + " V");
            Trace trace = rig.powerUp(conditions, START_S + OBSERVED_S, OSCILLATOR_STEP_S);
            int from = 0;
            while (trace.timeS()[from] < START_S) {
                from++;
            }
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            for (int i = from; i < trace.outputV().length; i++) {
                low = Math.min(low, trace.outputV()[i]);
                high = Math.max(high, trace.outputV()[i]);
            }
            List<Double> crossings = steadyCrossings(trace, from, (low + high) / 2.0, conditions);
            double firstS = crossings.getFirst();
            double lastS = crossings.getLast();
            require(Check.SWING, conditions.text(), high - low, MIN_SWING_V, NO_LIMIT);
            double consumedJ = consumedJ(trace, firstS, lastS);
            if (drainedJ(trace, firstS, lastS) > MAX_DRAINED_SHARE * consumedJ) {
                throw new ChallengeException(ChallengeFailure.Rule.RUNS_DOWN, conditions.text());
            }
            double hertz = (crossings.size() - 1) / (lastS - firstS);
            worst = Math.max(worst, error(Check.FREQUENCY, conditions.text(), hertz, OSCILLATOR_HZ));
            powerW = Math.max(powerW, consumedJ / (lastS - firstS));
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, powerW);
    }

    /** @return les dates des passages montants par le milieu du signal, en secondes, après avoir vérifié leur rythme */
    private static List<Double> steadyCrossings(Trace trace, int from, double middleV, Conditions conditions) {
        List<Double> crossings = new ArrayList<>();
        for (int i = from + 1; i < trace.outputV().length; i++) {
            double before = trace.outputV()[i - 1];
            double after = trace.outputV()[i];
            if (before < middleV && after >= middleV) {
                double share = (middleV - before) / (after - before);
                crossings.add(trace.timeS()[i - 1] + share * (trace.timeS()[i] - trace.timeS()[i - 1]));
            }
        }
        if (crossings.size() <= MIN_PERIODS) {
            throw new ChallengeException(ChallengeFailure.Rule.NO_OSCILLATION, conditions.text());
        }
        double meanS = (crossings.getLast() - crossings.getFirst()) / (crossings.size() - 1);
        for (int i = 1; i < crossings.size(); i++) {
            if (Math.abs(crossings.get(i) - crossings.get(i - 1) - meanS) > MAX_JITTER * meanS) {
                throw new ChallengeException(ChallengeFailure.Rule.NO_OSCILLATION, conditions.text());
            }
        }
        return crossings;
    }

    // ---- Trigger de Schmitt ---------------------------------------------------------------------------------------

    private static final double RISING_V = 3.0;
    private static final double FALLING_V = 2.0;
    private static final Load SCHMITT_LOAD = new Load.Ohms(1.0e4);
    /** Un point tous les 5 mV : un seuil est connu à 2,5 mV près. */
    private static final int SCHMITT_POINTS = 1_000;
    private static final double SCHMITT_LOW_V = 1.0;
    private static final double SCHMITT_HIGH_V = 3.0;

    /**
     * Bascule à 3 V quand IN monte et à 2 V quand IN descend, ± 5 % ; inverseur ou non. Sortie sous 1 V à l'état
     * bas et au-dessus de 3 V à l'état haut, jusqu'au bord des seuils. La puissance est la plus grande du balayage.
     */
    static Map<Metric, Double> schmittTrigger(AnalogRig rig) {
        Conditions conditions = Conditions.of(LOGIC_SUPPLY_V, SCHMITT_LOAD, "");
        Transfer transfer = rig.inputSweep(conditions, new SweepAxis(0.0, LOGIC_SUPPLY_V, SCHMITT_POINTS));
        double[] inputV = transfer.inputV();
        double atZeroV = transfer.upV()[0];
        double atFullV = transfer.upV()[inputV.length - 1];
        double middleV = (atZeroV + atFullV) / 2.0;
        int rising = firstFlip(transfer.upV(), middleV);
        int falling = firstFlip(transfer.downV(), middleV);
        if (rising == NEVER || falling == NEVER) {
            throw new ChallengeException(ChallengeFailure.Rule.NEVER_SWITCHES, "IN = 0 … 5 V");
        }
        double worst = Math.max(error(Check.HIGH_THRESHOLD, "", between(inputV, rising), RISING_V),
                error(Check.LOW_THRESHOLD, "", between(inputV, falling), FALLING_V));
        requireLevels(transfer, rising, falling, atZeroV > atFullV);
        for (double volts : new double[] {0.0, LOGIC_SUPPLY_V}) {
            rig.rest(conditions.with(new Waveform.Constant(volts))); // rien ne grille, d'un côté comme de l'autre
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, transfer.peakPowerW());
    }

    private static final int NEVER = -1;

    /** @return l'indice du premier point où la sortie est passée de l'autre côté de {@code middleV} */
    private static int firstFlip(double[] volts, double middleV) {
        for (int i = 1; i < volts.length; i++) {
            if (volts[i - 1] > middleV != volts[i] > middleV) {
                return i;
            }
        }
        return NEVER;
    }

    /** @return le milieu des deux points entre lesquels la sortie a basculé */
    private static double between(double[] inputV, int flip) {
        return (inputV[flip - 1] + inputV[flip]) / 2.0;
    }

    /** Vérifie le plus haut des niveaux bas et le plus bas des niveaux hauts, des deux côtés de chaque seuil. */
    private static void requireLevels(Transfer transfer, int rising, int falling, boolean inverting) {
        double highestLow = -NO_LIMIT;
        double lowestHigh = NO_LIMIT;
        double atLowV = 0.0;
        double atHighV = 0.0;
        for (int i = 0; i < transfer.inputV().length; i++) {
            for (boolean up : new boolean[] {true, false}) {
                double volts = (up ? transfer.upV() : transfer.downV())[i];
                boolean flipped = i >= (up ? rising : falling);
                if (flipped != inverting) {
                    if (volts < lowestHigh) {
                        lowestHigh = volts;
                        atHighV = transfer.inputV()[i];
                    }
                } else if (volts > highestLow) {
                    highestLow = volts;
                    atLowV = transfer.inputV()[i];
                }
            }
        }
        require(Check.LOW_LEVEL, "IN = " + number(atLowV) + " V", highestLow, -NO_LIMIT, SCHMITT_LOW_V);
        require(Check.HIGH_LEVEL, "IN = " + number(atHighV) + " V", lowestHigh, SCHMITT_HIGH_V, NO_LIMIT);
    }
}
