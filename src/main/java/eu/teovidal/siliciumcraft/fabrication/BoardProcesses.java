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
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import net.minecraft.world.item.ItemStack;

/** Les trois premières machines de la chaîne PCB ; la soudure a sa propre classe. */
public final class BoardProcesses {

    private BoardProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** Un panneau a deux fois la surface d'une plaque : il lui faut deux feuilles de cuivre. */
    private static final int INGOTS_PER_PANEL = 2;

    /** Stratifié + cuivre → plaque cuivrée, ou panneau cuivré. */
    public static Attempt press(MachineView machine) {
        if (machine.stack(BOARD_SLOT).isEmpty() || machine.stack(SECOND_SLOT).isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        if (machine.stack(BOARD_SLOT).is(ModItems.LAMINATE_PANEL.get())) {
            return machine.stack(SECOND_SLOT).getCount() < INGOTS_PER_PANEL
                    ? Attempt.stopped(MachineStatus.MISSING)
                    : Attempt.run("panel", machine.kind().durationTicks(),
                            Map.of(BOARD_SLOT, 1, SECOND_SLOT, INGOTS_PER_PANEL), ModItems.COPPER_CLAD_PANEL.toStack());
        }
        return Attempt.run("", machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1, SECOND_SLOT, 1),
                ModItems.COPPER_CLAD.toStack());
    }

    /**
     * Plaque ou panneau cuivré + plan (non consommé) → la même chose, gravée. Un lingot de fer donne le pochoir
     * qui déposera la pâte à braser aux bons endroits.
     */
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
        ItemStack blank = machine.stack(BOARD_SLOT);
        ItemStack result = (blank.is(ModItems.COPPER_CLAD.get()) ? ModItems.ETCHED_BOARD
                : blank.is(ModItems.COPPER_CLAD_PANEL.get()) ? ModItems.ETCHED_PANEL : ModItems.STENCIL).toStack();
        result.set(ModDataComponents.DESIGN_REF, new DesignRef(design.name(), plan.fingerprint()));
        if (result.is(ModItems.ETCHED_PANEL.get())) {
            if (plan.parts() == null) {
                return Attempt.refused(plan.fingerprint(), plan.partsRefusal());
            }
            result.set(ModDataComponents.BOARDS, PanelLayout.boards(plan.parts().total()));
        }
        String job = result.is(ModItems.ETCHED_BOARD.get()) ? plan.fingerprint()
                : plan.fingerprint() + " " + result.getItem();
        return Attempt.run(job, machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1), result);
    }

    /** Plaque ou panneau gravé → percé. */
    public static Attempt drill(MachineView machine) {
        ItemStack etched = machine.stack(BOARD_SLOT);
        DesignRef ref = etched.get(ModDataComponents.DESIGN_REF);
        if (ref == null) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        ItemStack result = etched.transmuteCopy(
                etched.is(ModItems.ETCHED_PANEL.get()) ? ModItems.DRILLED_PANEL : ModItems.DRILLED_BOARD, 1);
        return Attempt.run(ref.fingerprint(), machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1), result);
    }
}
