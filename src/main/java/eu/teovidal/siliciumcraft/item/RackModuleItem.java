package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Module de rack : la carte montée derrière sa façade. Il porte la même donnée que la fiche d'invention audio, dont il
 * reprend l'infobulle et le clic droit.
 */
public class RackModuleItem extends Item {

    public RackModuleItem(Properties properties) {
        super(properties);
    }

    /** @return vrai si ce module dit ce qu'il est : un module vide (commande {@code /give}) ne se pose pas */
    public static boolean isReadable(ItemStack stack) {
        return stack.has(ModDataComponents.AUDIO_INVENTION);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        AudioInvention audio = stack.get(ModDataComponents.AUDIO_INVENTION);
        if (audio == null) {
            return InteractionResultHolder.pass(stack);
        }
        InventionSheetItem.openAudioReport(audio, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AudioInvention audio = stack.get(ModDataComponents.AUDIO_INVENTION);
        if (audio != null) {
            InventionSheetItem.appendAudioText(audio, InventionSheetItem.numberLocale(), tooltip);
        }
    }
}
