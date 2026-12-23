package eu.teovidal.siliciumcraft.item;

import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Boîtier d'apprentissage : un clic sur un bras le relie, puis un clic sur la prise et un sur la dépose. */
public class TeachPendantItem extends Item {

    private static final String KEY = "item.siliciumcraft.teach_pendant.";

    public TeachPendantItem(Properties properties) {
        super(properties);
    }

    /** Avant l'action du bloc : sinon, un coffre s'ouvrirait au lieu d'être montré au bras. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide && context.getPlayer() != null) {
            context.getPlayer().displayClientMessage(point(stack, level, context.getClickedPos()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Montre un bloc. @return ce qu'il faut répondre au joueur */
    private static Component point(ItemStack stack, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RoboticArmBlockEntity) {
            stack.set(ModDataComponents.TEACHING,
                    new TeachState(GlobalPos.of(level.dimension(), pos), Optional.empty()));
            return Component.translatable(KEY + "linked");
        }
        TeachState state = stack.get(ModDataComponents.TEACHING);
        if (state == null || !state.arm().dimension().equals(level.dimension()) || !level.isLoaded(state.arm().pos())
                || !(level.getBlockEntity(state.arm().pos()) instanceof RoboticArmBlockEntity arm)) {
            return Component.translatable(KEY + "no_arm").withStyle(ChatFormatting.RED);
        }
        if (!arm.canUse(pos)) {
            return Component.translatable(KEY + "no_inventory").withStyle(ChatFormatting.RED);
        }
        if (arm.reach(pos).isEmpty()) {
            return Component.translatable(KEY + "too_far").withStyle(ChatFormatting.RED);
        }
        if (state.pick().isEmpty()) {
            stack.set(ModDataComponents.TEACHING, new TeachState(state.arm(), Optional.of(pos)));
            return Component.translatable(KEY + "pick");
        }
        if (state.pick().get().equals(pos)) {
            return Component.translatable(KEY + "same").withStyle(ChatFormatting.RED);
        }
        if (!arm.teach(state.pick().get(), pos)) {
            return Component.translatable(KEY + "full", RoboticArmBlockEntity.MAX_MOVES).withStyle(ChatFormatting.RED);
        }
        stack.set(ModDataComponents.TEACHING, new TeachState(state.arm(), Optional.empty()));
        return Component.translatable(KEY + "place", arm.moves().size());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(KEY + "tooltip").withStyle(ChatFormatting.GRAY));
    }
}
