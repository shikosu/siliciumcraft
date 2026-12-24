package eu.teovidal.siliciumcraft.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;

/**
 * Ce que porte une bobine de composants.
 *
 * @param item  le composant
 * @param count leur nombre, de 1 à {@link #CAPACITY}
 */
public record ReelContent(Item item, int count) {

    public static final int CAPACITY = 256;

    public static final Codec<ReelContent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(ReelContent::item),
            Codec.intRange(1, CAPACITY).fieldOf("count").forGetter(ReelContent::count)
    ).apply(instance, ReelContent::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ReelContent> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.ITEM), ReelContent::item,
            ByteBufCodecs.VAR_INT, ReelContent::count,
            ReelContent::new);

    public boolean isFull() {
        return count >= CAPACITY;
    }

    public ReelContent withCount(int newCount) {
        return new ReelContent(item, newCount);
    }
}
