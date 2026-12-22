package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Plan électronique : porte le schéma que le joueur édite à l'établi. */
public class SchematicPlanItem extends Item {

    public static final String PARTS_KEY = "tooltip.siliciumcraft.plan.parts";

    public SchematicPlanItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        SchematicDesign design = stack.getOrDefault(ModDataComponents.SCHEMATIC, SchematicDesign.EMPTY);
        if (!design.name().isEmpty()) {
            tooltip.add(Component.literal(design.name()).withStyle(ChatFormatting.AQUA));
        }
        // Les broches et la masse ne sont pas des composants ; un type inconnu est compté.
        long parts = design.parts().stream()
                .filter(part -> ComponentCatalog.find(part.kind()).map(kind -> !kind.role().isLabel()).orElse(true))
                .count();
        tooltip.add(Component.translatable(PARTS_KEY, parts).withStyle(ChatFormatting.GRAY));
    }
}
