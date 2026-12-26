package eu.teovidal.siliciumcraft.sim.challenge;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.BodeMeasures;
import eu.teovidal.siliciumcraft.sim.analog.DcSweep;
import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.SmallSignalAnalysis;
import eu.teovidal.siliciumcraft.sim.analog.SweepAxis;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Conditions;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Load;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Trace;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Check;

/** Essais des défis analogiques. Chaque constante est une ligne de l'énoncé : la changer change le défi. */
final class AnalogTrials {

    /** Tolérance commune des défis : ±5 %, celle des composants courants. */
    private static final double TOLERANCE = 0.05;

    private static final double NO_LIMIT = Double.POSITIVE_INFINITY;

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

    private static double gainDb(SmallSignalAnalysis analysis, AnalogRig rig, double hertz) {
        return 20.0 * Math.log10(Math.max(1.0e-20, analysis.transfer(hertz, rig.outputProbe(), null).magnitude()));
    }

    // ---- Pont diviseur chargé ----------------------------------------------------------------------

    /** 2,5 V ± 5 % à partir de 5 V, sans charge et sous 0,5 mA. */
    static Map<Metric, Double> loadedDivider(AnalogRig rig) {
        double worst = 0.0;
        double power = 0.0;
        for (double amps : new double[] {0.0, 2.5e-4, 5.0e-4}) {
            Conditions conditions = Conditions.of(5.0, new Load.Amps(amps), "I = " + number(amps * 1.0e3) + " mA");
            OperatingPoint rest = rig.rest(conditions);
            worst = Math.max(worst, error(Check.OUTPUT_VOLTAGE, conditions.text(), rig.outputV(rest), 2.5));
            power = Math.max(power, rig.supplyPowerW(rest));
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, power);
    }

    // ---- Référence de tension -------------------------------------------------------------------------

    /** 3,3 V ± 5 % pour une alimentation de 9 à 15 V, et de 0 à 5 mA. */
    static Map<Metric, Double> voltageReference(AnalogRig rig) {
        double worst = 0.0;
        double power = 0.0;
        for (double volts : new double[] {9.0, 12.0, 15.0}) {
            for (double amps : new double[] {0.0, 5.0e-3}) {
                Conditions conditions = Conditions.of(volts, new Load.Amps(amps),
                        "VCC = " + number(volts) + " V, I = " + number(amps * 1.0e3) + " mA");
                OperatingPoint rest = rig.rest(conditions);
                worst = Math.max(worst, error(Check.OUTPUT_VOLTAGE, conditions.text(), rig.outputV(rest), 3.3));
                power = Math.max(power, rig.supplyPowerW(rest));
            }
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, power);
    }

    // ---- Filtres ------------------------------------------------------------------------------------------

    private static final double FILTER_HZ = 1.0e3;
    private static final Load FILTER_LOAD = new Load.Ohms(1.0e5);
    /** Bande balayée : deux décades de chaque côté. Assez de points pour qu'une résonance ne passe pas entre deux. */
    private static final FrequencyGrid FILTER_GRID = new FrequencyGrid(10.0, 1.0e5, 40);
    private static final double PASS_HZ = 10.0;
    private static final double STOP_HZ = 1.0e4;
    /** Écart admis sur le gain dans la bande passante, en décibels. */
    private static final double PASS_GAIN_DB = 1.0;

    /** Passe-bas : gain de 0 dB, coupure à 1 kHz ; on mesure ce qui reste à 10 kHz. */
    static Map<Metric, Double> lowPass(AnalogRig rig) {
        SmallSignalAnalysis analysis =
                rig.smallSignals(rig.rest(Conditions.of(12.0, FILTER_LOAD, "")));
        double passDb = require(Check.GAIN, "f = 10 Hz", gainDb(analysis, rig, PASS_HZ), -PASS_GAIN_DB, PASS_GAIN_DB);
        BodeMeasures bode = bode(analysis, rig, FILTER_GRID);
        require(Check.GAIN, "f = " + number(bode.maxGainHz()) + " Hz", bode.maxGainDb(), passDb - PASS_GAIN_DB,
                passDb + PASS_GAIN_DB);
        // Une ondulation qui repasserait au-dessus de −3 dB compte : c'est la dernière coupure qui vaut.
        double cutoffHz = bode.cutoffs().stream().filter(cutoff -> !cutoff.rising())
                .mapToDouble(BodeMeasures.Cutoff::hertz).max().orElse(Double.NaN);
        return Map.of(Metric.ERROR, error(Check.CUTOFF, "", cutoffHz, FILTER_HZ),
                Metric.REJECTION, passDb - gainDb(analysis, rig, STOP_HZ));
    }

    private static final double BAND_QUALITY = 10.0;
    private static final double BAND_QUALITY_TOLERANCE = 0.2;
    private static final double BAND_GAIN_DB = 3.0;
    /** Fréquences où l'on mesure ce que le passe-bande laisse passer : une décade de chaque côté. */
    private static final double BAND_LOW_HZ = 100.0;

    /** Passe-bande : centre à 1 kHz, Q = 10 ± 20 %, gain de 0 dB ± 3 dB au centre. */
    static Map<Metric, Double> bandPass(AnalogRig rig) {
        SmallSignalAnalysis analysis =
                rig.smallSignals(rig.rest(Conditions.of(12.0, FILTER_LOAD, "")));
        BodeMeasures bode = bode(analysis, rig, FILTER_GRID);
        double centreHz = bode.maxGainHz();
        double error = error(Check.CENTRE, "", centreHz, FILTER_HZ);
        require(Check.GAIN, "f = " + number(centreHz) + " Hz", bode.maxGainDb(), -BAND_GAIN_DB, BAND_GAIN_DB);
        double quality = bode.bandwidthHz().map(width -> centreHz / width).orElse(Double.NaN);
        require(Check.QUALITY, "", quality, BAND_QUALITY * (1.0 - BAND_QUALITY_TOLERANCE),
                BAND_QUALITY * (1.0 + BAND_QUALITY_TOLERANCE));
        double leakDb = Math.max(gainDb(analysis, rig, BAND_LOW_HZ), gainDb(analysis, rig, STOP_HZ));
        return Map.of(Metric.ERROR, error, Metric.REJECTION, bode.maxGainDb() - leakDb);
    }

    private static BodeMeasures bode(SmallSignalAnalysis analysis, AnalogRig rig, FrequencyGrid grid) {
        BodeCurve curve = analysis.sweep(grid, rig.outputProbe(), null);
        return analysis.measure(curve, rig.outputProbe(), null);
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

    /** Gain de 10 ± 5 % de 20 Hz à 20 kHz, inverseur ou non, et moins de 1 % de distorsion à 5 V. */
    static Map<Metric, Double> amplifier(AnalogRig rig) {
        Conditions quiet = Conditions.of(12.0, AMPLIFIER_LOAD, "");
        OperatingPoint rest = rig.rest(quiet);
        SmallSignalAnalysis analysis = rig.smallSignals(rest);
        double worst = 0.0;
        for (double hertz : AUDIO_BAND_HZ) {
            double gainDb = gainDb(analysis, rig, hertz);
            require(Check.GAIN, "f = " + number(hertz) + " Hz", gainDb, 20.0 * Math.log10(GAIN * (1.0 - TOLERANCE)),
                    20.0 * Math.log10(GAIN * (1.0 + TOLERANCE)));
            worst = Math.max(worst, Math.abs(Math.pow(10.0, gainDb / 20.0) / GAIN - 1.0));
        }
        Conditions loud = new Conditions(quiet.supplyV(), new Waveform.Sine(0.0, DRIVE_V, DRIVE_HZ), quiet.load(),
                "IN = " + number(DRIVE_V) + " V, f = 1000 Hz");
        double periodS = 1.0 / DRIVE_HZ;
        Trace trace = rig.drive(rest, loud, (SKIPPED_PERIODS + MEASURED_PERIODS) * periodS,
                periodS / STEPS_PER_PERIOD);
        double[] harmonics = harmonics(trace, SKIPPED_PERIODS * periodS, periodS);
        double targetV = GAIN * DRIVE_V;
        require(Check.SWING, loud.text(), harmonics[1], targetV * (1.0 - TOLERANCE), targetV * (1.0 + TOLERANCE));
        double square = 0.0;
        for (int k = 2; k <= HARMONICS; k++) {
            square += harmonics[k] * harmonics[k];
        }
        require(Check.DISTORTION, loud.text(), 100.0 * Math.sqrt(square) / harmonics[1], 0.0, MAX_DISTORTION_PERCENT);
        return Map.of(Metric.ERROR, worst, Metric.POWER, rig.supplyPowerW(rest));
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
                double volts = at(trace, fromS + i * periodS / STEPS_PER_PERIOD);
                cos += volts * Math.cos(angle);
                sin += volts * Math.sin(angle);
            }
            amplitudes[k] = 2.0 * Math.hypot(cos, sin) / count;
        }
        return amplitudes;
    }

    /** @return la sortie à cette date, interpolée entre deux pas */
    private static double at(Trace trace, double timeS) {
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
        return trace.outputV()[low] + share * (trace.outputV()[high] - trace.outputV()[low]);
    }

    // ---- Oscillateur --------------------------------------------------------------------------------------------

    private static final double OSCILLATOR_HZ = 1.0e3;
    private static final Load OSCILLATOR_LOAD = new Load.Ohms(1.0e5);
    /** Il a 20 ms pour démarrer ; on mesure les 10 suivantes. */
    private static final double START_S = 0.020;
    private static final double OBSERVED_S = 0.010;
    private static final double OSCILLATOR_STEP_S = 1.0 / OSCILLATOR_HZ / 50.0;
    private static final double MIN_SWING_V = 2.0;
    /** Deux périodes d'un oscillateur en régime établi ne diffèrent pas de plus de 1 %. */
    private static final double MAX_JITTER = 0.01;
    private static final int MIN_PERIODS = 5;

    /** 1 kHz ± 5 %, au moins 2 V crête à crête, avec une pile de 4,5 à 5,5 V. */
    static Map<Metric, Double> oscillator(AnalogRig rig) {
        double worst = 0.0;
        double powerW = 0.0;
        for (double volts : new double[] {4.5, 5.0, 5.5}) {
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
            double hertz = frequencyHz(trace, from, (low + high) / 2.0, conditions);
            require(Check.SWING, conditions.text(), high - low, MIN_SWING_V, NO_LIMIT);
            worst = Math.max(worst, error(Check.FREQUENCY, conditions.text(), hertz, OSCILLATOR_HZ));
            int last = trace.timeS().length - 1;
            powerW = Math.max(powerW, (trace.energyJ()[last] - trace.energyJ()[from])
                    / (trace.timeS()[last] - trace.timeS()[from]));
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, powerW);
    }

    /** Fréquence d'après les passages montants par le milieu du signal. */
    private static double frequencyHz(Trace trace, int from, double middleV, Conditions conditions) {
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
        return 1.0 / meanS;
    }

    // ---- Trigger de Schmitt -------------------------------------------------------------------------------------------

    private static final double SCHMITT_SUPPLY_V = 5.0;
    private static final double RISING_V = 3.0;
    private static final double FALLING_V = 2.0;
    private static final Load SCHMITT_LOAD = new Load.Ohms(1.0e4);
    /** Un point tous les 5 mV : un seuil est connu à 2,5 mV près. */
    private static final int SCHMITT_POINTS = 1_000;
    private static final double SCHMITT_LOW_V = 1.0;
    private static final double SCHMITT_HIGH_V = 3.0;

    /**
     * Bascule à 3 V quand IN monte et à 2 V quand IN descend, ± 5 % ; inverseur ou non. Sortie sous 1 V à l'état
     * bas et au-dessus de 3 V à l'état haut.
     */
    static Map<Metric, Double> schmittTrigger(AnalogRig rig) {
        Conditions conditions = Conditions.of(SCHMITT_SUPPLY_V, SCHMITT_LOAD, "");
        DcSweep.Curve curve = rig.inputSweep(conditions, new SweepAxis(0.0, SCHMITT_SUPPLY_V, SCHMITT_POINTS));
        double[] up = curve.forward()[0];
        double[] down = curve.back()[0];
        double atZeroV = up[0];
        double atFullV = up[up.length - 1];
        boolean inverting = atZeroV > atFullV;
        double middleV = (atZeroV + atFullV) / 2.0;
        double rising = threshold(curve.x(), up, middleV);
        double falling = threshold(curve.x(), down, middleV);
        if (Double.isNaN(rising) || Double.isNaN(falling)) {
            throw new ChallengeException(ChallengeFailure.Rule.NEVER_SWITCHES, "IN = 0 … 5 V");
        }
        require(Check.LOW_LEVEL, inverting ? "IN = 5 V" : "IN = 0 V", Math.min(atZeroV, atFullV), -NO_LIMIT,
                SCHMITT_LOW_V);
        require(Check.HIGH_LEVEL, inverting ? "IN = 0 V" : "IN = 5 V", Math.max(atZeroV, atFullV), SCHMITT_HIGH_V,
                NO_LIMIT);
        double worst = Math.max(error(Check.HIGH_THRESHOLD, "", rising, RISING_V),
                error(Check.LOW_THRESHOLD, "", falling, FALLING_V));
        double powerW = 0.0;
        for (double volts : new double[] {0.0, SCHMITT_SUPPLY_V}) {
            powerW = Math.max(powerW, rig.supplyPowerW(rig.rest(conditions.with(new Waveform.Constant(volts)))));
        }
        return Map.of(Metric.ERROR, worst, Metric.POWER, powerW);
    }

    /** @return le milieu des deux points entre lesquels la sortie passe par {@code middleV} ; NaN si elle n'y passe pas */
    private static double threshold(double[] x, double[] volts, double middleV) {
        for (int i = 1; i < x.length; i++) {
            if (volts[i - 1] > middleV != volts[i] > middleV) {
                return (x[i - 1] + x[i]) / 2.0;
            }
        }
        return Double.NaN;
    }
}
