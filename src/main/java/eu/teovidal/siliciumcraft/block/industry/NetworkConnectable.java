package eu.teovidal.siliciumcraft.block.industry;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Bloc auquel un câble réseau peut se raccorder : c'est lui qui dit par quelles faces. */
public interface NetworkConnectable {

    /** @param side côté du bloc où se trouve le câble */
    boolean connectsToNetwork(BlockState state, Direction side);
}
