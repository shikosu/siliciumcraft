package eu.teovidal.siliciumcraft.registry;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Matériaux d'armure. Depuis la 1.21, un {@link ArmorMaterial} est un objet enregistré : protection,
 * son d'équipement et textures portées.
 */
public final class ModArmorMaterials {

    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, SiliciumCraft.MODID);

    /** Tissu de salle blanche : aucune protection. Textures portées du cuir, en attendant les vraies. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> CLEAN_SUIT = MATERIALS.register("clean_suit",
            () -> new ArmorMaterial(Map.of(), 0, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY,
                    List.of(new ArmorMaterial.Layer(ResourceLocation.withDefaultNamespace("leather"))), 0.0F, 0.0F));

    private ModArmorMaterials() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod. */
    public static void register(IEventBus modEventBus) {
        MATERIALS.register(modEventBus);
    }
}
