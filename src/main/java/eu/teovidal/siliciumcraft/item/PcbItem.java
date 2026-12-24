package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Carte fabriquée : porte son plan et son brochage, qu'elle donne au bloc quand on la pose. */
public class PcbItem extends BlockItem {

    public static final String BLANK_KEY = "tooltip.siliciumcraft.pcb.blank";
    public static final String INPUTS_KEY = "tooltip.siliciumcraft.pcb.inputs";
    public static final String OUTPUTS_KEY = "tooltip.siliciumcraft.pcb.outputs";

    public static final String RELAY_KEY = "tooltip.siliciumcraft.pcb.relay";
    public static final String TUBE_KEY = "tooltip.siliciumcraft.pcb.tube";

    public PcbItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        BoardStacks.read(stack).ifPresentOrElse(design -> {
            tooltip.add(Component.literal(design.name()).withStyle(ChatFormatting.AQUA));
            tooltip.add(portsLine(INPUTS_KEY, design.ports().stream().filter(BoardPort::input).toList()));
            tooltip.add(portsLine(OUTPUTS_KEY, design.ports().stream().filter(port -> !port.input()).toList()));
            if (design.supply() != BoardSupply.LOGIC_5V) {
                tooltip.add(Component.translatable(design.supply() == BoardSupply.RELAY_12V ? RELAY_KEY : TUBE_KEY)
                        .withStyle(ChatFormatting.GOLD));
            }
        }, () -> tooltip.add(Component.translatable(BLANK_KEY).withStyle(ChatFormatting.GRAY)));
    }

    /** « Entrées : A, D[8] ». */
    private static Component portsLine(String key, List<BoardPort> ports) {
        String names = String.join(", ", ports.stream()
                .map(port -> port.width() == 1 ? port.name() : port.name() + "[" + port.width() + "]").toList());
        return Component.translatable(key, names.isEmpty() ? "–" : names).withStyle(ChatFormatting.GRAY);
    }
}
