package eu.teovidal.siliciumcraft.datagen;

import java.util.Set;

import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;

/** Butins : chaque bloc du mod se récupère lui-même quand on le casse. */
class ModBlockLootProvider extends BlockLootSubProvider {

    ModBlockLootProvider(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    @Override
    protected void generate() {
        ModBlocks.all().forEach(this::dropSelf);
    }

    /** Le générateur vérifie que chacun de ces blocs a bien un butin. */
    @Override
    protected Iterable<Block> getKnownBlocks() {
        return ModBlocks.all();
    }
}
