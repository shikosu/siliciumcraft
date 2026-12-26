package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.cleanroom.WorldProbe;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Tags de blocs. Un tag est une étiquette posée sur des blocs, lue par le jeu et par les
 * autres mods : {@code minecraft:mineable/pickaxe} dit que la pioche est l'outil adapté. Il
 * est indispensable aux machines, qui ne donnent rien sans le bon outil.
 */
class ModBlockTagsProvider extends BlockTagsProvider {

    ModBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                         @Nullable ExistingFileHelper existingFiles) {
        super(output, registries, SiliciumCraft.MODID, existingFiles);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        var pickaxe = tag(BlockTags.MINEABLE_WITH_PICKAXE);
        ModBlocks.all().forEach(pickaxe::add);
        // Les vitres pleines sont déjà des blocs pleins ; le tag les nomme pour les datapacks.
        tag(WorldProbe.WALLS).addTag(Tags.Blocks.GLASS_BLOCKS);
    }
}
