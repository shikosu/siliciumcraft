package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.THIRD_SLOT;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/**
 * Four à diffusion et préparation des wafers ({@code docs/07-FABRICATION.md}) ; la suite de la chaîne est
 * dans {@link ChipProcesses}.
 */
public final class SiliconProcesses {

    /** Composants sortant d'un passage au four à diffusion. */
    private static final int COMPONENTS_PER_BATCH = 4;
    /** Une broche par couche dopée en contact : trois fils pour un transistor, deux pour une diode. */
    private static final int TRANSISTOR_WIRES = 3;
    private static final int DIODE_WIRES = 2;
    /** Composants à deux broches : les autres sont des transistors, à trois. */
    private static final Set<String> DIODES = Set.of("diode", "zener", "led");
    /** SiO₂ + 2 C → Si + 2 CO. */
    private static final int COALS_PER_SILICON = 2;
    /**
     * Al₂O₃ + 3 C → 2 Al + 3 CO, vers 2000 °C : la réduction carbothermique de l'alumine, un procédé réel,
     * étudié mais supplanté par l'électrolyse. L'argile apporte l'alumine.
     */
    private static final int CLAY_PER_ALUMINIUM = 2;
    private static final int COALS_PER_ALUMINIUM = 3;
    /** Silicium polycristallin fondu pour tirer un lingot. */
    private static final int SILICON_PER_INGOT = 8;
    private static final int WAFERS_PER_INGOT = 8;

    private SiliconProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** Trois couches + silicium + fils de cuivre → transistors ou diodes (ordinaire, zener, DEL). */
    public static Attempt diffuse(MachineView machine) {
        DiffusionStack.Layer top = layer(machine.stack(BOARD_SLOT));
        DiffusionStack.Layer middle = layer(machine.stack(SECOND_SLOT));
        DiffusionStack.Layer bottom = layer(machine.stack(THIRD_SLOT));
        List<DiffusionStack.Layer> layers = List.of(top, middle, bottom);
        if (layers.stream().allMatch(layer -> layer == DiffusionStack.Layer.NONE)) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        Optional<String> product = DiffusionStack.product(top, middle, bottom);
        if (product.isEmpty()) {
            return Attempt.stopped(layers.contains(DiffusionStack.Layer.NONE)
                    ? MachineStatus.MISSING : MachineStatus.UNKNOWN_STACK);
        }
        Map<Integer, Integer> uses = new HashMap<>();
        for (int slot = 0; slot < layers.size(); slot++) {
            if (layers.get(slot) != DiffusionStack.Layer.NONE) {
                uses.put(slot, 1);
            }
        }
        int wires = DIODES.contains(product.get()) ? DIODE_WIRES : TRANSISTOR_WIRES;
        if (!take(machine, stack -> stack.is(ModItems.RAW_SILICON.get()), 1, uses)
                || !take(machine, stack -> stack.is(ModItems.COPPER_WIRE.get()), wires, uses)) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        ItemStack result = new ItemStack(ModItems.forComponent(product.get()).orElseThrow(), COMPONENTS_PER_BATCH);
        return Attempt.run(product.get(), machine.kind().durationTicks(), uses, result);
    }

    private static DiffusionStack.Layer layer(ItemStack stack) {
        if (stack.is(ModTags.N_DOPANTS)) {
            return DiffusionStack.Layer.N;
        }
        if (stack.is(ModTags.P_DOPANTS)) {
            return DiffusionStack.Layer.P;
        }
        if (stack.is(Tags.Items.DUSTS_GLOWSTONE)) {
            return DiffusionStack.Layer.PHOSPHOR;
        }
        return stack.is(Tags.Items.GLASS_PANES) ? DiffusionStack.Layer.OXIDE : DiffusionStack.Layer.NONE;
    }

    /**
     * Réserve des unités d'une matière dans la grille, éventuellement sur plusieurs emplacements.
     *
     * @param uses complété avec ce qu'il faudra consommer
     * @return faux s'il n'y en a pas assez
     */
    static boolean take(MachineView machine, Predicate<ItemStack> material, int count, Map<Integer, Integer> uses) {
        int missing = count;
        for (int slot = machine.kind().inputSlots(); slot < machine.kind().outputSlot() && missing > 0; slot++) {
            ItemStack stack = machine.stack(slot);
            if (material.test(stack)) {
                int taken = Math.min(missing, stack.getCount());
                uses.put(slot, taken);
                missing -= taken;
            }
        }
        return missing == 0;
    }

    /**
     * Quartz + charbon → silicium polycristallin ; argile + charbon → aluminium. La charge du premier
     * emplacement choisit la recette, et chacune exige ses propres doses.
     */
    public static Attempt melt(MachineView machine) {
        ItemStack charge = machine.stack(BOARD_SLOT);
        ItemStack coal = machine.stack(SECOND_SLOT);
        boolean clay = charge.is(Items.CLAY_BALL);
        if (!clay && !charge.is(Tags.Items.GEMS_QUARTZ) || coal.isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        int charges = clay ? CLAY_PER_ALUMINIUM : 1;
        int coals = clay ? COALS_PER_ALUMINIUM : COALS_PER_SILICON;
        if (charge.getCount() < charges || coal.getCount() < coals) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        // Changer de charge en cours de cuisson repart de zéro.
        return Attempt.run(clay ? "aluminium" : "", machine.kind().durationTicks(),
                Map.of(BOARD_SLOT, charges, SECOND_SLOT, coals),
                (clay ? ModItems.ALUMINIUM_INGOT : ModItems.RAW_SILICON).toStack());
    }

    /** Silicium + dopant P → lingot ; un lingot est refondu en lingot raffiné. */
    public static Attempt pull(MachineView machine) {
        ItemStack silicon = machine.stack(BOARD_SLOT);
        ItemStack dopant = machine.stack(SECOND_SLOT);
        if (silicon.is(ModItems.SILICON_INGOT.get())) { // déjà dopé : le dopant reste en place
            return Attempt.run("refine", machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1),
                    ModItems.REFINED_SILICON_INGOT.toStack());
        }
        if (!silicon.is(ModItems.RAW_SILICON.get())) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        if (silicon.getCount() < SILICON_PER_INGOT || !dopant.is(ModTags.P_DOPANTS)) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        return Attempt.run("pull", machine.kind().durationTicks(),
                Map.of(BOARD_SLOT, SILICON_PER_INGOT, SECOND_SLOT, 1), ModItems.SILICON_INGOT.toStack());
    }

    /** Lingot → wafers vierges ; le lingot raffiné donne des wafers plus purs. */
    public static Attempt saw(MachineView machine) {
        ItemStack ingot = machine.stack(BOARD_SLOT);
        boolean refined = ingot.is(ModItems.REFINED_SILICON_INGOT.get());
        if (!refined && !ingot.is(ModItems.SILICON_INGOT.get())) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        ItemStack wafers = ModItems.WAFER.toStack(WAFERS_PER_INGOT);
        wafers.set(ModDataComponents.WAFER, WaferState.blank(
                refined ? ChipYield.REFINED_WAFER_DEFECTS : ChipYield.NEW_WAFER_DEFECTS));
        return Attempt.run(refined ? "refined" : "standard", machine.kind().durationTicks(),
                Map.of(BOARD_SLOT, 1), wafers);
    }
}
