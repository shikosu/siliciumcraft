package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.sim.board.Mounting;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Composant électronique. Son infobulle dit comment une ligne de montage le pose. */
public class ComponentItem extends Item {

    public static final String THROUGH_HOLE_KEY = "tooltip.siliciumcraft.component.through_hole";
    public static final String SURFACE_KEY = "tooltip.siliciumcraft.component.surface";

    public ComponentItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        boolean throughHole = Mounting.isThroughHole(BuiltInRegistries.ITEM.getKey(this).getPath());
        tooltip.add(Component.translatable(throughHole ? THROUGH_HOLE_KEY : SURFACE_KEY)
                .withStyle(ChatFormatting.GRAY));
    }
}
