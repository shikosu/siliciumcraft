package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Plaque gravée ou percée : son infobulle dit de quel plan elle porte le tracé. */
public class DesignedPlateItem extends Item {

    public static final String DESIGN_KEY = "tooltip.siliciumcraft.plate.design";
    public static final String UNNAMED_KEY = "tooltip.siliciumcraft.plate.unnamed";

    public DesignedPlateItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        DesignRef ref = stack.get(ModDataComponents.DESIGN_REF);
        if (ref != null) {
            Component name = ref.name().isBlank()
                    ? Component.translatable(UNNAMED_KEY) : Component.literal(ref.name());
            tooltip.add(Component.translatable(DESIGN_KEY, name).withStyle(ChatFormatting.GRAY));
        }
    }
}
