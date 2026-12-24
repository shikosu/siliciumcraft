package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/** Tags d'items du mod. */
class ModItemTagsProvider extends ItemTagsProvider {

    /** @param blockTags contenu des tags de blocs, exigé par le jeu pour les copies bloc → item */
    ModItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                        CompletableFuture<TagLookup<Block>> blockTags, @Nullable ExistingFileHelper existingFiles) {
        super(output, registries, blockTags, SiliciumCraft.MODID, existingFiles);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        tag(ModTags.N_DOPANTS).add(Items.BONE_MEAL);
        tag(ModTags.P_DOPANTS).add(Items.CLAY_BALL);
        // Façade en aluminium : le mod n'a pas cet item, la tôle de fer en tient lieu.
        tag(ModTags.RACK_FACEPLATES).add(Items.IRON_INGOT)
                .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "ingots/aluminum"));
    }
}
