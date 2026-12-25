package eu.teovidal.siliciumcraft.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.HitTrace;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.network.chat.Component;

/**
 * Lignes de mesures d'un module audio, communes à la fiche à l'écran et à son infobulle. Les plus importantes
 * viennent en premier : l'infobulle n'en montre que {@link #TOOLTIP_ROWS}.
 */
public final class AudioSummary {

    public static final String PREFIX = "screen.siliciumcraft.audio.";
    public static final String MODULE_KEY = "tooltip.siliciumcraft.audio.module";
    public static final String LINE_KEY = "tooltip.siliciumcraft.audio.line";
    public static final int TOOLTIP_ROWS = 4;

    /** Un gain plus faible est écrit « moins de » cette valeur, en décibels. */
    private static final double FLOOR_DB = -100.0;

    /** Un taux plus faible est écrit « moins de » cette valeur, sans unité. */
    private static final double SMALLEST_RATIO = 1.0e-3;

    /** @param value texte ou {@link Component} à écrire à côté de l'intitulé */
    public record Row(String key, Component value) {
    }

    private final Locale locale;
    private final BiFunction<Double, String, String> quantity;

    /**
     * @param locale   langue du lecteur, pour le séparateur décimal
     * @param quantity écrit une grandeur avec son préfixe et son unité
     */
    public AudioSummary(Locale locale, BiFunction<Double, String, String> quantity) {
        this.locale = locale;
        this.quantity = quantity;
    }

    public static String moduleKey(ModuleType type) {
        return "module.siliciumcraft." + type.id();
    }

    public static Component moduleName(AudioModule module) {
        return Component.translatable(moduleKey(ModuleType.of(module)));
    }

    public static String kindKey(Filter.Kind kind) {
        return "filter_kind.siliciumcraft." + kind.name().toLowerCase(Locale.ROOT);
    }

    public static String lawKey(ControlledAmplifier.Law law) {
        return "law.siliciumcraft." + law.name().toLowerCase(Locale.ROOT);
    }

    public static String signalKey(JackSignal signal) {
        return "jack_signal.siliciumcraft." + signal.name().toLowerCase(Locale.ROOT);
    }

    public List<Row> rows(AudioModule module) {
        List<Row> rows = new ArrayList<>();
        switch (module) {
            case Oscillator oscillator -> oscillator(rows, oscillator);
            case Filter filter -> filter(rows, filter);
            case ControlledAmplifier amplifier -> amplifier(rows, amplifier);
            case Envelope envelope -> envelope(rows, envelope);
            case Converter converter -> converter(rows, converter);
            case Percussion percussion -> percussion(rows, percussion);
        }
        row(rows, "power", quantity(module.powerW(), "W"));
        return rows;
    }

    private void oscillator(List<Row> rows, Oscillator oscillator) {
        Oscillator.Note reference = oscillator.reference();
        row(rows, oscillator.notes().size() > 1 && reference.pitchV() == 0.0 ? "note_zero" : "note",
                quantity(reference.frequencyHz(), "Hz"));
        if (oscillator.notes().size() > 1) {
            row(rows, "range", number(oscillator.rangeOctaves()) + " oct.");
            row(rows, "tuning", "±" + String.format(locale, "%.0f", oscillator.worstErrorCents()) + " cents");
        } else {
            row(rows, "range", Component.translatable(PREFIX + "value.fixed"));
        }
        row(rows, "amplitude", "±" + quantity(reference.amplitudeV(), "V"));
        row(rows, "mean", quantity(reference.meanV(), "V"));
    }

    private void filter(List<Row> rows, Filter filter) {
        row(rows, "kind", Component.translatable(kindKey(filter.kind())));
        double lowest = filter.points().stream().mapToDouble(Filter.Point::cutoffHz).min().orElseThrow();
        double highest = filter.points().stream().mapToDouble(Filter.Point::cutoffHz).max().orElseThrow();
        boolean centered = filter.kind() == Filter.Kind.BAND_PASS || filter.kind() == Filter.Kind.BAND_STOP;
        String low = frequency(lowest);
        String high = frequency(highest);
        row(rows, centered ? "center" : "cutoff", low.equals(high) ? low : low + " … " + high);
        if (filter.kind() != Filter.Kind.BAND_STOP) {
            row(rows, "slope", number(filter.points().stream().mapToDouble(Filter.Point::slopeDbPerOctave)
                    .max().orElseThrow()) + " dB/oct.");
        }
        double resonance = filter.points().stream().mapToDouble(Filter.Point::resonance).max().orElseThrow();
        row(rows, centered ? "quality" : "resonance", number(resonance));
        row(rows, "distortion", percent(AudioModule.distortion(filter.harmonics())));
        row(rows, "gain", decibels(filter.points().stream().mapToDouble(Filter.Point::passGain)
                .max().orElseThrow()));
        row(rows, "command", Component.translatable(filter.command().map(AudioSummary::signalKey)
                .orElse(PREFIX + "value.fixed")));
    }

    private void amplifier(List<Row> rows, ControlledAmplifier amplifier) {
        row(rows, "law", Component.translatable(lawKey(amplifier.law())));
        row(rows, "gain_max", decibels(amplifier.points().stream().mapToDouble(ControlledAmplifier.Point::gain)
                .max().orElseThrow()));
        row(rows, "leak", decibels(amplifier.leak()));
        row(rows, "distortion", percent(AudioModule.distortion(amplifier.harmonics())));
        double lowest = amplifier.points().stream().mapToDouble(ControlledAmplifier.Point::restV).min().orElseThrow();
        double highest = amplifier.points().stream().mapToDouble(ControlledAmplifier.Point::restV).max().orElseThrow();
        row(rows, "thump", quantity(highest - lowest, "V"));
    }

    private void envelope(List<Row> rows, Envelope envelope) {
        row(rows, "attack", quantity(envelope.attackS(), "s"));
        row(rows, "decay", quantity(envelope.decayS(), "s"));
        row(rows, "sustain", quantity(envelope.sustainV(), "V"));
        row(rows, "release", quantity(envelope.releaseS(), "s"));
        row(rows, "rest", quantity(envelope.restV(), "V"));
        row(rows, "peak", quantity(envelope.peakV(), "V"));
    }

    private void converter(List<Row> rows, Converter converter) {
        row(rows, "bits", Integer.toString(converter.bitV().size()));
        row(rows, "step", quantity(converter.stepV(), "V"));
        row(rows, "inl", number(converter.integralErrorLsb()) + " LSB");
        row(rows, "settling", quantity(converter.settlingS(), "s"));
        row(rows, "dnl", number(converter.differentialErrorLsb()) + " LSB");
        row(rows, "zero", quantity(converter.zeroV(), "V"));
        row(rows, "full", quantity(converter.fullV(), "V"));
        row(rows, "output", Component.translatable(signalKey(converter.output())));
    }

    /** Le coup de référence : accent le plus fort, hauteur la plus proche de 0 V. */
    private void percussion(List<Row> rows, Percussion percussion) {
        double loudestV = percussion.accentsV().getLast();
        HitTrace reference = HitTrace.of(percussion.nearest(loudestV, 0.0));
        boolean pitched = reference.cycles() > 0; // un simple choc n'a pas de note
        row(rows, "note", pitched ? Component.literal(quantity(reference.finalHz(), "Hz")) : none());
        row(rows, "start", pitched ? Component.literal(quantity(reference.startHz(), "Hz")) : none());
        row(rows, "length", quantity(reference.lengthS(HitTrace.HEARD_SHARE), "s"));
        row(rows, "amplitude", "±" + quantity(reference.peakV(), "V"));
        row(rows, "accent", percussion.accentsV().size() > 1 ? accentEffect(percussion, reference) : none());
        row(rows, "pitch_effect", percussion.pitchesV().size() > 1 ? pitchEffect(percussion, loudestV) : none());
        row(rows, "mean", quantity(percussion.restV(), "V"));
    }

    private Component accentEffect(Percussion percussion, HitTrace loudest) {
        HitTrace weakest = HitTrace.of(percussion.nearest(percussion.accentsV().getFirst(), 0.0));
        return Component.literal(quantity(weakest.peakV(), "V") + " … " + quantity(loudest.peakV(), "V"));
    }

    private Component pitchEffect(Percussion percussion, double accentV) {
        HitTrace lowest = HitTrace.of(percussion.nearest(accentV, percussion.pitchesV().getFirst()));
        HitTrace highest = HitTrace.of(percussion.nearest(accentV, percussion.pitchesV().getLast()));
        return lowest.cycles() > 0 && highest.cycles() > 0
                ? Component.literal(quantity(lowest.finalHz(), "Hz") + " … " + quantity(highest.finalHz(), "Hz"))
                : none();
    }

    private static Component none() {
        return Component.translatable(PREFIX + "value.none");
    }

    /** @return la coupure ; au bord de la plage cherchée, « &lt; 5 Hz » ou « &gt; 80 kHz » */
    public String frequency(double hz) {
        if (hz <= Filter.Point.LOWEST_CUTOFF_HZ) {
            return "< " + quantity(Filter.Point.LOWEST_CUTOFF_HZ, "Hz");
        }
        if (hz >= Filter.Point.HIGHEST_CUTOFF_HZ) {
            return "> " + quantity(Filter.Point.HIGHEST_CUTOFF_HZ, "Hz");
        }
        return quantity(hz, "Hz");
    }

    private String quantity(double value, String unit) {
        return quantity.apply(value, unit);
    }

    /** Une décimale, ou aucune à partir de 100. */
    private String number(double value) {
        boolean precise = Math.abs(value) < 99.95;
        double rounded = precise ? Math.rint(value * 10.0) / 10.0 : Math.rint(value);
        return String.format(locale, precise ? "%.1f" : "%.0f", rounded + 0.0); // + 0.0 : jamais « -0,0 »
    }

    private String percent(double ratio) {
        return ratio < SMALLEST_RATIO ? "< " + number(100.0 * SMALLEST_RATIO) + " %" : number(100.0 * ratio) + " %";
    }

    private String decibels(double gain) {
        double db = 20.0 * Math.log10(Math.abs(gain));
        return db > FLOOR_DB ? number(db) + " dB" : "< " + number(FLOOR_DB) + " dB";
    }

    private static void row(List<Row> rows, String key, String value) {
        rows.add(new Row(PREFIX + key, Component.literal(value)));
    }

    private static void row(List<Row> rows, String key, Component value) {
        rows.add(new Row(PREFIX + key, value));
    }
}
