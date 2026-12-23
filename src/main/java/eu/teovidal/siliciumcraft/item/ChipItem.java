package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Puce en boîtier : son infobulle donne son plan et ses caractéristiques. */
public class ChipItem extends Item {

    public static final String TRANSISTORS_KEY = "tooltip.siliciumcraft.chip.transistors";
    public static final String PINS_KEY = "tooltip.siliciumcraft.chip.pins";

    public ChipItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        if (chip != null) {
            LogicDesign design = stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY);
            SiliconTooltips.addDesign(tooltip, design.sheet().name(), chip.key().tier());
            SiliconTooltips.add(tooltip, TRANSISTORS_KEY, chip.transistors());
            SiliconTooltips.add(tooltip, PINS_KEY, chip.pins());
        }
    }
}
