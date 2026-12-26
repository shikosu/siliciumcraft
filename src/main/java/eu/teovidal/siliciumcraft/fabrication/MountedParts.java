package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Pièces déjà montées sur la carte ou le panneau en cours. Elles ont quitté leur emplacement, mais il faut
 * pouvoir les rendre si le travail est abandonné.
 */
public final class MountedParts {

    private static final String SOLDERED_KEY = "soldered";
    private static final String CHIPS_KEY = "soldered_chips";
    private static final String ITEM_KEY = "item";
    private static final String COUNT_KEY = "count";

    /** Composants, par identifiant de type. */
    private final Map<String, Integer> discrete = new TreeMap<>();
    /** Puces. On garde l'item entier : il porte son plan. Une pile peut dépasser 64. */
    private final List<ItemStack> chips = new ArrayList<>();

    /** @return l'identité de la puce ; {@code null} si cet item n'en est pas une */
    @Nullable
    public static ChipKey chipKey(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip == null ? null : chip.key();
    }

    /** Les identifiants des items de composants sont ceux des types de la nomenclature. */
    public static String componentId(ItemStack stack) {
        return stack.getItemHolder().unwrapKey().map(key -> key.location().getPath()).orElse("");
    }

    public int count(String kindId) {
        return discrete.getOrDefault(kindId, 0);
    }

    public int count(ChipKey key) {
        return chips.stream().filter(stack -> key.equals(chipKey(stack))).mapToInt(ItemStack::getCount).sum();
    }

    public int total() {
        return discrete.values().stream().mapToInt(Integer::intValue).sum()
                + chips.stream().mapToInt(ItemStack::getCount).sum();
    }

    /**
     * @param copies nombre de cartes à garnir ensemble
     * @return combien de pièces comme celle-ci il reste à monter
     */
    public int missing(PartsList parts, int copies, ItemStack part) {
        ChipKey key = chipKey(part);
        if (key == null) {
            String id = componentId(part);
            return parts.discrete().counts().getOrDefault(id, 0) * copies - count(id);
        }
        return parts.chips().stream().filter(line -> line.key().equals(key))
                .mapToInt(line -> line.count() * copies - count(key)).findFirst().orElse(0);
    }

    /** Monte des pièces identiques. */
    public void add(ItemStack part, int count) {
        if (chipKey(part) == null) {
            discrete.merge(componentId(part), count, Integer::sum);
            return;
        }
        for (ItemStack same : chips) {
            if (ItemStack.isSameItemSameComponents(same, part)) {
                same.grow(count);
                return;
            }
        }
        chips.add(part.copyWithCount(count));
    }

    public void clear() {
        discrete.clear();
        chips.clear();
    }

    /** Démonte tout. @return les pièces, en piles qui peuvent dépasser 64 */
    public List<ItemStack> takeAll() {
        List<ItemStack> parts = new ArrayList<>(chips);
        discrete.forEach((id, count) -> ModItems.forComponent(id)
                .ifPresent(item -> parts.add(new ItemStack(item, count))));
        clear();
        return parts;
    }

    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag counts = new CompoundTag();
        discrete.forEach(counts::putInt);
        tag.put(SOLDERED_KEY, counts);
        ListTag list = new ListTag();
        for (ItemStack chip : chips) {
            CompoundTag line = new CompoundTag();
            line.put(ITEM_KEY, chip.copyWithCount(1).save(registries)); // le codec refuse plus de 99
            line.putInt(COUNT_KEY, chip.getCount());
            list.add(line);
        }
        tag.put(CHIPS_KEY, list);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        clear();
        CompoundTag counts = tag.getCompound(SOLDERED_KEY);
        for (String id : counts.getAllKeys()) {
            if (counts.getInt(id) > 0) {
                discrete.put(id, Math.min(Bom.MAX_COUNT, counts.getInt(id)));
            }
        }
        ListTag list = tag.getList(CHIPS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            int count = list.getCompound(i).getInt(COUNT_KEY);
            ItemStack.parse(registries, list.getCompound(i).getCompound(ITEM_KEY))
                    .filter(chip -> count > 0 && chipKey(chip) != null)
                    .ifPresent(chip -> chips.add(chip.copyWithCount(Math.min(Bom.MAX_COUNT, count))));
        }
    }
}
