package eu.teovidal.siliciumcraft.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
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
    private static final String CHIPS_KEY = "soldered_chips";
    private static final String ITEM_KEY = "item";
    private static final String COUNT_KEY = "count";

    /** Composants déjà soudés sur la carte en cours, par identifiant de type. */
    private final Map<String, Integer> soldered = new TreeMap<>();
    /** Puces déjà soudées. On garde l'item entier : il porte son plan, et il faut pouvoir le rendre. */
    private final List<ItemStack> solderedChips = new ArrayList<>();

    public SolderingStationBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return nombre de composants de ce type déjà soudés sur la carte en cours */
    public int soldered(String kindId) {
        return soldered.getOrDefault(kindId, 0);
    }

    /** @return nombre de ces puces déjà soudées sur la carte en cours */
    public int soldered(ChipKey key) {
        return count(solderedChips, key);
    }

    private static int count(List<ItemStack> stacks, ChipKey key) {
        return stacks.stream().filter(stack -> key.equals(chipKey(stack))).mapToInt(ItemStack::getCount).sum();
    }

    /** @return l'identité de la puce ; {@code null} si cet item n'en est pas une */
    @Nullable
    private static ChipKey chipKey(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip == null ? null : chip.key();
    }

    private int solderedCount() {
        return soldered.values().stream().mapToInt(Integer::intValue).sum()
                + solderedChips.stream().mapToInt(ItemStack::getCount).sum();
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
        if (solderedCount() > 0 && (ref == null || current == null || !ref.fingerprint().equals(job)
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

        BoardDesign design = current.design().get();
        ItemStack result = ModItems.PCB.toStack();
        BoardStacks.write(result, design);
        if (!design.name().isBlank()) {
            result.set(DataComponents.ITEM_NAME, Component.literal(design.name()));
        }
        if (!fitsOutput(List.of(result))) {
            return MachineStatus.OUTPUT_FULL;
        }

        int needed = parts.total();
        int done = solderedCount();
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
            solder(items().extractItem(slot, 1, false));
            done++;
        }
        if (done >= needed && progress + EPSILON_TICKS >= duration) {
            items().extractItem(MachineKind.BOARD_SLOT, 1, false);
            output(List.of(result));
            soldered.clear();
            solderedChips.clear();
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    private void solder(ItemStack part) {
        if (chipKey(part) == null) {
            soldered.merge(componentId(part), 1, Integer::sum);
            return;
        }
        for (ItemStack same : solderedChips) {
            if (ItemStack.isSameItemSameComponents(same, part)) {
                same.grow(1); // peut dépasser 64 : ce n'est pas une pile d'inventaire
                return;
            }
        }
        solderedChips.add(part);
    }

    /** @return un emplacement contenant une pièce qu'il reste à souder, ou -1 */
    private int componentSlot(PartsList parts) {
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            ItemStack stack = stack(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ChipKey key = chipKey(stack);
            boolean needed = key == null
                    ? soldered(componentId(stack)) < parts.discrete().counts().getOrDefault(componentId(stack), 0)
                    : parts.chips().stream().anyMatch(line -> line.key().equals(key) && soldered(key) < line.count());
            if (needed) {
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
            if (key.equals(chipKey(stack(slot)))) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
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

    /** Remet les pièces soudées dans les emplacements ; le surplus tombe au sol. */
    private void refundSoldered() {
        IItemHandler slots = new RangedWrapper(items(), kind().inputSlots(), kind().outputSlot());
        List<ItemStack> refunded = takeSoldered();
        resetJob();
        refunded.forEach(stack -> drop(ItemHandlerHelper.insertItemStacked(slots, stack, false)));
    }

    /** Vide la carte en cours. @return ce qui y était soudé */
    private List<ItemStack> takeSoldered() {
        List<ItemStack> parts = new ArrayList<>(solderedChips);
        soldered.forEach((id, count) -> ModItems.forComponent(id)
                .ifPresent(item -> parts.add(new ItemStack(item, count))));
        soldered.clear();
        solderedChips.clear();
        return parts;
    }

    @Override
    void dropContents() {
        super.dropContents();
        takeSoldered().forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag counts = new CompoundTag();
        soldered.forEach(counts::putInt);
        tag.put(SOLDERED_KEY, counts);
        ListTag chips = new ListTag();
        for (ItemStack chip : solderedChips) {
            CompoundTag line = new CompoundTag();
            line.put(ITEM_KEY, chip.copyWithCount(1).save(registries)); // le codec refuse plus de 99
            line.putInt(COUNT_KEY, chip.getCount());
            chips.add(line);
        }
        tag.put(CHIPS_KEY, chips);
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
        solderedChips.clear();
        ListTag chips = tag.getList(CHIPS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < chips.size(); i++) {
            int count = chips.getCompound(i).getInt(COUNT_KEY);
            ItemStack.parse(registries, chips.getCompound(i).getCompound(ITEM_KEY))
                    .filter(chip -> count > 0 && chipKey(chip) != null)
                    .ifPresent(chip -> solderedChips.add(chip.copyWithCount(Math.min(Bom.MAX_COUNT, count))));
        }
    }
}
