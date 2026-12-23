package eu.teovidal.siliciumcraft.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Le lot que porte une boîte : des wafers identiques, qui avancent ensemble.
 *
 * @param wafer où en est chacun
 * @param count leur nombre, de 1 à {@link #CAPACITY}
 */
public record PodContent(WaferState wafer, int count) {

    /** Wafers d'une boîte réelle, dite FOUP. */
    public static final int CAPACITY = 25;

    /** Ce qu'attend une boîte. */
    public enum Stage {
        /** Vide : à remplir. */
        EMPTY,
        /** Prochaine étape : une insolation. */
        TO_EXPOSE,
        /** Insolée : à passer dans un procédé. */
        TO_PROCESS,
        /** Toutes les couches sont faites : à tester. */
        FINISHED
    }

    public static final Codec<PodContent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            SiliconCodecs.WAFER.fieldOf("wafer").forGetter(PodContent::wafer),
            Codec.intRange(1, CAPACITY).fieldOf("count").forGetter(PodContent::count)
    ).apply(instance, PodContent::new));

    public static final StreamCodec<ByteBuf, PodContent> STREAM_CODEC = StreamCodec.composite(
            SiliconCodecs.WAFER_STREAM, PodContent::wafer,
            ByteBufCodecs.VAR_INT, PodContent::count,
            PodContent::new);

    public Stage stage() {
        return wafer.isFinished() ? Stage.FINISHED : wafer.exposed() ? Stage.TO_PROCESS : Stage.TO_EXPOSE;
    }

    /** @return le même lot, une étape plus loin */
    public PodContent withWafer(WaferState next) {
        return new PodContent(next, count);
    }

    public PodContent withCount(int newCount) {
        return new PodContent(wafer, newCount);
    }
}
