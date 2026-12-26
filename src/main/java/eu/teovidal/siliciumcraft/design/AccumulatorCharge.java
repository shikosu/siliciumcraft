package eu.teovidal.siliciumcraft.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Ce qu'un accumulateur garde en item.
 *
 * @param chargeC  charge des quatre batteries, en coulombs
 * @param nominalV tension du couplage choisi (12, 24 ou 48), en volts
 */
public record AccumulatorCharge(double chargeC, int nominalV) {

    /** Un accumulateur neuf. */
    public static final AccumulatorCharge EMPTY = new AccumulatorCharge(0.0, 12);

    public static final Codec<AccumulatorCharge> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("charge_c").forGetter(AccumulatorCharge::chargeC),
            Codec.INT.fieldOf("voltage_v").forGetter(AccumulatorCharge::nominalV))
            .apply(instance, AccumulatorCharge::new));

    public static final StreamCodec<ByteBuf, AccumulatorCharge> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, AccumulatorCharge::chargeC,
            ByteBufCodecs.VAR_INT, AccumulatorCharge::nominalV,
            AccumulatorCharge::new);
}
