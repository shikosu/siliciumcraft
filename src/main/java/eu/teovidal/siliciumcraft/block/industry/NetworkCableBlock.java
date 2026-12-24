package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import eu.teovidal.siliciumcraft.block.ArmedCableBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Câble réseau, entre un poste de supervision et ses machines. Il n'a ni mémoire ni calcul : le poste le
 * parcourt lui-même ({@link SupervisionNetwork}).
 */
public class NetworkCableBlock extends ArmedCableBlock {

    public static final MapCodec<NetworkCableBlock> CODEC = simpleCodec(NetworkCableBlock::new);

    /** Demi-largeur du modèle, en blocs. */
    private static final float APOTHEM = 2.0F / 16.0F;

    public NetworkCableBlock(Properties properties) {
        super(APOTHEM, properties);
    }

    @Override
    protected MapCodec<NetworkCableBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean reaches(Direction side, BlockState neighbour) {
        return neighbour.is(this) || neighbour.getBlock() instanceof NetworkConnectable device
                && device.connectsToNetwork(neighbour, side.getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }
}
