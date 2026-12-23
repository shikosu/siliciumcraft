package eu.teovidal.siliciumcraft.cleanroom;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Combinaison de salle blanche : elle n'agit que portée en entier. */
final class CleanSuit {

    private CleanSuit() {
        // Classe utilitaire : pas d'instance.
    }

    static boolean isComplete(LivingEntity wearer) {
        return wearer.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CLEAN_SUIT_HOOD.get())
                && wearer.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.CLEAN_SUIT_JACKET.get())
                && wearer.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.CLEAN_SUIT_TROUSERS.get())
                && wearer.getItemBySlot(EquipmentSlot.FEET).is(ModItems.CLEAN_SUIT_BOOTS.get());
    }
}
