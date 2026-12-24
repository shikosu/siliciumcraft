package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Wafer : son infobulle dit où en est la gravure. */
public class WaferItem extends Item {

    public static final String LAYER_KEY = "tooltip.siliciumcraft.wafer.layer";
    public static final String NEXT_KEY = "tooltip.siliciumcraft.wafer.next";
    public static final String EXPOSED_KEY = "tooltip.siliciumcraft.wafer.exposed";
    public static final String FINISHED_KEY = "tooltip.siliciumcraft.wafer.finished";
    public static final String DEFECTS_KEY = "tooltip.siliciumcraft.wafer.defects";

    public WaferItem(Properties properties) {
        super(properties);
    }

    /** @return la clé de traduction du nom d'une couche */
    public static String stepKey(ProcessStep step) {
        return "process_step.siliciumcraft." + step.name().toLowerCase(Locale.ROOT);
    }

    /** @return la clé de traduction d'une matière de la station de procédé */
    public static String materialKey(ProcessStep.Material material) {
        return "process_material.siliciumcraft." + material.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        WaferState state = stack.get(ModDataComponents.WAFER);
        if (state != null) {
            describe(state, tooltip);
        }
    }

    /** Ajoute où en est un wafer : son dessin, sa prochaine couche et ses défauts. */
    static void describe(WaferState state, List<Component> tooltip) {
        if (state.masks().isPresent()) {
            MaskSet masks = state.masks().get();
            List<ProcessStep> steps = masks.tier().steps();
            SiliconTooltips.addDesign(tooltip, masks.design().name(), masks.tier());
            SiliconTooltips.add(tooltip, LAYER_KEY, state.stepsDone(), steps.size());
            if (state.isFinished()) {
                SiliconTooltips.add(tooltip, FINISHED_KEY);
            } else {
                ProcessStep next = steps.get(state.stepsDone());
                SiliconTooltips.add(tooltip, NEXT_KEY, Component.translatable(stepKey(next)),
                        Component.translatable(materialKey(next.material())));
                if (state.exposed()) {
                    SiliconTooltips.add(tooltip, EXPOSED_KEY);
                }
            }
        }
        Locale locale = Locale.forLanguageTag(
                Language.getInstance().getOrDefault(InventionSheetItem.NUMBER_LOCALE_KEY));
        SiliconTooltips.add(tooltip, DEFECTS_KEY,
                String.format(locale, "%.2f", ChipYield.perCm2(state.defects())));
    }
}
