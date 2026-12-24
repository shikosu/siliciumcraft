package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Boîte fermée pour un lot de wafers. Vide, elle s'empile ; pleine, elle se porte seule. Un clic droit la vide dans
 * l'inventaire du joueur.
 */
public class WaferPodItem extends Item {

    public static final String COUNT_KEY = "tooltip.siliciumcraft.wafer_pod.count";
    public static final String EMPTY_KEY = "tooltip.siliciumcraft.wafer_pod.empty";
    public static final String UNLOAD_KEY = "tooltip.siliciumcraft.wafer_pod.unload";

    public WaferPodItem(Properties properties) {
        super(properties);
    }

    /** Range un lot dans une boîte. */
    public static void fill(ItemStack pod, PodContent content) {
        pod.set(ModDataComponents.POD, content);
        pod.set(DataComponents.MAX_STACK_SIZE, 1);
    }

    /** @return une boîte vide, qui n'appartient plus à aucune commande */
    public static ItemStack empty() {
        return ModItems.WAFER_POD.toStack();
    }

    /** @return ce qu'attend cette boîte */
    public static PodContent.Stage stage(ItemStack pod) {
        PodContent content = pod.get(ModDataComponents.POD);
        return content == null ? PodContent.Stage.EMPTY : content.stage();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pod = player.getItemInHand(hand);
        PodContent content = pod.get(ModDataComponents.POD);
        if (content == null) {
            return InteractionResultHolder.pass(pod);
        }
        if (!level.isClientSide) {
            ItemStack wafer = ModItems.WAFER.toStack();
            wafer.set(ModDataComponents.WAFER, content.wafer());
            for (int left = content.count(); left > 0; left -= wafer.getMaxStackSize()) {
                player.getInventory().placeItemBackInInventory(
                        wafer.copyWithCount(Math.min(left, wafer.getMaxStackSize())));
            }
        }
        return InteractionResultHolder.sidedSuccess(empty(), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        PodContent content = stack.get(ModDataComponents.POD);
        if (content == null) {
            SiliconTooltips.add(tooltip, EMPTY_KEY, PodContent.CAPACITY);
            return;
        }
        SiliconTooltips.add(tooltip, COUNT_KEY, content.count(), PodContent.CAPACITY);
        WaferItem.describe(content.wafer(), tooltip);
        if (stack.has(ModDataComponents.ORDER)) {
            SiliconTooltips.addDetail(tooltip, PanelItem.ORDER_KEY);
        }
        SiliconTooltips.addDetail(tooltip, UNLOAD_KEY);
    }
}
