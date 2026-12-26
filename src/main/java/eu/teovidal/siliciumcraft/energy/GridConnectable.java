package eu.teovidal.siliciumcraft.energy;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bloc qui possède au moins une prise sur le réseau d'énergie (câble, source, charge).
 *
 * <p>Un {@code Block} est un objet unique partagé par tous les blocs posés du même type :
 * il décrit un comportement, mais ne stocke rien de propre à une position. L'orientation
 * d'un bloc posé est dans son {@link BlockState}, reçu ici en paramètre.
 */
public interface GridConnectable {

    /**
     * @param state état du bloc posé
     * @param side  face du bloc que l'on regarde
     * @return vrai si cette face porte une prise réseau
     */
    boolean connectsToGrid(BlockState state, Direction side);

    /**
     * @return vrai si un câble voisin dessine un bras vers cette face. Par défaut, la même chose qu'une
     *         prise ; un appareil de coupure garde ses deux bornes visibles quand il est ouvert.
     */
    default boolean showsCableArm(BlockState state, Direction side) {
        return connectsToGrid(state, side);
    }

    /** @return vrai si l'état donné est celui d'un bloc du réseau avec une prise sur cette face */
    static boolean canConnect(BlockState state, Direction side) {
        return state.getBlock() instanceof GridConnectable block && block.connectsToGrid(state, side);
    }
}
