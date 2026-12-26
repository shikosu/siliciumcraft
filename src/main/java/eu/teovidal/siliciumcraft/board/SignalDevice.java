package eu.teovidal.siliciumcraft.board;

import eu.teovidal.siliciumcraft.sim.board.BusWord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Appareil posé qu'un câble de signal peut toucher : une carte, ou une machine industrielle. Ses
 * broches sont repérées par la direction du monde vers laquelle regarde leur face.
 */
public interface SignalDevice {

    BlockPos getBlockPos();

    /** @return vrai si cette face porte des broches */
    boolean hasPins(Direction side);

    /**
     * @return faux pour un appareil qui ne pilote jamais rien : le toucher ne donne alors pas de bus (une carte y
     *         garde sa redstone)
     */
    default boolean drives() {
        return true;
    }

    /** @return ce que l'appareil pilote sur cette face */
    BusWord signalOut(Direction side);
}
