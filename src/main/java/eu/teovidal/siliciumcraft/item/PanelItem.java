package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Panneau gravé : son infobulle dit de quel plan il vient et combien de cartes il porte. */
public class PanelItem extends DesignedPlateItem {

    public static final String BOARDS_KEY = "tooltip.siliciumcraft.panel.boards";

    public PanelItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        Integer boards = stack.get(ModDataComponents.BOARDS);
        if (boards != null) {
            tooltip.add(Component.translatable(BOARDS_KEY, boards).withStyle(ChatFormatting.GRAY));
        }
    }
}
