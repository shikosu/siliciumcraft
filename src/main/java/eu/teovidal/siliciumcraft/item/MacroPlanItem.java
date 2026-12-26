package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Plan d'une puce à structure régulière (RAM, ROM ou processeur de référence). Il remplace le plan logique
 * dans toute la chaîne du silicium. L'établi logique l'écrit, d'après les inventions du joueur.
 */
public class MacroPlanItem extends Item {

    public static final String BLANK_KEY = "tooltip.siliciumcraft.macro_plan.blank";
    public static final String GATE_KEY = "tooltip.siliciumcraft.macro_plan.gate";

    public MacroPlanItem(Properties properties) {
        super(properties);
    }

    public static String kindKey(MacroKind kind) {
        return "macro.siliciumcraft." + kind.name().toLowerCase(Locale.ROOT);
    }

    /** @return la clé du nom d'une puce de cette sorte */
    public static String chipNameKey(MacroKind kind) {
        return "item.siliciumcraft.chip." + kind.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        MacroSpec macro = stack.get(ModDataComponents.MACRO);
        if (macro == null) {
            SiliconTooltips.add(tooltip, BLANK_KEY);
            return;
        }
        tooltip.add(Component.translatable(kindKey(macro.kind())).withStyle(ChatFormatting.AQUA));
        if (macro.kind() == MacroKind.CPU) {
            Locale locale = Locale.forLanguageTag(
                    Language.getInstance().getOrDefault(InventionSheetItem.NUMBER_LOCALE_KEY));
            SiliconTooltips.add(tooltip, GATE_KEY,
                    EngineeringFormat.formatFine(macro.gateDelayPs() * 1.0e-12, "s", locale));
        }
    }
}
