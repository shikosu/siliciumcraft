package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Puce en boîtier : son infobulle donne son plan et ses caractéristiques. */
public class ChipItem extends Item {

    public static final String TRANSISTORS_KEY = "tooltip.siliciumcraft.chip.transistors";
    public static final String PINS_KEY = "tooltip.siliciumcraft.chip.pins";
    public static final String ACCESS_KEY = "tooltip.siliciumcraft.chip.access";
    public static final String CLOCK_KEY = "tooltip.siliciumcraft.chip.clock";

    public ChipItem(Properties properties) {
        super(properties);
    }

    /** RAM, ROM et processeur partagent cet item : le nom dit laquelle on tient. */
    @Override
    public String getDescriptionId(ItemStack stack) {
        MacroSpec macro = stack.get(ModDataComponents.MACRO);
        return macro == null ? super.getDescriptionId(stack) : MacroPlanItem.chipNameKey(macro.kind());
    }

    private static final String PACKAGE_PREFIX = "tooltip.siliciumcraft.chip.package.";

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        if (chip != null) {
            MacroSpec macro = stack.get(ModDataComponents.MACRO);
            if (macro != null) {
                addMacro(tooltip, macro, chip.key().tier());
            } else {
                LogicDesign design = stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY);
                SiliconTooltips.addDesign(tooltip, design.sheet().name(), chip.key().tier());
            }
            SiliconTooltips.add(tooltip, TRANSISTORS_KEY, chip.transistors());
            SiliconTooltips.add(tooltip, PINS_KEY, chip.pins());
            tooltip.add(Component.translatable(PACKAGE_PREFIX + chip.box().name().toLowerCase(Locale.ROOT))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** Capacité et temps d'accès d'une mémoire, fréquence du processeur. */
    private static void addMacro(List<Component> tooltip, MacroSpec macro, Lithography tier) {
        Locale locale = Locale.forLanguageTag(
                Language.getInstance().getOrDefault(InventionSheetItem.NUMBER_LOCALE_KEY));
        SiliconTooltips.add(tooltip, SiliconTooltips.TIER_KEY, tier.name());
        if (macro.kind() == MacroKind.CPU) {
            double periodPs = macro.cpu(tier).timing().periodPs(0, 0);
            SiliconTooltips.add(tooltip, CLOCK_KEY, EngineeringFormat.format(1.0e12 / periodPs, "Hz", locale));
        } else {
            SiliconTooltips.add(tooltip, CardItem.CAPACITY_KEY, CardItem.size(macro.bytes(tier)));
            SiliconTooltips.add(tooltip, ACCESS_KEY,
                    EngineeringFormat.formatFine(macro.accessPs(tier) * 1.0e-12, "s", locale));
        }
    }
}
