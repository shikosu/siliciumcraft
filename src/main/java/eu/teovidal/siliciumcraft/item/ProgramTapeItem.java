package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Bande perforée : porte un programme ({@code PROGRAM}) et son texte source ({@code SOURCE}). Le graveur de
 * ROM en recopie le programme sur une carte ROM.
 */
public class ProgramTapeItem extends Item {

    public static final String BLANK_KEY = "tooltip.siliciumcraft.program_tape.blank";
    public static final String PROGRAM_KEY = "tooltip.siliciumcraft.program.name";
    public static final String SOURCE_KEY = "tooltip.siliciumcraft.program_tape.source";

    public ProgramTapeItem(Properties properties) {
        super(properties);
    }

    static void addProgram(List<Component> tooltip, BlobRef program) {
        Component name = program.name().isBlank()
                ? Component.translatable(DesignedPlateItem.UNNAMED_KEY) : Component.literal(program.name());
        tooltip.add(Component.translatable(PROGRAM_KEY, name, CardItem.size(program.size()))
                .withStyle(ChatFormatting.AQUA));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BlobRef program = stack.get(ModDataComponents.PROGRAM);
        BlobRef source = stack.get(ModDataComponents.SOURCE);
        if (program != null) {
            addProgram(tooltip, program);
        }
        if (source != null) {
            SiliconTooltips.add(tooltip, SOURCE_KEY, CardItem.size(source.size()));
        }
        if (program == null && source == null) {
            SiliconTooltips.add(tooltip, BLANK_KEY);
        }
    }
}
