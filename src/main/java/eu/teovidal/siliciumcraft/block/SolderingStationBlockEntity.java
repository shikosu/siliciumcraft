package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Map;


import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.fabrication.MountedParts;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

/**
 * Station de soudure : plaque percée + plan + composants → carte. Seule machine qui consomme ses matières
 * en cours de route : une grosse carte en demande plus que ses emplacements n'en contiennent.
 */
public class SolderingStationBlockEntity extends MachineBlockEntity {

    /** Durée de soudure d'un composant à puissance nominale, en ticks (0,1 s). */
    private static final int TICKS_PER_COMPONENT = 2;

    /** Pièces déjà soudées sur la carte en cours. */
    private final MountedParts mounted = new MountedParts();

    public SolderingStationBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return nombre de composants de ce type déjà soudés sur la carte en cours */
    public int soldered(String kindId) {
        return mounted.count(kindId);
    }

    /** @return nombre de ces puces déjà soudées sur la carte en cours */
    public int soldered(ChipKey key) {
        return mounted.count(key);
    }

    /**
     * Soude une pièce à la fois : elle quitte son emplacement quand il est soudé, on peut donc
     * recharger en cours de route.
     */
    @Override
    MachineStatus work() {
        DesignRef ref = stack(MachineKind.BOARD_SLOT).get(ModDataComponents.DESIGN_REF);
        Plan current = plan();
        // Plaque ou plan retiré ou remplacé : les composants déjà soudés sont rendus.
        if (mounted.total() > 0 && (ref == null || current == null || !ref.fingerprint().equals(job)
                || !current.fingerprint().equals(job))) {
            refundSoldered();
        }
        if (ref == null || stack(MachineKind.SECOND_SLOT).isEmpty()) {
            resetJob();
            return MachineStatus.IDLE;
        }
        if (current == null || current.design().isEmpty()) {
            resetJob();
            return current == null ? MachineStatus.BLANK_PLAN : MachineStatus.BAD_PLAN;
        }
        if (!current.fingerprint().equals(ref.fingerprint())) {
            resetJob();
            return MachineStatus.MISMATCH;
        }
        PartsList parts = current.parts();
        if (parts == null) {
            refusal = current.partsRefusal();
            return MachineStatus.REFUSED;
        }
        keepJob(current.fingerprint());

        ItemStack result = BoardStacks.card(current.design().get(), 1);
        if (!fitsOutput(List.of(result))) {
            return MachineStatus.OUTPUT_FULL;
        }

        int needed = parts.total();
        int done = mounted.total();
        duration = Math.max(kind().durationTicks(), (double) needed * TICKS_PER_COMPONENT);
        double perComponent = needed == 0 ? duration : duration / needed;
        if (done < needed && componentSlot(parts) < 0) {
            progress = Math.min(progress, perComponent * done);
            return MachineStatus.MISSING;
        }
        double speed = speed();
        progress += speed;
        setChanged();
        while (done < needed && progress + EPSILON_TICKS >= perComponent * (done + 1)) {
            int slot = componentSlot(parts);
            if (slot < 0) {
                progress = perComponent * done;
                break;
            }
            mounted.add(items().extractItem(slot, 1, false), 1);
            done++;
        }
        if (done >= needed && progress + EPSILON_TICKS >= duration) {
            items().extractItem(MachineKind.BOARD_SLOT, 1, false);
            output(List.of(result));
            mounted.clear();
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /** @return un emplacement contenant une pièce qu'il reste à souder, ou -1 */
    private int componentSlot(PartsList parts) {
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            ItemStack stack = stack(slot);
            if (!stack.isEmpty() && mounted.missing(parts, 1, stack) > 0) {
                return slot;
            }
        }
        return -1;
    }

    @Override
    public Map<String, Integer> requiredComponents() {
        Plan current = plan();
        return current == null || current.parts() == null ? Map.of() : current.parts().discrete().counts();
    }

    @Override
    public List<PartsList.Chips> requiredChips() {
        Plan current = plan();
        return current == null || current.parts() == null ? List.of() : current.parts().chips();
    }

    @Override
    public int ownedChips(ChipKey key) {
        int owned = soldered(key);
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            if (key.equals(MountedParts.chipKey(stack(slot)))) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
    }

    @Override
    public int ownedComponents(String kindId) {
        int owned = soldered(kindId);
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            if (MountedParts.componentId(stack(slot)).equals(kindId)) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
    }

    /** Remet les pièces soudées dans les emplacements ; le surplus tombe au sol. */
    private void refundSoldered() {
        IItemHandler slots = new RangedWrapper(items(), kind().inputSlots(), kind().outputSlot());
        List<ItemStack> refunded = mounted.takeAll();
        resetJob();
        refunded.forEach(stack -> drop(ItemHandlerHelper.insertItemStacked(slots, stack, false)));
    }

    @Override
    void dropContents() {
        super.dropContents();
        mounted.takeAll().forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        mounted.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mounted.load(tag, registries);
    }
}
