package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Panneau gravé : son infobulle dit de quel plan il vient et combien de cartes il porte. */
public class PanelItem extends DesignedPlateItem {

    public static final String BOARDS_KEY = "tooltip.siliciumcraft.panel.boards";
    public static final String ORDER_KEY = "tooltip.siliciumcraft.panel.order";

    public PanelItem(Properties properties) {
        super(properties);
    }

    /**
     * Marque un panneau du plan qu'on y grave : son nom, le nombre de cartes, et s'il se passe de pâte à braser.
     *
     * @param plan un plan sans défaut
     */
    public static ItemStack withPlan(ItemStack panel, Plan plan) {
        panel.set(ModDataComponents.DESIGN_REF, new DesignRef(plan.design().orElseThrow().name(), plan.fingerprint()));
        panel.set(ModDataComponents.BOARDS, PanelLayout.boards(plan.parts().total()));
        if (Mounting.surface(plan.parts(), false).isEmpty()) {
            panel.set(ModDataComponents.THROUGH_HOLE_ONLY, true);
        }
        return panel;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        Integer boards = stack.get(ModDataComponents.BOARDS);
        if (boards != null) {
            tooltip.add(Component.translatable(BOARDS_KEY, boards).withStyle(ChatFormatting.GRAY));
        }
        if (stack.has(ModDataComponents.ORDER)) {
            tooltip.add(Component.translatable(ORDER_KEY).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
