package eu.teovidal.siliciumcraft.fabrication;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.item.MacroPlanItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Ce qu'une machine du silicium tire du plan posé, logique ou de puce à structure régulière. Comme
 * {@link Plan}, un plan logique est long à calculer : la machine garde le résultat tant que {@link #isFrom}
 * est vrai.
 */
public sealed interface Die {

    /** @return la puce de ce plan ; {@code null} si l'item ne porte ni circuit logique ni plan de puce */
    @Nullable
    static Die read(ItemStack stack) {
        MacroSpec macro = stack.get(ModDataComponents.MACRO);
        if (macro != null) {
            return new Macro(macro);
        }
        LogicDesign design = stack.get(ModDataComponents.LOGIC);
        if (design == null) {
            return null;
        }
        try {
            return new Logic(design, DieReport.of(design), null);
        } catch (ErcException refused) {
            return new Logic(design, null, refused.issue().code());
        }
    }

    /** @return ce que serait la puce à ce tier ; {@code null} si le plan n'est pas intégrable */
    @Nullable
    DieReport report(Lithography tier);

    /** @return pourquoi le plan n'est pas intégrable ; {@code null} s'il l'est */
    @Nullable
    ErcIssue.Code refusal();

    /** @return le nom porté par les masques */
    String name();

    /** @return vrai si cette puce vient de ces données ; les comparer par référence suffit (immuables) */
    boolean isFrom(ItemStack stack);

    /** Écrit sur une puce neuve ce qu'elle est. */
    void stamp(ItemStack chip, DieReport report, Lithography tier);

    private static void identify(ItemStack chip, DieReport report, Lithography tier) {
        chip.set(ModDataComponents.SILICON_CHIP, new SiliconChip(
                new ChipKey(report.fingerprint(), tier), report.transistors(), report.pins()));
    }

    /**
     * Plan logique du joueur.
     *
     * @param design  le circuit
     * @param die     ce que serait sa puce, quel que soit le tier ; {@code null} s'il n'est pas intégrable
     * @param refusal pourquoi il ne l'est pas
     */
    record Logic(LogicDesign design, @Nullable DieReport die, @Nullable ErcIssue.Code refusal) implements Die {

        @Override
        @Nullable
        public DieReport report(Lithography tier) {
            return die;
        }

        @Override
        public String name() {
            return design.sheet().name();
        }

        @Override
        public boolean isFrom(ItemStack stack) {
            return design == stack.get(ModDataComponents.LOGIC) && !stack.has(ModDataComponents.MACRO);
        }

        @Override
        public void stamp(ItemStack chip, DieReport report, Lithography tier) {
            chip.set(ModDataComponents.LOGIC, design);
            identify(chip, report, tier);
            if (!name().isBlank()) {
                chip.set(DataComponents.ITEM_NAME, Component.literal(name()));
            }
        }
    }

    /** Plan d'une mémoire ou du processeur de référence : toujours intégrable. */
    record Macro(MacroSpec spec) implements Die {

        @Override
        public DieReport report(Lithography tier) {
            return spec.die(tier);
        }

        @Override
        @Nullable
        public ErcIssue.Code refusal() {
            return null;
        }

        @Override
        public String name() {
            return spec.kind().name();
        }

        @Override
        public boolean isFrom(ItemStack stack) {
            return spec == stack.get(ModDataComponents.MACRO);
        }

        @Override
        public void stamp(ItemStack chip, DieReport report, Lithography tier) {
            chip.set(ModDataComponents.MACRO, spec);
            identify(chip, report, tier);
            chip.set(DataComponents.ITEM_NAME, Component.translatable(MacroPlanItem.chipNameKey(spec.kind())));
        }
    }
}
