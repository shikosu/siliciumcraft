package eu.teovidal.siliciumcraft.fabrication;

import java.util.random.RandomGenerator;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.design.BlobRef;
import net.minecraft.world.item.ItemStack;

/** Ce qu'un {@link MachineProcess} a le droit de voir de sa machine. */
public interface MachineView {

    MachineKind kind();

    /** @return la pile de cet emplacement, à ne pas modifier */
    ItemStack stack(int slot);

    /** @return le plan posé dans le deuxième emplacement ; {@code null} s'il n'y en a pas, ou s'il est vierge */
    @Nullable
    Plan plan();

    /** @return la puce que décrit le plan logique du deuxième emplacement ; {@code null} sans circuit */
    @Nullable
    Die die();

    /** @return {@code true} si le serveur a encore le contenu de ce renvoi */
    boolean isStored(BlobRef file);

    /** @return classe ISO de l'air autour de la machine, de 3 (la plus propre) à 9 (air libre) */
    int isoClass();

    /** @return le hasard du serveur */
    RandomGenerator random();
}
