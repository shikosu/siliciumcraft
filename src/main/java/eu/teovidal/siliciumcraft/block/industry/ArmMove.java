package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * Mouvement appris par un bras. Les positions sont relatives au bras : il se déplace avec sa ligne si une
 * structure la copie.
 *
 * @param pick   bloc où prendre
 * @param place  bloc où déposer
 * @param filter objet à prendre ; vide pour tout ce que la dépose accepte
 */
public record ArmMove(BlockPos pick, BlockPos place, ItemStack filter) {

    public static final Codec<ArmMove> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("pick").forGetter(ArmMove::pick),
            BlockPos.CODEC.fieldOf("place").forGetter(ArmMove::place),
            ItemStack.OPTIONAL_CODEC.fieldOf("filter").forGetter(ArmMove::filter)
    ).apply(instance, ArmMove::new));

    ArmMove withFilter(ItemStack newFilter) {
        return new ArmMove(pick, place, ItemFilter.of(newFilter));
    }

    boolean takes(ItemStack stack) {
        return !stack.isEmpty() && (filter.isEmpty() || ItemFilter.matches(filter, stack));
    }
}
