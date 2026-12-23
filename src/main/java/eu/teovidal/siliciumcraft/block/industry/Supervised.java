package eu.teovidal.siliciumcraft.block.industry;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Machine qu'un poste de supervision peut commander par câble réseau. */
interface Supervised {

    BlockPos getBlockPos();

    /** @return le lien par lequel un poste la commande */
    SupervisorLink supervisor();

    /** @return son état, tel qu'il s'affiche sur l'écran du poste */
    Component report();

    /** @return vrai si elle tient une pièce déjà lancée : tant qu'il y en a une, la commande peut finir */
    boolean isHoldingWork();
}
