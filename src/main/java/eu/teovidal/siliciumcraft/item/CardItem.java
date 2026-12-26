package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.computer.CardKind;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Carte d'un châssis. Vierge, elle attend ses puces : on les monte dans la grille de fabrication. */
public class CardItem extends Item {

    public static final String BLANK_KEY = "tooltip.siliciumcraft.card.blank";
    public static final String CHIPS_KEY = "tooltip.siliciumcraft.card.chips";
    public static final String CAPACITY_KEY = "tooltip.siliciumcraft.card.capacity";
    public static final String DISMOUNT_KEY = "tooltip.siliciumcraft.card.dismount";

    private final CardKind kind;

    public CardItem(CardKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public CardKind kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (kind.chips() == 0) {
            return;
        }
        List<ItemStack> chips = CardStacks.chips(stack);
        if (chips.isEmpty()) {
            SiliconTooltips.add(tooltip, BLANK_KEY, kind.chips());
        } else {
            SiliconTooltips.add(tooltip, CHIPS_KEY, chips.size(), chips.getFirst().getHoverName());
            CardStacks.chip(chips.getFirst())
                    .ifPresent(chip -> SiliconTooltips.addDetail(tooltip, SiliconTooltips.TIER_KEY, chip.key().tier().name()));
            int bytes = CardStacks.content(stack).map(ComputerAssembler::memoryBytes).orElse(0);
            if (bytes > 0) {
                SiliconTooltips.add(tooltip, CAPACITY_KEY, size(bytes));
            }
            SiliconTooltips.add(tooltip, DISMOUNT_KEY);
        }
        BlobRef program = stack.get(ModDataComponents.PROGRAM);
        if (program != null) {
            ProgramTapeItem.addProgram(tooltip, program);
        }
    }

    /** @return « 512 o », « 16 Kio » ou « 1 Mio » */
    public static Component size(int bytes) {
        String unit = bytes >= 1 << 20 ? "mib" : bytes >= 1 << 10 ? "kib" : "bytes";
        double value = bytes >= 1 << 20 ? bytes / (double) (1 << 20) : bytes >= 1 << 10 ? bytes / (double) (1 << 10) : bytes;
        String number = value == Math.rint(value) ? Long.toString((long) value)
                : String.format(Locale.ROOT, "%.1f", value);
        return Component.translatable("tooltip.siliciumcraft.size." + unit, number);
    }
}
