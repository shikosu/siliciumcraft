package eu.teovidal.siliciumcraft.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Bloc auquel un câble de signal peut se raccorder : c'est lui qui dit par quelles faces. */
public interface SignalConnectable {

    /** @param side côté du bloc où se trouve le câble */
    boolean connectsToSignals(BlockState state, Direction side);
}
