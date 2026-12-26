package eu.teovidal.siliciumcraft.block;

import net.minecraft.core.BlockPos;

/** Appareil accolé à un ordinateur, qui reçoit ce que le programme écrit sur la liaison série. */
public interface SerialDevice {

    /**
     * @param computer position de l'ordinateur qui écrit
     * @param bytes    octets émis pendant le dernier tick, jamais vide
     */
    void receive(BlockPos computer, byte[] bytes);
}
