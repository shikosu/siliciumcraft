package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Bobine de composants : son nom dit lesquels, et sa barre combien il en reste. */
public class ComponentReelItem extends Item {

    public static final String NAMED_KEY = "item.siliciumcraft.component_reel.of";
    public static final String COUNT_KEY = "tooltip.siliciumcraft.component_reel.count";

    private static final int BAR_COLOR = 0x4CB0E0;

    public ComponentReelItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(ReelContent content) {
        ItemStack reel = ModItems.COMPONENT_REEL.toStack();
        reel.set(ModDataComponents.REEL, content);
        return reel;
    }

    /** @return vrai si cette bobine, même entamée, porte ce composant */
    public static boolean isReelOf(ItemStack stack, Item part) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content != null && content.item() == part;
    }

    @Override
    public Component getName(ItemStack stack) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content == null ? super.getName(stack)
                : Component.translatable(NAMED_KEY, content.item().getDescription());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        if (content != null) {
            tooltip.add(Component.translatable(COUNT_KEY, content.count(), ReelContent.CAPACITY)
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content != null && !content.isFull();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content == null ? 0 : Math.max(1, content.count() * MAX_BAR_WIDTH / ReelContent.CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BAR_COLOR;
    }
}
