package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Filtre d'un aiguillage, d'un capteur ou d'un bras. Il compare l'objet, sans son nom ni son contenu ; deux
 * exceptions, car le même objet y recouvre des choses différentes : le composant d'une bobine, et le circuit
 * et le boîtier d'une puce.
 */
final class ItemFilter {

    private ItemFilter() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le filtre à retenir pour reconnaître cet objet ; vide pour une pile vide */
    static ItemStack of(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack filter = new ItemStack(stack.getItem());
        filter.set(ModDataComponents.REEL, stack.get(ModDataComponents.REEL));
        filter.set(ModDataComponents.SILICON_CHIP, stack.get(ModDataComponents.SILICON_CHIP));
        return filter;
    }

    static boolean matches(ItemStack filter, ItemStack stack) {
        if (!ItemStack.isSameItem(filter, stack)) {
            return false;
        }
        SiliconChip chip = filter.get(ModDataComponents.SILICON_CHIP);
        return Objects.equals(reelItem(filter), reelItem(stack))
                && (chip == null || chip.equals(stack.get(ModDataComponents.SILICON_CHIP)));
    }

    private static Item reelItem(ItemStack stack) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content == null ? null : content.item();
    }
}
