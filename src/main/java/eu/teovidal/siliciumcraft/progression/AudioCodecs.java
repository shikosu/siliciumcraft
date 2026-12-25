package eu.teovidal.siliciumcraft.progression;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation des modules audio et des verdicts de leur banc. Les listes sont bornées, et ni NaN, ni
 * l'infini, ni une valeur absurde ne passent. Les {@code double} sont gardés tels quels : un item arrondi ne serait plus égal à celui du serveur.
 */
public final class AudioCodecs {

    /** Nombre et longueur des valeurs d'un refus. */
    public static final int MAX_VALUES = 8;
    public static final int MAX_VALUE_LENGTH = 1024;
    private static final int MAX_TYPE_LENGTH = 32;
    /**
     * Plus grande mesure acceptée, en unité SI, sans signe. Aucun circuit n'en approche ; une fiche forgée avec
     * 10¹⁸ V bloquerait le tracé des courbes.
     */
    private static final double MAX_MEASURE = 1.0e9;

    /** Sorte de module, et son identifiant enregistré : il ne change jamais. */
    public enum ModuleType {
        OSCILLATOR, FILTER, CONTROLLED_AMPLIFIER, ENVELOPE, CONVERTER, PERCUSSION;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static ModuleType of(AudioModule module) {
            return switch (module) {
                case Oscillator oscillator -> OSCILLATOR;
                case Filter filter -> FILTER;
                case ControlledAmplifier amplifier -> CONTROLLED_AMPLIFIER;
                case Envelope envelope -> ENVELOPE;
                case Converter converter -> CONVERTER;
                case Percussion percussion -> PERCUSSION;
            };
        }

        private static Optional<ModuleType> byId(String id) {
            return Arrays.stream(values()).filter(type -> type.id().equals(id)).findFirst();
        }
    }

    // ---- Disque -----------------------------------------------------------------------------------------

    static final Codec<Double> MEASURE = Codec.DOUBLE.validate(value -> plausible(value)
            ? DataResult.success(value) : DataResult.error(() -> "mesure impossible : " + value));

    /** Faux aussi pour NaN : aucune comparaison n'est vraie avec lui. */
    private static boolean plausible(double value) {
        return Math.abs(value) <= MAX_MEASURE;
    }

    static <T> Codec<List<T>> list(Codec<T> element, int max) {
        return element.listOf(0, max); // le minimum est vérifié par le record
    }

    private static final Codec<AudioModule.Harmonic> HARMONIC = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("level").forGetter(AudioModule.Harmonic::level),
            MEASURE.fieldOf("phase_rad").forGetter(AudioModule.Harmonic::phaseRad)
    ).apply(instance, AudioModule.Harmonic::new));

    private static final Codec<Oscillator.Note> NOTE = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("pitch_v").forGetter(Oscillator.Note::pitchV),
            MEASURE.fieldOf("frequency_hz").forGetter(Oscillator.Note::frequencyHz),
            MEASURE.fieldOf("amplitude_v").forGetter(Oscillator.Note::amplitudeV),
            MEASURE.fieldOf("mean_v").forGetter(Oscillator.Note::meanV)
    ).apply(instance, Oscillator.Note::new));

    private static final MapCodec<Oscillator> OSCILLATOR = RecordCodecBuilder.mapCodec(instance -> instance.group(
            list(NOTE, AudioModule.MAX_COMMANDS).fieldOf("notes").forGetter(Oscillator::notes),
            list(MEASURE, AudioModule.WAVE_SAMPLES).fieldOf("wave").forGetter(Oscillator::wave),
            MEASURE.fieldOf("power_w").forGetter(Oscillator::powerW)
    ).apply(instance, Oscillator::new));

    private static final Codec<Filter.Point> FILTER_POINT = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("command_v").forGetter(Filter.Point::commandV),
            MEASURE.fieldOf("cutoff_hz").forGetter(Filter.Point::cutoffHz),
            MEASURE.fieldOf("pass_gain").forGetter(Filter.Point::passGain),
            MEASURE.fieldOf("resonance").forGetter(Filter.Point::resonance),
            MEASURE.fieldOf("slope_db_per_octave").forGetter(Filter.Point::slopeDbPerOctave),
            list(MEASURE, AudioModule.RESPONSE_POINTS).fieldOf("gains").forGetter(Filter.Point::gains)
    ).apply(instance, Filter.Point::new));

    private static final MapCodec<Filter> FILTER = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CheckedCodecs.enumByName(Filter.Kind.class).fieldOf("kind").forGetter(Filter::kind),
            CheckedCodecs.enumByName(JackSignal.class).optionalFieldOf("command").forGetter(Filter::command),
            list(FILTER_POINT, AudioModule.MAX_COMMANDS).fieldOf("points").forGetter(Filter::points),
            list(HARMONIC, AudioModule.MAX_HARMONICS).fieldOf("harmonics").forGetter(Filter::harmonics),
            MEASURE.fieldOf("power_w").forGetter(Filter::powerW)
    ).apply(instance, Filter::new));

    private static final Codec<ControlledAmplifier.Point> GAIN_POINT = RecordCodecBuilder.create(instance -> instance
            .group(MEASURE.fieldOf("control_v").forGetter(ControlledAmplifier.Point::controlV),
                    MEASURE.fieldOf("gain").forGetter(ControlledAmplifier.Point::gain),
                    MEASURE.fieldOf("rest_v").forGetter(ControlledAmplifier.Point::restV))
            .apply(instance, ControlledAmplifier.Point::new));

    private static final MapCodec<ControlledAmplifier> AMPLIFIER = RecordCodecBuilder.mapCodec(instance -> instance
            .group(CheckedCodecs.enumByName(ControlledAmplifier.Law.class).fieldOf("law")
                            .forGetter(ControlledAmplifier::law),
                    list(GAIN_POINT, AudioModule.MAX_COMMANDS).fieldOf("points")
                            .forGetter(ControlledAmplifier::points),
                    list(MEASURE, AudioModule.RESPONSE_POINTS).fieldOf("response")
                            .forGetter(ControlledAmplifier::response),
                    MEASURE.fieldOf("leak").forGetter(ControlledAmplifier::leak),
                    list(HARMONIC, AudioModule.MAX_HARMONICS).fieldOf("harmonics")
                            .forGetter(ControlledAmplifier::harmonics),
                    MEASURE.fieldOf("power_w").forGetter(ControlledAmplifier::powerW))
            .apply(instance, ControlledAmplifier::new));

    private static final Codec<Envelope.Point> CURVE_POINT = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("time_s").forGetter(Envelope.Point::timeS),
            MEASURE.fieldOf("volts").forGetter(Envelope.Point::volts)
    ).apply(instance, Envelope.Point::new));

    private static final MapCodec<Envelope> ENVELOPE = RecordCodecBuilder.mapCodec(instance -> instance.group(
            MEASURE.fieldOf("rest_v").forGetter(Envelope::restV),
            MEASURE.fieldOf("peak_v").forGetter(Envelope::peakV),
            MEASURE.fieldOf("sustain_v").forGetter(Envelope::sustainV),
            MEASURE.fieldOf("attack_s").forGetter(Envelope::attackS),
            MEASURE.fieldOf("decay_s").forGetter(Envelope::decayS),
            MEASURE.fieldOf("release_s").forGetter(Envelope::releaseS),
            list(CURVE_POINT, AudioModule.MAX_CURVE_POINTS).fieldOf("opened").forGetter(Envelope::opened),
            list(CURVE_POINT, AudioModule.MAX_CURVE_POINTS).fieldOf("closed").forGetter(Envelope::closed),
            list(CURVE_POINT, AudioModule.MAX_CURVE_POINTS).fieldOf("closed_at_peak")
                    .forGetter(Envelope::closedAtPeak),
            MEASURE.fieldOf("power_w").forGetter(Envelope::powerW)
    ).apply(instance, Envelope::new));

    private static final MapCodec<Converter> CONVERTER = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CheckedCodecs.enumByName(JackSignal.class).fieldOf("output").forGetter(Converter::output),
            MEASURE.fieldOf("zero_v").forGetter(Converter::zeroV),
            list(MEASURE, AudioModule.MAX_BITS).fieldOf("bit_v").forGetter(Converter::bitV),
            MEASURE.fieldOf("full_v").forGetter(Converter::fullV),
            MEASURE.fieldOf("integral_error_lsb").forGetter(Converter::integralErrorLsb),
            MEASURE.fieldOf("differential_error_lsb").forGetter(Converter::differentialErrorLsb),
            MEASURE.fieldOf("settling_s").forGetter(Converter::settlingS),
            MEASURE.fieldOf("power_w").forGetter(Converter::powerW)
    ).apply(instance, Converter::new));

    private static final Codec<ModuleType> TYPE = Codec.STRING.comapFlatMap(
            id -> ModuleType.byId(id).map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "module audio inconnu : " + id)),
            ModuleType::id);

    public static final Codec<AudioModule> MODULE = CheckedCodecs.guarded(
            TYPE.dispatch("type", ModuleType::of, type -> switch (type) {
                case OSCILLATOR -> OSCILLATOR;
                case FILTER -> FILTER;
                case CONTROLLED_AMPLIFIER -> AMPLIFIER;
                case ENVELOPE -> ENVELOPE;
                case CONVERTER -> CONVERTER;
                case PERCUSSION -> PercussionCodecs.PERCUSSION;
            }));

    // ---- Réseau -----------------------------------------------------------------------------------------

    static final StreamCodec<ByteBuf, Double> MEASURE_STREAM = ByteBufCodecs.DOUBLE.map(value -> {
        if (!plausible(value)) {
            throw new DecoderException("mesure impossible : " + value);
        }
        return value;
    }, value -> value);

    /** La taille est refusée avant toute allocation. */
    static <T> StreamCodec<ByteBuf, List<T>> list(StreamCodec<ByteBuf, T> element, int max) {
        return element.apply(ByteBufCodecs.list(max));
    }

    private static final StreamCodec<ByteBuf, List<Double>> GAINS_STREAM =
            list(MEASURE_STREAM, AudioModule.RESPONSE_POINTS);
    private static final StreamCodec<ByteBuf, List<AudioModule.Harmonic>> HARMONICS_STREAM =
            list(StreamCodec.composite(
                    MEASURE_STREAM, AudioModule.Harmonic::level,
                    MEASURE_STREAM, AudioModule.Harmonic::phaseRad,
                    AudioModule.Harmonic::new), AudioModule.MAX_HARMONICS);

    private static final StreamCodec<ByteBuf, Oscillator.Note> NOTE_STREAM = StreamCodec.composite(
            MEASURE_STREAM, Oscillator.Note::pitchV,
            MEASURE_STREAM, Oscillator.Note::frequencyHz,
            MEASURE_STREAM, Oscillator.Note::amplitudeV,
            MEASURE_STREAM, Oscillator.Note::meanV,
            Oscillator.Note::new);

    private static final StreamCodec<ByteBuf, Oscillator> OSCILLATOR_STREAM = StreamCodec.composite(
            list(NOTE_STREAM, AudioModule.MAX_COMMANDS), Oscillator::notes,
            list(MEASURE_STREAM, AudioModule.WAVE_SAMPLES), Oscillator::wave,
            MEASURE_STREAM, Oscillator::powerW,
            Oscillator::new);

    private static final StreamCodec<ByteBuf, Filter.Point> FILTER_POINT_STREAM = StreamCodec.composite(
            MEASURE_STREAM, Filter.Point::commandV,
            MEASURE_STREAM, Filter.Point::cutoffHz,
            MEASURE_STREAM, Filter.Point::passGain,
            MEASURE_STREAM, Filter.Point::resonance,
            MEASURE_STREAM, Filter.Point::slopeDbPerOctave,
            GAINS_STREAM, Filter.Point::gains,
            Filter.Point::new);

    private static final StreamCodec<ByteBuf, Filter> FILTER_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(Filter.Kind.class), Filter::kind,
            ByteBufCodecs.optional(CheckedCodecs.enumStream(JackSignal.class)), Filter::command,
            list(FILTER_POINT_STREAM, AudioModule.MAX_COMMANDS), Filter::points,
            HARMONICS_STREAM, Filter::harmonics,
            MEASURE_STREAM, Filter::powerW,
            Filter::new);

    private static final StreamCodec<ByteBuf, ControlledAmplifier.Point> GAIN_POINT_STREAM = StreamCodec.composite(
            MEASURE_STREAM, ControlledAmplifier.Point::controlV,
            MEASURE_STREAM, ControlledAmplifier.Point::gain,
            MEASURE_STREAM, ControlledAmplifier.Point::restV,
            ControlledAmplifier.Point::new);

    private static final StreamCodec<ByteBuf, ControlledAmplifier> AMPLIFIER_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(ControlledAmplifier.Law.class), ControlledAmplifier::law,
            list(GAIN_POINT_STREAM, AudioModule.MAX_COMMANDS), ControlledAmplifier::points,
            GAINS_STREAM, ControlledAmplifier::response,
            MEASURE_STREAM, ControlledAmplifier::leak,
            HARMONICS_STREAM, ControlledAmplifier::harmonics,
            MEASURE_STREAM, ControlledAmplifier::powerW,
            ControlledAmplifier::new);

    private static final StreamCodec<ByteBuf, Envelope.Point> CURVE_POINT_STREAM = StreamCodec.composite(
            MEASURE_STREAM, Envelope.Point::timeS,
            MEASURE_STREAM, Envelope.Point::volts,
            Envelope.Point::new);

    /** Dix champs : {@code composite} s'arrête à six, on écrit les lectures à la main. */
    private static final StreamCodec<ByteBuf, Envelope> ENVELOPE_STREAM = StreamCodec.of((buffer, envelope) -> {
        for (double value : new double[] {envelope.restV(), envelope.peakV(), envelope.sustainV(),
                envelope.attackS(), envelope.decayS(), envelope.releaseS(), envelope.powerW()}) {
            buffer.writeDouble(value);
        }
        list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).encode(buffer, envelope.opened());
        list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).encode(buffer, envelope.closed());
        list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).encode(buffer, envelope.closedAtPeak());
    }, buffer -> {
        double restV = MEASURE_STREAM.decode(buffer);
        double peakV = MEASURE_STREAM.decode(buffer);
        double sustainV = MEASURE_STREAM.decode(buffer);
        double attackS = MEASURE_STREAM.decode(buffer);
        double decayS = MEASURE_STREAM.decode(buffer);
        double releaseS = MEASURE_STREAM.decode(buffer);
        double powerW = MEASURE_STREAM.decode(buffer);
        return new Envelope(restV, peakV, sustainV, attackS, decayS, releaseS,
                list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).decode(buffer),
                list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).decode(buffer),
                list(CURVE_POINT_STREAM, AudioModule.MAX_CURVE_POINTS).decode(buffer), powerW);
    });

    /** Huit champs : même raison. */
    private static final StreamCodec<ByteBuf, Converter> CONVERTER_STREAM = StreamCodec.of((buffer, converter) -> {
        CheckedCodecs.enumStream(JackSignal.class).encode(buffer, converter.output());
        for (double value : new double[] {converter.zeroV(), converter.fullV(), converter.integralErrorLsb(),
                converter.differentialErrorLsb(), converter.settlingS(), converter.powerW()}) {
            buffer.writeDouble(value);
        }
        list(MEASURE_STREAM, AudioModule.MAX_BITS).encode(buffer, converter.bitV());
    }, buffer -> {
        JackSignal output = CheckedCodecs.enumStream(JackSignal.class).decode(buffer);
        double zeroV = MEASURE_STREAM.decode(buffer);
        double fullV = MEASURE_STREAM.decode(buffer);
        double integral = MEASURE_STREAM.decode(buffer);
        double differential = MEASURE_STREAM.decode(buffer);
        double settlingS = MEASURE_STREAM.decode(buffer);
        double powerW = MEASURE_STREAM.decode(buffer);
        return new Converter(output, zeroV, list(MEASURE_STREAM, AudioModule.MAX_BITS).decode(buffer), fullV,
                integral, differential, settlingS, powerW);
    });

    public static final StreamCodec<ByteBuf, AudioModule> MODULE_STREAM = CheckedCodecs.guarded(
            StreamCodec.of((buffer, module) -> {
                ModuleType type = ModuleType.of(module);
                ByteBufCodecs.stringUtf8(MAX_TYPE_LENGTH).encode(buffer, type.id());
                switch (module) {
                    case Oscillator oscillator -> OSCILLATOR_STREAM.encode(buffer, oscillator);
                    case Filter filter -> FILTER_STREAM.encode(buffer, filter);
                    case ControlledAmplifier amplifier -> AMPLIFIER_STREAM.encode(buffer, amplifier);
                    case Envelope envelope -> ENVELOPE_STREAM.encode(buffer, envelope);
                    case Converter converter -> CONVERTER_STREAM.encode(buffer, converter);
                    case Percussion percussion -> PercussionCodecs.PERCUSSION_STREAM.encode(buffer, percussion);
                }
            }, buffer -> {
                String id = ByteBufCodecs.stringUtf8(MAX_TYPE_LENGTH).decode(buffer);
                return switch (ModuleType.byId(id)
                        .orElseThrow(() -> new DecoderException("module audio inconnu : " + id))) {
                    case OSCILLATOR -> OSCILLATOR_STREAM.decode(buffer);
                    case FILTER -> FILTER_STREAM.decode(buffer);
                    case CONTROLLED_AMPLIFIER -> AMPLIFIER_STREAM.decode(buffer);
                    case ENVELOPE -> ENVELOPE_STREAM.decode(buffer);
                    case CONVERTER -> CONVERTER_STREAM.decode(buffer);
                    case PERCUSSION -> PercussionCodecs.PERCUSSION_STREAM.decode(buffer);
                };
            }));

    private static final StreamCodec<ByteBuf, AudioReport.Accepted> ACCEPTED_STREAM = StreamCodec.composite(
            MODULE_STREAM, AudioReport.Accepted::module,
            ByteBufCodecs.VAR_INT, AudioReport.Accepted::solverSteps,
            AudioReport.Accepted::new);

    private static final StreamCodec<ByteBuf, AudioReport.Rejected> REJECTED_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(AudioReport.Reason.class), AudioReport.Rejected::reason,
            list(ByteBufCodecs.stringUtf8(MAX_VALUE_LENGTH), MAX_VALUES), AudioReport.Rejected::values,
            AudioReport.Rejected::new);

    /** Un booléen (accepté ou refusé), puis le cas correspondant. */
    public static final StreamCodec<ByteBuf, AudioReport> REPORT_STREAM =
            ByteBufCodecs.either(ACCEPTED_STREAM, REJECTED_STREAM).map(
                    either -> either.map(accepted -> accepted, rejected -> rejected),
                    report -> switch (report) {
                        case AudioReport.Accepted accepted -> Either.left(accepted);
                        case AudioReport.Rejected rejected -> Either.right(rejected);
                    });

    private AudioCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
