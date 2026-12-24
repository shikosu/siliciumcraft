package eu.teovidal.siliciumcraft.datagen;

import java.util.Set;

import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

/** Butins : chaque bloc du mod se récupère lui-même quand on le casse. */
class ModBlockLootProvider extends BlockLootSubProvider {

    ModBlockLootProvider(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    @Override
    protected void generate() {
        ModBlocks.all().forEach(this::dropSelf);
        dropWithDesign(ModBlocks.PCB.get());
        dropWithCharge(ModBlocks.LEAD_BATTERY.get());
        for (AssemblyMachineBlock machine : ModBlocks.assemblyMachines()) {
            dropFirstCell(machine);
        }
    }

    /** Une machine de plusieurs cases ne se récupère qu'une fois : par la première, comme un lit. */
    private void dropFirstCell(AssemblyMachineBlock machine) {
        add(machine, LootTable.lootTable().withPool(applyExplosionCondition(machine,
                LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F)).add(LootItem.lootTableItem(machine)
                        .when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(machine)
                                .setProperties(StatePropertiesPredicate.Builder.properties()
                                        .hasProperty(AssemblyMachineBlock.PART, 0)))))));
    }

    /** L'accumulateur récupéré garde sa charge et son couplage. */
    private void dropWithCharge(Block block) {
        add(block, LootTable.lootTable().withPool(applyExplosionCondition(block,
                LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F)).add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                .include(ModDataComponents.ACCUMULATOR.get()))))));
    }

    /** La carte récupérée garde son plan et son brochage. */
    private void dropWithDesign(Block block) {
        add(block, LootTable.lootTable().withPool(applyExplosionCondition(block,
                LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F)).add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                .include(ModDataComponents.LOGIC.get())
                                .include(ModDataComponents.SCHEMATIC.get())
                                .include(ModDataComponents.PINOUT.get()))))));
    }

    /** Le générateur vérifie que chacun de ces blocs a bien un butin. */
    @Override
    protected Iterable<Block> getKnownBlocks() {
        return ModBlocks.all();
    }
}
