package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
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

    private static final String SOLDERED_KEY = "soldered";

    /** Composants déjà soudés sur la carte en cours, par identifiant de type. */
    private final Map<String, Integer> soldered = new TreeMap<>();

    public SolderingStationBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return nombre de composants de ce type déjà soudés sur la carte en cours */
    public int soldered(String kindId) {
        return soldered.getOrDefault(kindId, 0);
    }

    /**
     * Soude un composant à la fois : il quitte son emplacement quand il est soudé, on peut donc
     * recharger en cours de route.
     */
    @Override
    MachineStatus work() {
        DesignRef ref = stack(MachineKind.BOARD_SLOT).get(ModDataComponents.DESIGN_REF);
        Plan current = plan();
        // Plaque ou plan retiré ou remplacé : les composants déjà soudés sont rendus.
        if (!soldered.isEmpty() && (ref == null || current == null || !ref.fingerprint().equals(job)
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
        Bom bom = current.bom();
        if (bom == null) {
            refusal = current.bomRefusal();
            return MachineStatus.REFUSED;
        }
        keepJob(current.fingerprint());

        BoardDesign design = current.design().get();
        ItemStack result = ModItems.PCB.toStack();
        BoardStacks.write(result, design);
        if (!design.name().isBlank()) {
            result.set(DataComponents.ITEM_NAME, Component.literal(design.name()));
        }
        if (!fitsOutput(List.of(result))) {
            return MachineStatus.OUTPUT_FULL;
        }

        int needed = bom.counts().values().stream().mapToInt(Integer::intValue).sum();
        int done = soldered.values().stream().mapToInt(Integer::intValue).sum();
        duration = Math.max(kind().durationTicks(), (double) needed * TICKS_PER_COMPONENT);
        double perComponent = needed == 0 ? duration : duration / needed;
        if (done < needed && componentSlot(bom) < 0) {
            progress = Math.min(progress, perComponent * done);
            return MachineStatus.MISSING;
        }
        double speed = speed();
        progress += speed;
        setChanged();
        while (done < needed && progress + EPSILON_TICKS >= perComponent * (done + 1)) {
            int slot = componentSlot(bom);
            if (slot < 0) {
                progress = perComponent * done;
                break;
            }
            String id = componentId(stack(slot));
            items().extractItem(slot, 1, false);
            soldered.merge(id, 1, Integer::sum);
            done++;
        }
        if (done >= needed && progress + EPSILON_TICKS >= duration) {
            items().extractItem(MachineKind.BOARD_SLOT, 1, false);
            output(List.of(result));
            soldered.clear();
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /** @return un emplacement contenant un composant qu'il reste à souder, ou -1 */
    private int componentSlot(Bom bom) {
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            String id = componentId(stack(slot));
            if (!stack(slot).isEmpty() && soldered(id) < bom.counts().getOrDefault(id, 0)) {
                return slot;
            }
        }
        return -1;
    }

    /** Les identifiants des items de composants sont ceux des types de la nomenclature. */
    private static String componentId(ItemStack stack) {
        return stack.getItemHolder().unwrapKey().map(key -> key.location().getPath()).orElse("");
    }

    @Override
    public Map<String, Integer> requiredComponents() {
        Plan current = plan();
        return current == null || current.bom() == null ? Map.of() : current.bom().counts();
    }

    @Override
    public int ownedComponents(String kindId) {
        int owned = soldered(kindId);
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            if (componentId(stack(slot)).equals(kindId)) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
    }

    /** Remet les composants soudés dans les emplacements ; le surplus tombe au sol. */
    private void refundSoldered() {
        IItemHandler slots = new RangedWrapper(items(), kind().inputSlots(), kind().outputSlot());
        Map<String, Integer> refunded = Map.copyOf(soldered);
        soldered.clear();
        resetJob();
        refunded.forEach((id, count) -> ModItems.forComponent(id).ifPresent(item ->
                drop(ItemHandlerHelper.insertItemStacked(slots, new ItemStack(item, count), false))));
    }

    @Override
    void dropContents() {
        super.dropContents();
        soldered.forEach((id, count) -> ModItems.forComponent(id)
                .ifPresent((Item item) -> drop(new ItemStack(item, count))));
        soldered.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag counts = new CompoundTag();
        soldered.forEach(counts::putInt);
        tag.put(SOLDERED_KEY, counts);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        soldered.clear();
        CompoundTag counts = tag.getCompound(SOLDERED_KEY);
        for (String id : counts.getAllKeys()) {
            if (counts.getInt(id) > 0) {
                soldered.put(id, Math.min(Bom.MAX_COUNT, counts.getInt(id)));
            }
        }
    }
}
