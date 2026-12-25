package eu.teovidal.siliciumcraft.client.canvas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.HitTrace;

/** Courbes d'une fiche audio : données, plages et graduations. Le dessin est dans l'écran. Sans import Minecraft. */
public final class AudioPlots {

    private static final String PREFIX = "screen.siliciumcraft.audio.plot.";
    /** Plancher des courbes de gain, en décibels. */
    private static final double FLOOR_DB = -60.0;
    /** Intervalles d'une graduation, au plus. */
    private static final int MAX_STEPS = 4;
    /** Étendue minimale de l'écart de justesse, en cents, et du poids des bits, en pour cent. */
    private static final double MIN_CENTS = 5.0;
    private static final double MIN_PERCENT = 1.0;
    /** Cycles et points montrés du début d'un coup : au-delà, les cycles se touchent à l'écran. */
    private static final int HIT_CYCLES = 8;
    private static final int HIT_POINTS = 256;
    /** Paliers de la courbe d'une note, au plus : un long son aigu compte des milliers de cycles. */
    private static final int MAX_FALL_STEPS = 512;
    /** Une enveloppe est montrée jusqu'à ce multiple de ses durées, pour que l'attaque reste visible. */
    private static final double ENVELOPE_MARGIN = 1.6;

    /**
     * Dépassement qui n'ajoute pas de graduation, en pas : invisible à l'écran. Un repos à −0,1 mV ne fait pas
     * descendre l'axe à −2 V.
     */
    static final double TICK_MARGIN = 0.02;

    public record Tick(double value, String label) {
    }

    /** @param log échelle logarithmique ; {@code min} est alors positif */
    public record Axis(double min, double max, boolean log, List<Tick> ticks) {

        /** @return la position de {@code value} sur l'axe, de 0 à 1 */
        public double position(double value) {
            double clamped = Math.clamp(value, min, max);
            return log ? Math.log(clamped / min) / Math.log(max / min) : (clamped - min) / (max - min);
        }
    }

    /** @param xy points {@code {x, y}}, dans l'ordre */
    public record Series(List<double[]> xy) {
    }

    /**
     * @param titleKey  clé du titre, qui donne aussi l'unité de l'axe vertical
     * @param bars      vrai pour des barres depuis zéro, faux pour des lignes
     * @param series    une courbe par commande, de la plus basse à la plus haute, ou par tension de départ
     * @param lowLabel  cette tension pour la première courbe ; vide s'il n'y en a qu'une
     * @param highLabel cette tension pour la dernière
     */
    public record Plot(String titleKey, Axis x, Axis y, boolean bars, List<Series> series, String lowLabel,
                       String highLabel) {
    }

    private AudioPlots() {
    }

    /** @param quantity écrit une grandeur avec son préfixe et son unité (unité vide pour un nombre seul) */
    public static List<Plot> of(AudioModule module, BiFunction<Double, String, String> quantity) {
        return switch (module) {
            case Oscillator oscillator -> oscillator(oscillator, quantity);
            case Filter filter -> List.of(filter(filter, quantity));
            case ControlledAmplifier amplifier -> List.of(amplifier(amplifier, quantity));
            case Envelope envelope -> envelope(envelope, quantity);
            case Converter converter -> List.of(converter(converter, quantity));
            case Percussion percussion -> percussion(percussion, quantity);
        };
    }

    private static List<Plot> oscillator(Oscillator oscillator, BiFunction<Double, String, String> quantity) {
        double periodS = 1.0 / oscillator.reference().frequencyHz();
        List<double[]> wave = new ArrayList<>();
        for (int i = 0; i < oscillator.wave().size(); i++) {
            wave.add(new double[] {periodS * i / oscillator.wave().size(), oscillator.wave().get(i)});
        }
        List<Plot> plots = new ArrayList<>();
        plots.add(line("wave", timeAxis(periodS, quantity),
                axis(oscillator.wave(), 0.0, quantity), wave));
        if (oscillator.notes().size() > 1) {
            List<double[]> cents = oscillator.notes().stream()
                    .map(note -> new double[] {note.pitchV(), oscillator.errorCents(note)}).toList();
            plots.add(line("tuning",
                    voltsAxis(oscillator.notes().getFirst().pitchV(), oscillator.notes().getLast().pitchV(), quantity),
                    axis(cents.stream().map(point -> point[1]).toList(), MIN_CENTS, quantity), cents));
        }
        return plots;
    }

    private static Plot filter(Filter filter, BiFunction<Double, String, String> quantity) {
        List<Series> series = filter.points().stream().map(point -> response(point.gains())).toList();
        List<Double> levels = series.stream().flatMap(one -> one.xy().stream()).map(point -> point[1]).toList();
        boolean swept = filter.points().size() > 1;
        return new Plot(PREFIX + "response", frequencyAxis(), axis(levels, 0.0, quantity), false, series,
                swept ? quantity.apply(filter.points().getFirst().commandV(), "V") : "",
                swept ? quantity.apply(filter.points().getLast().commandV(), "V") : "");
    }

    private static Plot amplifier(ControlledAmplifier amplifier, BiFunction<Double, String, String> quantity) {
        List<double[]> gains = amplifier.points().stream()
                .map(point -> new double[] {point.controlV(), decibels(point.gain())}).toList();
        return line("gain",
                voltsAxis(amplifier.points().getFirst().controlV(), amplifier.points().getLast().controlV(), quantity),
                axis(gains.stream().map(point -> point[1]).toList(), 0.0, quantity), gains);
    }

    private static List<Plot> envelope(Envelope envelope, BiFunction<Double, String, String> quantity) {
        List<Double> volts = new ArrayList<>();
        envelope.opened().forEach(point -> volts.add(point.volts()));
        envelope.closed().forEach(point -> volts.add(point.volts()));
        envelope.closedAtPeak().forEach(point -> volts.add(point.volts()));
        Axis y = axis(volts, 0.0, quantity);
        // Deux fins de note, si elles diffèrent : depuis le maintien et depuis le sommet, que la légende nomme.
        List<List<Envelope.Point>> releases = envelope.closedAtPeak().equals(envelope.closed())
                ? List.of(envelope.closed()) : List.of(envelope.closed(), envelope.closedAtPeak());
        return List.of(phase("opened", List.of(envelope.opened()), envelope.attackS() + envelope.decayS(), y, quantity),
                phase("closed", releases, envelope.releaseS(), y, quantity));
    }

    private static Plot phase(String title, List<List<Envelope.Point>> curves, double responseS, Axis y,
                              BiFunction<Double, String, String> quantity) {
        double endS = curves.stream().mapToDouble(points -> points.getLast().timeS()).max().orElseThrow();
        double shownS = responseS > 0.0 ? Math.min(endS, ENVELOPE_MARGIN * responseS) : endS;
        boolean several = curves.size() > 1;
        return new Plot(PREFIX + title, timeAxis(shownS, quantity), y, false,
                curves.stream().map(points -> cut(points, shownS)).toList(),
                several ? quantity.apply(curves.getFirst().getFirst().volts(), "V") : "",
                several ? quantity.apply(curves.getLast().getFirst().volts(), "V") : "");
    }

    /** @return le début de la courbe, jusqu'à {@code shownS} secondes */
    private static Series cut(List<Envelope.Point> points, double shownS) {
        List<double[]> line = new ArrayList<>();
        for (Envelope.Point point : points) {
            if (point.timeS() <= shownS) {
                line.add(new double[] {point.timeS(), point.volts()});
                continue;
            }
            double[] last = line.getLast(); // coupe le segment qui sort de la fenêtre
            double share = (shownS - last[0]) / (point.timeS() - last[0]);
            line.add(new double[] {shownS, last[1] + share * (point.volts() - last[1])});
            break;
        }
        return new Series(line);
    }

    /** Le début du coup de référence, puis la chute de la note, une courbe par hauteur ou, sans elle, par accent. */
    private static List<Plot> percussion(Percussion percussion, BiFunction<Double, String, String> quantity) {
        double loudestV = percussion.accentsV().getLast();
        HitTrace reference = HitTrace.of(percussion.nearest(loudestV, 0.0));
        double heardS = reference.lengthS(HitTrace.HEARD_SHARE);
        double shownS = reference.cycles() > 0 ? Math.min(heardS, reference.markS(HIT_CYCLES)) : heardS;
        shownS = shownS > 0.0 ? shownS : reference.endS();
        List<double[]> wave = new ArrayList<>();
        int segment = 0;
        for (int i = 0; i <= HIT_POINTS; i++) {
            double timeS = shownS * i / HIT_POINTS;
            segment = reference.segmentAt(timeS, segment);
            wave.add(new double[] {timeS, reference.valueAt(segment, timeS)});
        }
        List<Plot> plots = new ArrayList<>();
        plots.add(line("hit", timeAxis(shownS, quantity), axis(wave.stream().map(point -> point[1]).toList(), 0.0,
                quantity), wave));
        boolean byPitch = percussion.pitchesV().size() > 1;
        List<Double> settingsV = byPitch ? percussion.pitchesV() : percussion.accentsV();
        List<Series> falls = new ArrayList<>();
        for (double volts : settingsV) {
            HitTrace trace = HitTrace.of(byPitch ? percussion.nearest(loudestV, volts)
                    : percussion.nearest(volts, 0.0));
            falls.add(fall(trace, heardS));
        }
        if (falls.stream().allMatch(fall -> !fall.xy().isEmpty())) {
            boolean several = falls.size() > 1;
            plots.add(new Plot(PREFIX + "fall", timeAxis(heardS, quantity), axis(falls.stream()
                    .flatMap(fall -> fall.xy().stream()).map(point -> point[1]).toList(), 0.0, quantity), false, falls,
                    several ? quantity.apply(settingsV.getFirst(), "V") : "",
                    several ? quantity.apply(settingsV.getLast(), "V") : ""));
        }
        return plots;
    }

    /** @return la note de chaque cycle, en palier, jusqu'à {@code shownS} secondes ; vide pour un simple choc */
    private static Series fall(HitTrace trace, double shownS) {
        List<double[]> steps = new ArrayList<>();
        int shown = trace.cycles() > 0 ? trace.cycleAt(shownS) + 1 : 0;
        int stride = 1 + shown / MAX_FALL_STEPS;
        for (int cycle = 0; cycle < shown && trace.cycleStartS(cycle) < shownS; cycle += stride) {
            double hz = trace.frequencyHz(cycle);
            steps.add(new double[] {trace.cycleStartS(cycle), hz});
            steps.add(new double[] {Math.min(shownS, trace.cycleStartS(cycle + stride)), hz});
        }
        return new Series(steps);
    }

    private static Plot converter(Converter converter, BiFunction<Double, String, String> quantity) {
        double stepV = converter.stepV();
        List<double[]> errors = IntStream.range(0, converter.bitV().size())
                .mapToObj(bit -> new double[] {bit, 100.0 * (converter.bitV().get(bit) / ((1 << bit) * stepV) - 1.0)})
                .toList();
        int bits = errors.size();
        List<Tick> ticks = IntStream.of(0, bits / 2, bits - 1).distinct()
                .mapToObj(bit -> new Tick(bit, "b" + bit)).toList();
        Axis y = axis(errors.stream().map(point -> point[1]).toList(), MIN_PERCENT, quantity);
        return new Plot(PREFIX + "bits", new Axis(-0.5, bits - 0.5, false, ticks), y, true,
                List.of(new Series(errors)), "", "");
    }

    private static Plot line(String title, Axis x, Axis y, List<double[]> points) {
        return new Plot(PREFIX + title, x, y, false, List.of(new Series(points)), "", "");
    }

    private static Series response(List<Double> gains) {
        return new Series(IntStream.range(0, gains.size())
                .mapToObj(i -> new double[] {AudioModule.responseHz(i), decibels(gains.get(i))}).toList());
    }

    private static double decibels(double gain) {
        return Math.max(FLOOR_DB, 20.0 * Math.log10(Math.abs(gain)));
    }

    private static Axis frequencyAxis() {
        return new Axis(AudioModule.LOWEST_HZ, AudioModule.HIGHEST_HZ, true, List.of(new Tick(20.0, "20"),
                new Tick(100.0, "100"), new Tick(1.0e3, "1k"), new Tick(1.0e4, "10k"), new Tick(2.0e4, "20k")));
    }

    private static Axis timeAxis(double endS, BiFunction<Double, String, String> quantity) {
        return new Axis(0.0, endS, false, List.of(new Tick(0.0, "0"),
                new Tick(endS / 2.0, quantity.apply(endS / 2.0, "s")), new Tick(endS, quantity.apply(endS, "s"))));
    }

    private static Axis voltsAxis(double fromV, double toV, BiFunction<Double, String, String> quantity) {
        double middleV = (fromV + toV) / 2.0;
        return new Axis(fromV, toV, false, List.of(new Tick(fromV, quantity.apply(fromV, "V")),
                new Tick(middleV, quantity.apply(middleV, "V")), new Tick(toV, quantity.apply(toV, "V"))));
    }

    /**
     * Axe vertical aux graduations rondes (1, 2 ou 5 fois une puissance de dix), qui contient toutes les valeurs à
     * {@link #TICK_MARGIN} près.
     *
     * @param halfSpan étendue minimale de chaque côté de zéro ; 0 pour suivre les seules valeurs
     */
    static Axis axis(List<Double> values, double halfSpan, BiFunction<Double, String, String> quantity) {
        double low = values.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
        double high = values.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        if (halfSpan > 0.0) {
            low = Math.min(low, -halfSpan);
            high = Math.max(high, halfSpan);
        }
        if (high - low < 1.0e-9 * Math.max(1.0, Math.abs(high))) {
            low -= 1.0;
            high += 1.0;
        }
        double rough = (high - low) / MAX_STEPS;
        double magnitude = Math.pow(10.0, Math.floor(Math.log10(rough)));
        double step = magnitude * 10.0;
        for (double factor : new double[] {5.0, 2.0, 1.0}) {
            if (factor * magnitude >= rough) {
                step = factor * magnitude;
            }
        }
        long first = (long) Math.floor(low / step + TICK_MARGIN);
        long last = (long) Math.ceil(high / step - TICK_MARGIN);
        List<Tick> ticks = new ArrayList<>();
        for (long i = first; i <= last; i++) {
            ticks.add(new Tick(i * step, quantity.apply(i * step, "")));
        }
        return new Axis(first * step, last * step, false, ticks);
    }
}
