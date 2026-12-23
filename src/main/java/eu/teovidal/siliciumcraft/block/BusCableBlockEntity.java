package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Tronçon de bus. Ne stocke rien : il s'inscrit au réseau de bus tant que son chunk est chargé. */
public class BusCableBlockEntity extends BlockEntity {

    public BusCableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BUS_CABLE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().remove(this);
        }
    }
}
