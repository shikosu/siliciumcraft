package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Câble de signaux : 1, 8, 16 ou 32 conducteurs entre les faces de plusieurs cartes. Il relie les
 * rangs 0 à {@code width − 1}. Deux largeurs différentes ne se raccordent pas.
 *
 * <p>Il ne transporte que des niveaux logiques, sans perte : le réseau de bus n'a pas de solveur.
 */
public class BusCableBlock extends ArmedCableBlock {

    public static final MapCodec<BusCableBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(Codec.intRange(1, 32).fieldOf("width").forGetter(BusCableBlock::width), propertiesCodec())
            .apply(instance, BusCableBlock::new));

    private final int width;

    public BusCableBlock(int width, Properties properties) {
        super(apothem(width), properties);
        this.width = width;
    }

    /** Demi-largeur du modèle : de 2 pixels pour 1 conducteur à 5 pour 32. */
    private static float apothem(int width) {
        return (width == 1 ? 2.0F : width <= 8 ? 3.0F : width <= 16 ? 4.0F : 5.0F) / 16.0F;
    }

    /** @return le nombre de conducteurs */
    public int width() {
        return width;
    }

    @Override
    protected MapCodec<BusCableBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean reaches(Direction side, BlockState neighbour) {
        return neighbour.is(this)
                || neighbour.getBlock() instanceof BoardHostBlock
                        && BoardHostBlock.faceAt(neighbour, side.getOpposite()).isPresent();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BusCableBlockEntity(pos, state);
    }
}
