package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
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
    public static final String AUDIO_KEY = "tooltip.siliciumcraft.pcb.audio";
    public static final String BURNT_KEY = "tooltip.siliciumcraft.pcb.burnt";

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
            supplyKey(design.supply()).ifPresent(key ->
                    tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GOLD)));
            List<BurntPart> burnt = stack.getOrDefault(ModDataComponents.BURNT_PARTS, List.of());
            if (!burnt.isEmpty()) {
                tooltip.add(Component.translatable(BURNT_KEY, BurntPart.describe(burnt))
                        .withStyle(ChatFormatting.RED));
            }
        }, () -> tooltip.add(Component.translatable(BLANK_KEY).withStyle(ChatFormatting.GRAY)));
    }

    /** Une carte logique en 5 V est la carte ordinaire : rien à signaler. */
    private static Optional<String> supplyKey(BoardSupply supply) {
        return switch (supply) {
            case LOGIC_5V -> Optional.empty();
            case RELAY_12V -> Optional.of(RELAY_KEY);
            case TUBE_250V -> Optional.of(TUBE_KEY);
            case AUDIO_12V -> Optional.of(AUDIO_KEY);
        };
    }

    /** « Entrées : A, D[8] ». */
    private static Component portsLine(String key, List<BoardPort> ports) {
        String names = String.join(", ", ports.stream()
                .map(port -> port.width() == 1 ? port.name() : port.name() + "[" + port.width() + "]").toList());
        return Component.translatable(key, names.isEmpty() ? "–" : names).withStyle(ChatFormatting.GRAY);
    }
}
