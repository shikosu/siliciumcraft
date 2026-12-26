package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Inséreuse : enfile les pattes des composants traversants (relais, transformateurs, tubes, puces DIP) dans les
 * trous du panneau. Ils y sont en vrac, sans bobine.
 *
 * <p>Elle vient après la refusion. Une carte qui n'a que des composants traversants se passe de pâte et de four :
 * son panneau percé arrive ici directement. Un panneau qui n'en a aucun passe sans être touché, pour que les deux
 * sortes de cartes partagent la même ligne.
 */
final class InserterBlockEntity extends MountingMachineBlockEntity {

    /** Composants insérés par tick à puissance nominale : 20 par seconde, deux fois moins que la placeuse. */
    private static final double PARTS_PER_TICK = 1.0;
    /** Durée minimale d'un panneau, en ticks (2 s). */
    private static final double MIN_TICKS = 40;

    InserterBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    double partsPerTick() {
        return PARTS_PER_TICK;
    }

    @Override
    double minTicks() {
        return MIN_TICKS;
    }

    /** Un plan sans panneau, ou un panneau percé, n'est jamais passé par la placeuse : tout reste à insérer. */
    @Override
    boolean smallChipsInDip(ItemStack panel) {
        return panel.isEmpty() || panel.is(ModItems.DRILLED_PANEL.get()) || isMarkedDip(panel);
    }

    @Override
    AssemblyStatus check(ItemStack panel, Plan plan) {
        return panel.is(ModItems.DRILLED_PANEL.get()) && !Mounting.surface(plan.parts(), true).isEmpty()
                ? AssemblyStatus.SURFACE_PARTS : AssemblyStatus.READY;
    }

    @Override
    ItemStack result(ItemStack panel, Plan plan, boolean smallChipsInDip) {
        if (!panel.is(ModItems.DRILLED_PANEL.get()) && kind().share(plan.parts(), smallChipsInDip).isEmpty()) {
            return panel.copyWithCount(1);
        }
        ItemStack result = panel.transmuteCopy(ModItems.INSERTED_PANEL, 1);
        plan.design().ifPresent(design -> BoardStacks.write(result, design));
        return result;
    }
}
