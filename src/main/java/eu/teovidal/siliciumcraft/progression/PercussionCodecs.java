package eu.teovidal.siliciumcraft.progression;

import static eu.teovidal.siliciumcraft.progression.AudioCodecs.MEASURE;
import static eu.teovidal.siliciumcraft.progression.AudioCodecs.MEASURE_STREAM;
import static eu.teovidal.siliciumcraft.progression.AudioCodecs.list;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Hit;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Point;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Tail;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation d'une percussion. Ses coups ont des milliers de points : chacun est rangé dans un entier de 32 bits, au
 * lieu de deux {@code double} et de leurs noms.
 *
 * <pre>
 *   bits 31 … 16 : temps depuis le point précédent, en µs      bits 15 … 0 : tension signée, en pas de 0,8 mV
 * </pre>
 */
final class PercussionCodecs {

    private static final int VOLT_BITS = 16;

    private PercussionCodecs() {
        // Classe utilitaire : pas d'instance.
    }

    private static long timeSteps(Point point) {
        return Math.round(point.timeS() / Percussion.TIME_STEP_S);
    }

    private static List<Integer> pack(List<Point> points) {
        List<Integer> packed = new ArrayList<>(points.size());
        long before = 0;
        for (Point point : points) {
            long now = timeSteps(point);
            int volts = (int) Math.round(point.volts() / Percussion.VOLT_STEP_V);
            packed.add((int) (now - before) << VOLT_BITS | volts & 0xFFFF);
            before = now;
        }
        return packed;
    }

    private static List<Point> unpack(List<Integer> packed) {
        List<Point> points = new ArrayList<>(packed.size());
        long now = 0;
        for (int point : packed) {
            now += point >>> VOLT_BITS;
            points.add(new Point(now * Percussion.TIME_STEP_S, (short) point * Percussion.VOLT_STEP_V));
        }
        return points;
    }

    // ---- Disque -----------------------------------------------------------------------------------------

    /** Un tableau d'entiers en NBT. La taille est vérifiée avant de créer les points. */
    private static final Codec<List<Point>> POINTS = Codec.INT_STREAM.comapFlatMap(stream -> {
        int[] packed = stream.limit(AudioModule.MAX_HIT_POINTS + 1L).toArray();
        return packed.length > AudioModule.MAX_HIT_POINTS ? DataResult.error(() -> "trop de points dans un coup")
                : DataResult.success(unpack(IntStream.of(packed).boxed().toList()));
    }, points -> pack(points).stream().mapToInt(Integer::intValue));

    private static final Codec<Tail> TAIL = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("frequency_hz").forGetter(Tail::frequencyHz),
            MEASURE.fieldOf("damping_per_s").forGetter(Tail::dampingPerS)
    ).apply(instance, Tail::new));

    private static final Codec<Hit> HIT = RecordCodecBuilder.create(instance -> instance.group(
            MEASURE.fieldOf("accent_v").forGetter(Hit::accentV),
            MEASURE.fieldOf("pitch_v").forGetter(Hit::pitchV),
            POINTS.fieldOf("points").forGetter(Hit::points),
            TAIL.fieldOf("tail").forGetter(Hit::tail)
    ).apply(instance, Hit::new));

    static final MapCodec<Percussion> PERCUSSION = RecordCodecBuilder.mapCodec(instance -> instance.group(
            list(CheckedCodecs.enumByName(JackSignal.class), Percussion.MAX_INPUTS).fieldOf("commands")
                    .forGetter(Percussion::commands),
            MEASURE.fieldOf("rest_v").forGetter(Percussion::restV),
            list(HIT, AudioModule.MAX_HITS).fieldOf("hits").forGetter(Percussion::hits),
            MEASURE.fieldOf("power_w").forGetter(Percussion::powerW)
    ).apply(instance, Percussion::new));

    // ---- Réseau -----------------------------------------------------------------------------------------

    private static final StreamCodec<ByteBuf, Tail> TAIL_STREAM = StreamCodec.composite(
            MEASURE_STREAM, Tail::frequencyHz,
            MEASURE_STREAM, Tail::dampingPerS,
            Tail::new);

    private static final StreamCodec<ByteBuf, Hit> HIT_STREAM = StreamCodec.composite(
            MEASURE_STREAM, Hit::accentV,
            MEASURE_STREAM, Hit::pitchV,
            list(ByteBufCodecs.INT, AudioModule.MAX_HIT_POINTS).map(PercussionCodecs::unpack, PercussionCodecs::pack),
            Hit::points,
            TAIL_STREAM, Hit::tail,
            Hit::new);

    static final StreamCodec<ByteBuf, Percussion> PERCUSSION_STREAM = StreamCodec.composite(
            list(CheckedCodecs.enumStream(JackSignal.class), Percussion.MAX_INPUTS), Percussion::commands,
            MEASURE_STREAM, Percussion::restV,
            list(HIT_STREAM, AudioModule.MAX_HITS), Percussion::hits,
            MEASURE_STREAM, Percussion::powerW,
            Percussion::new);
}
