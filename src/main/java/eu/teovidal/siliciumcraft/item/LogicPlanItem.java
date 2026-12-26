package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Plan logique : porte le circuit que le joueur édite à l'établi logique. */
public class LogicPlanItem extends Item {

    public static final String PARTS_KEY = "tooltip.siliciumcraft.logic_plan.parts";
    public static final String CHIPS_KEY = "tooltip.siliciumcraft.logic_plan.chips";

    public LogicPlanItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        LogicDesign design = stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY);
        if (!design.sheet().name().isEmpty()) {
            tooltip.add(Component.literal(design.sheet().name()).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable(PARTS_KEY, design.sheet().parts().size())
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(CHIPS_KEY, design.chips().size()).withStyle(ChatFormatting.GRAY));
    }
}
