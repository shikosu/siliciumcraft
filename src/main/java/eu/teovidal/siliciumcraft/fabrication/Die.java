package eu.teovidal.siliciumcraft.fabrication;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import net.minecraft.world.item.ItemStack;

/**
 * Ce qu'une machine du silicium tire d'un plan logique posé. Comme {@link Plan}, il est long à calculer :
 * la machine le garde tant que {@link #isFrom} est vrai.
 *
 * @param design  le circuit
 * @param report  ce que serait sa puce ; {@code null} si le plan n'est pas intégrable
 * @param refusal pourquoi il ne l'est pas
 */
public record Die(LogicDesign design, @Nullable DieReport report, @Nullable ErcIssue.Code refusal) {

    /** @return la puce de ce plan ; {@code null} si l'item ne porte pas de circuit logique */
    @Nullable
    public static Die read(ItemStack stack) {
        LogicDesign design = stack.get(ModDataComponents.LOGIC);
        if (design == null) {
            return null;
        }
        try {
            return new Die(design, DieReport.of(design), null);
        } catch (ErcException refused) {
            return new Die(design, null, refused.issue().code());
        }
    }

    /** @return vrai si cette puce vient de ces données ; les comparer par référence suffit (immuables) */
    public boolean isFrom(ItemStack stack) {
        return design == stack.get(ModDataComponents.LOGIC);
    }
}
