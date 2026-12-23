package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Échanges d'objets avec les coffres, machines et blocs des autres mods, par la capability standard. */
final class ItemPorts {

    /** Objets déplacés en une fois, par un bras ou à l'entrée d'une ligne. */
    static final int LIFT_LIMIT = 16;

    /**
     * Une bobine se porte seule : une placeuse n'en prend que deux par composant, et un bras garderait les autres
     * en main sans pouvoir les poser.
     *
     * @return objets de cette pile déplacés en une fois, au plus
     */
    static int liftLimit(ItemStack stack) {
        return stack.has(ModDataComponents.REEL) ? 1 : LIFT_LIMIT;
    }

    private ItemPorts() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'inventaire de ce bloc vu de ce côté ; {@code null} s'il n'en a pas ou s'il est déchargé */
    @Nullable
    static IItemHandler at(Level level, BlockPos pos, Direction side) {
        return level.isLoaded(pos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) : null;
    }

    /**
     * L'inventaire où prendre. C'est la règle des entonnoirs : par le dessous s'il a une face là, car un four
     * laisse prendre son minerai et son charbon par toutes les autres.
     *
     * @param otherwise face à essayer si le bloc n'a rien par le dessous
     */
    @Nullable
    static IItemHandler outputOf(Level level, BlockPos pos, Direction otherwise) {
        IItemHandler below = at(level, pos, Direction.DOWN);
        return below != null ? below : at(level, pos, otherwise);
    }

    /** Dépose ce qui tient. @return ce qui reste */
    static ItemStack insert(IItemHandler target, ItemStack stack, boolean simulate) {
        return ItemHandlerHelper.insertItemStacked(target, stack, simulate);
    }

    /** Prend des objets d'une seule sorte. @return ce qui a été pris, vide s'il n'y a rien */
    static ItemStack extract(IItemHandler source, Predicate<ItemStack> filter, int limit, boolean simulate) {
        for (int slot = 0; slot < source.getSlots(); slot++) {
            if (!filter.test(source.getStackInSlot(slot))) {
                continue;
            }
            ItemStack taken = source.extractItem(slot, Math.min(limit, liftLimit(source.getStackInSlot(slot))),
                    simulate);
            if (!taken.isEmpty()) {
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }
}
