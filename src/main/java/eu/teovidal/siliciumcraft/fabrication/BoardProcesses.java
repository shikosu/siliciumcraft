package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;

import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import net.minecraft.world.item.ItemStack;

/** Les trois premières machines de la chaîne PCB ; la soudure a sa propre classe. */
public final class BoardProcesses {

    private BoardProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** Stratifié + lingot de cuivre → plaque cuivrée. */
    public static Attempt press(MachineView machine) {
        if (machine.stack(BOARD_SLOT).isEmpty() || machine.stack(SECOND_SLOT).isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        return Attempt.run("", machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1, SECOND_SLOT, 1),
                ModItems.COPPER_CLAD.toStack());
    }

    /** Plaque cuivrée + plan (non consommé) → plaque gravée. */
    public static Attempt etch(MachineView machine) {
        if (machine.stack(BOARD_SLOT).isEmpty() || machine.stack(SECOND_SLOT).isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        Plan plan = machine.plan();
        if (plan == null || plan.design().isEmpty()) {
            return Attempt.stopped(plan == null ? MachineStatus.BLANK_PLAN : MachineStatus.BAD_PLAN);
        }
        BoardDesign design = plan.design().get();
        Optional<BoardCompiler.Outcome> outcome = BoardCompiler.request(design, plan.fingerprint());
        if (outcome.isEmpty()) {
            return Attempt.waiting(MachineStatus.CHECKING, plan.fingerprint());
        }
        if (outcome.get() instanceof BoardCompiler.Refused refused) {
            return Attempt.refused(plan.fingerprint(), refused.issue().code());
        }
        ItemStack result = ModItems.ETCHED_BOARD.toStack();
        result.set(ModDataComponents.DESIGN_REF, new DesignRef(design.name(), plan.fingerprint()));
        return Attempt.run(plan.fingerprint(), machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1), result);
    }

    /** Plaque gravée → plaque percée. */
    public static Attempt drill(MachineView machine) {
        DesignRef ref = machine.stack(BOARD_SLOT).get(ModDataComponents.DESIGN_REF);
        if (ref == null) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        ItemStack result = ModItems.DRILLED_BOARD.toStack();
        result.set(ModDataComponents.DESIGN_REF, ref);
        return Attempt.run(ref.fingerprint(), machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1), result);
    }
}
