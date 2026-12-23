package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Jeu de masques : son infobulle dit de quel plan et pour quelle finesse de gravure. */
public class MaskSetItem extends Item {

    public static final String COUNT_KEY = "tooltip.siliciumcraft.mask_set.count";

    public MaskSetItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        MaskSet masks = stack.get(ModDataComponents.MASKS);
        if (masks != null) {
            SiliconTooltips.addDesign(tooltip, masks.design().name(), masks.tier());
            SiliconTooltips.add(tooltip, COUNT_KEY, masks.tier().steps().size());
        }
    }
}
