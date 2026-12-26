package eu.teovidal.siliciumcraft.fabrication;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.world.item.ItemStack;

/** Plans de puce déjà écrits, pour le mode créatif et le livre de recettes. */
public final class MacroSamples {

    /** Portes du processeur donné en exemple : 10 ns, 20 ns et 50 pJ, comme une bonne NAND discrète. */
    private static final long EXAMPLE_GATE_PS = 10_000;
    private static final long EXAMPLE_REGISTER_PS = 20_000;
    private static final long EXAMPLE_GATE_AJ = 50_000_000;

    private MacroSamples() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return un exemple de chaque puce à structure régulière, dans l'ordre de {@link MacroKind} */
    public static List<MacroSpec> all() {
        return List.of(MacroSpec.memory(MacroKind.RAM), MacroSpec.memory(MacroKind.ROM),
                MacroSpec.cpu(EXAMPLE_GATE_PS, EXAMPLE_REGISTER_PS, EXAMPLE_GATE_AJ),
                MacroSpec.fixed(MacroKind.REGULATOR), MacroSpec.fixed(MacroKind.OP_AMP),
                MacroSpec.fixed(MacroKind.OP_AMP_AUDIO), MacroSpec.fixed(MacroKind.OTA));
    }

    /** @return un plan écrit pour cette puce */
    public static ItemStack plan(MacroSpec spec) {
        ItemStack plan = ModItems.MACRO_PLAN.toStack();
        plan.set(ModDataComponents.MACRO, spec);
        return plan;
    }

    /** @return cette puce, une fois par finesse de gravure */
    public static List<ItemStack> chips(MacroSpec spec) {
        return Arrays.stream(Lithography.values()).map(tier -> chip(spec, tier)).toList();
    }

    /** @return cette puce, telle que la sort le testeur */
    public static ItemStack chip(MacroSpec spec, Lithography tier) {
        DieReport die = spec.die(tier);
        return new Die.Macro(spec).chip(die, tier, ChipPackage.simplest(die.pins()));
    }
}
