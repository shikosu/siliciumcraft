package eu.teovidal.siliciumcraft.registry;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Tags d'items du mod ; leur contenu est écrit par la génération de données. */
public final class ModTags {

    /** Dopants de type N : la poudre d'os (phosphore). */
    public static final TagKey<Item> N_DOPANTS = item("dopants/n");
    /** Dopants de type P : la motte d'argile (aluminium). */
    public static final TagKey<Item> P_DOPANTS = item("dopants/p");

    /** Façades des modules de rack. */
    public static final TagKey<Item> RACK_FACEPLATES = item("rack_faceplates");

    private ModTags() {
        // Classe utilitaire : pas d'instance.
    }

    private static TagKey<Item> item(String path) {
        return ItemTags.create(ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, path));
    }
}
