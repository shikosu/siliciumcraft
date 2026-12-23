package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.THIRD_SLOT;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Lithographie, station de procédé et testeur de puces ({@code docs/07-FABRICATION.md}). */
public final class ChipProcesses {

    /** Durée du test d'une puce, en plus de la durée fixe du testeur, en ticks. */
    private static final int TEST_TICKS_PER_DIE = 2;

    private ChipProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** Lithographie : des masques vierges et un plan donnent des masques, ou les masques insolent un wafer. */
    public static Attempt expose(MachineView machine) {
        Lithography tier = machine.kind().tier().orElseThrow();
        ItemStack piece = machine.stack(BOARD_SLOT);
        if (piece.is(ModItems.MASK_BLANK.get())) {
            return writeMasks(machine, tier);
        }
        return insolate(machine, tier);
    }

    private static Attempt writeMasks(MachineView machine, Lithography tier) {
        Die die = machine.die();
        if (die == null) {
            return noDesign(machine);
        }
        DieReport report = die.report();
        if (report == null) {
            return Attempt.refused("", die.refusal());
        }
        if (report.diesPerWafer(tier) == 0) {
            return Attempt.refused("", ErcIssue.Code.DIE_TOO_LARGE);
        }
        int masks = tier.steps().size();
        if (machine.stack(BOARD_SLOT).getCount() < masks) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        String job = "masks " + report.fingerprint();
        Optional<BoardCompiler.Outcome> outcome = BoardCompiler.requestDie(die.design(), report.fingerprint());
        if (outcome.isEmpty()) {
            return Attempt.waiting(MachineStatus.CHECKING, job);
        }
        if (outcome.get() instanceof BoardCompiler.Refused refused) {
            return Attempt.refused(job, refused.issue().code());
        }
        ItemStack result = ModItems.MASK_SET.toStack();
        result.set(ModDataComponents.MASKS,
                new MaskSet(new DesignRef(die.design().sheet().name(), report.fingerprint()), tier));
        return Attempt.run(job, masks * machine.kind().durationTicks(),
                Map.of(BOARD_SLOT, masks), result);
    }

    /** Plan absent : distingue le plan vierge de l'emplacement vide. */
    private static Attempt noDesign(MachineView machine) {
        return Attempt.stopped(machine.stack(SECOND_SLOT).is(ModItems.LOGIC_PLAN.get())
                ? MachineStatus.BLANK_PLAN : MachineStatus.IDLE);
    }

    private static Attempt insolate(MachineView machine, Lithography tier) {
        ItemStack wafer = machine.stack(BOARD_SLOT);
        WaferState state = wafer.get(ModDataComponents.WAFER);
        MaskSet masks = machine.stack(SECOND_SLOT).get(ModDataComponents.MASKS);
        if (state == null || masks == null) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        if (state.isFinished()) {
            return Attempt.stopped(MachineStatus.FINISHED_WAFER);
        }
        if (state.exposed()) {
            return Attempt.stopped(MachineStatus.ALREADY_EXPOSED);
        }
        if (masks.tier() != tier) {
            return Attempt.stopped(MachineStatus.WRONG_TIER);
        }
        // Le nom du plan ne compte pas : seuls l'empreinte et le tier identifient un dessin.
        if (state.masks().filter(first -> first.tier() != masks.tier()
                || !first.design().fingerprint().equals(masks.design().fingerprint())).isPresent()) {
            return Attempt.stopped(MachineStatus.MISMATCH);
        }
        if (machine.stack(THIRD_SLOT).isEmpty()) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        ItemStack result = withState(wafer, new WaferState(Optional.of(state.masks().orElse(masks)),
                state.stepsDone(), true, state.defects() + ChipYield.addedDefects(tier, machine.isoClass())));
        return Attempt.run("expose " + masks.design().fingerprint() + " " + state.stepsDone(),
                machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1, THIRD_SLOT, 1), result);
    }

    private static ItemStack withState(ItemStack wafer, WaferState state) {
        ItemStack result = wafer.copyWithCount(1);
        result.set(ModDataComponents.WAFER, state);
        return result;
    }

    /** Wafer insolé + la matière de la couche → wafer avec une couche de plus. */
    public static Attempt process(MachineView machine) {
        ItemStack wafer = machine.stack(BOARD_SLOT);
        WaferState state = wafer.get(ModDataComponents.WAFER);
        if (state == null) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        if (state.isFinished()) {
            return Attempt.stopped(MachineStatus.FINISHED_WAFER);
        }
        if (!state.exposed()) {
            return Attempt.stopped(MachineStatus.NOT_EXPOSED);
        }
        Lithography tier = state.masks().orElseThrow().tier(); // un wafer insolé a ses masques
        ProcessStep step = tier.steps().get(state.stepsDone());
        Map<Integer, Integer> uses = new HashMap<>();
        if (!SiliconProcesses.take(machine, stack -> isMaterial(stack, step.material()), 1, uses)) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        uses.put(BOARD_SLOT, 1);
        ItemStack result = withState(wafer, new WaferState(state.masks(), state.stepsDone() + 1, false,
                state.defects() + ChipYield.addedDefects(tier, machine.isoClass())));
        return Attempt.run("process " + state.masks().orElseThrow().design().fingerprint() + " "
                + state.stepsDone(), machine.kind().durationTicks(), uses, result);
    }

    private static boolean isMaterial(ItemStack stack, ProcessStep.Material material) {
        return switch (material) {
            case GAS -> stack.is(ModItems.PROCESS_GAS.get());
            case N_DOPANT -> stack.is(ModTags.N_DOPANTS);
            case P_DOPANT -> stack.is(ModTags.P_DOPANTS);
            case METAL -> stack.is(ModItems.COPPER_WIRE.get());
        };
    }

    /** Wafer fini + plan (non consommé) + boîtiers → puces bonnes et rebuts. */
    public static Attempt test(MachineView machine) {
        WaferState state = machine.stack(BOARD_SLOT).get(ModDataComponents.WAFER);
        if (state == null) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        if (!state.isFinished()) {
            return Attempt.stopped(MachineStatus.UNFINISHED_WAFER);
        }
        Die die = machine.die();
        if (die == null) {
            return noDesign(machine);
        }
        DieReport report = die.report();
        if (report == null) {
            return Attempt.refused("", die.refusal());
        }
        MaskSet masks = state.masks().orElseThrow(); // un wafer fini a ses masques
        if (!masks.design().fingerprint().equals(report.fingerprint())) {
            return Attempt.stopped(MachineStatus.MISMATCH);
        }
        Lithography tier = masks.tier();
        int dies = report.diesPerWafer(tier);
        if (dies == 0) {
            return Attempt.refused("", ErcIssue.Code.DIE_TOO_LARGE);
        }
        Item box = report.fitsDip() ? ModItems.DIP_PACKAGE.get() : ModItems.QFP_PACKAGE.get();
        ItemStack boxes = machine.stack(THIRD_SLOT);
        if (!boxes.is(box) || boxes.getCount() < dies) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        ItemStack chip = chip(die, report, tier);
        // La place est prévue pour les deux extrêmes : tout bon, ou tout raté.
        return new Attempt.Run("test " + report.fingerprint() + " " + state.defects(),
                machine.kind().durationTicks() + TEST_TICKS_PER_DIE * dies,
                List.of(chip.copyWithCount(dies), ModItems.SILICON_SCRAP.toStack(ChipYield.SCRAP_PER_WAFER)), () -> {
                    int good = ChipYield.draw(dies, ChipYield.of(report.areaCm2(tier), state.defects()),
                            machine.random());
                    return new Attempt.Outcome(Map.of(BOARD_SLOT, 1, THIRD_SLOT, good),
                            List.of(chip.copyWithCount(good), ModItems.SILICON_SCRAP.toStack(ChipYield.scrap(dies - good, dies))));
                });
    }

    private static ItemStack chip(Die die, DieReport report, Lithography tier) {
        ItemStack chip = ModItems.CHIP.toStack();
        chip.set(ModDataComponents.LOGIC, die.design());
        chip.set(ModDataComponents.SILICON_CHIP, new SiliconChip(
                new ChipKey(report.fingerprint(), tier), report.transistors(), report.pins()));
        String name = die.design().sheet().name();
        if (!name.isBlank()) {
            chip.set(DataComponents.ITEM_NAME, Component.literal(name));
        }
        return chip;
    }
}
