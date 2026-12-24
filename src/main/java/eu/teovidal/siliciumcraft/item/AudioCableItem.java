package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioSpeakerBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Câble audio : clic droit sur un rack ou un haut-parleur, puis sur l'autre, pour les relier ou les détacher. Le câble
 * ne s'use pas. Le premier bloc cliqué est retenu sur l'item.
 */
public class AudioCableItem extends Item {

    /** Plus grande distance entre un rack et son haut-parleur, en blocs. */
    public static final int MAX_LENGTH = 16;

    public static final String FIRST_KEY = "message.siliciumcraft.audio_cable.first";
    public static final String LINKED_KEY = "message.siliciumcraft.audio_cable.linked";
    public static final String UNLINKED_KEY = "message.siliciumcraft.audio_cable.unlinked";
    public static final String TOO_FAR_KEY = "message.siliciumcraft.audio_cable.too_far";
    public static final String FULL_KEY = "message.siliciumcraft.audio_cable.full";
    public static final String TAKEN_KEY = "message.siliciumcraft.audio_cable.taken";
    public static final String LOST_KEY = "message.siliciumcraft.audio_cable.lost";
    public static final String PENDING_KEY = "tooltip.siliciumcraft.audio_cable.pending";

    public AudioCableItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockEntity clicked = level.getBlockEntity(pos);
        Player player = context.getPlayer();
        if (player == null || !isEnd(clicked)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.displayClientMessage(click(level, context.getItemInHand(), clicked), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static boolean isEnd(BlockEntity entity) {
        return entity instanceof AudioRackBlockEntity || entity instanceof AudioSpeakerBlockEntity;
    }

    private static Component click(Level level, ItemStack cable, BlockEntity clicked) {
        GlobalPos here = GlobalPos.of(level.dimension(), clicked.getBlockPos());
        GlobalPos first = cable.get(ModDataComponents.AUDIO_CABLE_END);
        BlockEntity other = first != null && first.dimension() == level.dimension() && level.isLoaded(first.pos())
                ? level.getBlockEntity(first.pos()) : null;
        // Premier clic, ou deux blocs de même sorte : le dernier cliqué devient le premier bout.
        if (first == null || isEnd(other) && other.getClass() == clicked.getClass()) {
            cable.set(ModDataComponents.AUDIO_CABLE_END, here);
            return Component.translatable(FIRST_KEY, clicked.getBlockState().getBlock().getName());
        }
        cable.remove(ModDataComponents.AUDIO_CABLE_END);
        if (clicked instanceof AudioRackBlockEntity rack && other instanceof AudioSpeakerBlockEntity speaker) {
            return Component.translatable(toggle(rack, speaker));
        }
        if (clicked instanceof AudioSpeakerBlockEntity speaker && other instanceof AudioRackBlockEntity rack) {
            return Component.translatable(toggle(rack, speaker));
        }
        return Component.translatable(LOST_KEY);
    }

    /** Relie ou détache. @return la clé du message qui dit ce qui s'est passé */
    private static String toggle(AudioRackBlockEntity rack, AudioSpeakerBlockEntity speaker) {
        BlockPos pos = speaker.getBlockPos();
        rack.pruneSpeakers();
        if (speaker.linkedRack().filter(rack.getBlockPos()::equals).isPresent()) {
            rack.removeSpeaker(pos);
            speaker.setRack(null);
            return UNLINKED_KEY;
        }
        if (rack.getBlockPos().distSqr(pos) > MAX_LENGTH * MAX_LENGTH) {
            return TOO_FAR_KEY;
        }
        if (speaker.linkedRack().isPresent()) {
            return TAKEN_KEY;
        }
        if (rack.speakers().size() >= AudioRackBlockEntity.MAX_SPEAKERS) {
            return FULL_KEY;
        }
        speaker.setRack(rack.getBlockPos());
        rack.addSpeaker(pos);
        return LINKED_KEY;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GlobalPos first = stack.get(ModDataComponents.AUDIO_CABLE_END);
        if (first != null) {
            tooltip.add(Component.translatable(PENDING_KEY, first.pos().toShortString())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
