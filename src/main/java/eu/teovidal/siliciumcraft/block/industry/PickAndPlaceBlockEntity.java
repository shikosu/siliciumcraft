package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Placeuse : pose les composants de surface sur un panneau couvert de pâte, depuis des bobines. Les composants
 * traversants viennent après la refusion, à l'inséreuse.
 *
 * <p>Une puce de 40 broches au plus existe en deux boîtiers, et le plan ne dit pas lequel : le joueur règle ici
 * s'il les donne en QFP à la placeuse, ou en DIP à l'inséreuse. Le panneau en garde la trace.
 */
final class PickAndPlaceBlockEntity extends MountingMachineBlockEntity {

    /** Composants posés par tick à puissance nominale : 40 par seconde. */
    private static final double PARTS_PER_TICK = 2.0;
    /** Durée minimale d'un panneau, en ticks (2 s). */
    private static final double MIN_TICKS = 40;

    private static final String SMALL_CHIPS_KEY = "small_chips_in_dip";

    private boolean smallChipsInDip;

    PickAndPlaceBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    boolean passes(ItemStack panel) {
        return isThroughHoleOnly(panel);
    }

    @Override
    double partsPerTick() {
        return PARTS_PER_TICK;
    }

    @Override
    double minTicks() {
        return MIN_TICKS;
    }

    @Override
    boolean smallChipsInDip(ItemStack panel) {
        return smallChipsInDip;
    }

    @Override
    public boolean isLeavingSmallChips() {
        return smallChipsInDip;
    }

    @Override
    public void toggleSmallChips() {
        smallChipsInDip = !smallChipsInDip;
        contentsChanged();
    }

    /** Les bobines vides sortent même à l'arrêt : sinon, une sortie vidée trop tard laisserait des chargeurs pris. */
    @Override
    AssemblyStatus work() {
        returnEmptyReels();
        return super.work();
    }

    /** Sort les bobines vides des chargeurs. Celles qui ne tiennent pas dans la sortie y restent en attendant. */
    private void returnEmptyReels() {
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            ItemStack stack = stack(slot);
            if (stack.is(ModItems.EMPTY_REEL.get()) && fits(kind().wasteSlot(), stack)) {
                store(kind().wasteSlot(), stack);
                items().setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    @Override
    AssemblyStatus check(ItemStack panel, Plan plan) {
        return AssemblyStatus.READY;
    }

    @Override
    ItemStack result(ItemStack panel, Plan plan, boolean smallChipsInDip) {
        ItemStack result = panel.transmuteCopy(ModItems.POPULATED_PANEL, 1);
        plan.design().ifPresent(design -> BoardStacks.write(result, design));
        if (smallChipsInDip && Mounting.hasSmallChips(plan.parts())) {
            result.set(ModDataComponents.SMALL_CHIPS_IN_DIP, true);
        }
        return result;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(SMALL_CHIPS_KEY, smallChipsInDip);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        smallChipsInDip = tag.getBoolean(SMALL_CHIPS_KEY);
    }
}
