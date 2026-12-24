package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.item.PanelItem;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ligne de gravure : panneau cuivré → panneau gravé. Un laser dessine le plan sur le panneau, des buses l'arrosent de
 * chlorure de cuivre, puis il est rincé et séché. Rien à changer entre deux plans différents : ils se suivent.
 *
 * <p>Un poste choisit le plan de chaque panneau. En Manuel, ou avec {@code RUN}, c'est celui de l'emplacement.
 */
final class EtchingLineBlockEntity extends TunnelMachineBlockEntity {

    /** Endroit du tunnel où le cuivre a fini de se dissoudre, de 0 à 1 : au milieu de la cuve. */
    private static final double ETCHED_AT = 0.5;

    /** Plan de l'emplacement, long à lire. */
    @Nullable
    private Plan own;
    /** Plan du panneau qui attend ; {@code null} si aucun ne convient. */
    @Nullable
    private Plan chosen;

    EtchingLineBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    double beltSpeed() {
        return speed();
    }

    @Override
    AssemblyStatus work() {
        measureSpeed(isBusy());
        boolean delivered = moveBelt(speed() > 0);
        ItemStack next = stack(AssemblyKind.PANEL_SLOT);
        SupervisionStationBlockEntity station = supervisor().get(level);
        AssemblyStatus ready = next.isEmpty() ? AssemblyStatus.IDLE : choosePlan(station);
        boolean ordered = isRemote() ? isRunning() || station != null : cycleRequested;
        if (ready == AssemblyStatus.READY && ordered && chosen != null && hasRoom()) {
            cycleRequested = false;
            enter(PanelItem.withPlan(next.copyWithCount(1), chosen));
        } else if (ready != AssemblyStatus.READY && ready != AssemblyStatus.CHECKING) {
            cycleRequested = false; // un appui n'attend que la place ou la vérification du plan
        }
        if (!delivered) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        if (!isBusy()) {
            return ready;
        }
        return speed() > 0 || !isMeasured() ? AssemblyStatus.WORKING : AssemblyStatus.NO_POWER;
    }

    /** Cherche le premier plan gravable. @return {@link AssemblyStatus#READY}, ou le défaut du premier plan */
    private AssemblyStatus choosePlan(@Nullable SupervisionStationBlockEntity station) {
        chosen = null;
        boolean followsStation = isRemote() && !isRunning() && station != null;
        List<Plan> plans = followsStation ? station.startablePlans()
                : Optional.ofNullable(ownPlan()).map(List::of).orElse(List.of());
        AssemblyStatus first = null;
        for (Plan plan : plans) {
            AssemblyStatus status = check(plan);
            if (status == AssemblyStatus.READY) {
                chosen = plan;
                return status;
            }
            first = first == null ? status : first;
        }
        return first != null ? first : followsStation ? AssemblyStatus.READY : AssemblyStatus.PLAN_NEEDED;
    }

    @Nullable
    private Plan ownPlan() {
        ItemStack stack = stack(AssemblyKind.FIRST_SUPPLY_SLOT);
        if (own == null || !own.isFrom(stack)) {
            own = Plan.read(stack);
        }
        return own;
    }

    private AssemblyStatus check(Plan plan) {
        if (plan.design().isEmpty() || plan.parts() == null) {
            refusal = plan.partsRefusal() == null ? ErcIssue.Code.BAD_CIRCUIT : plan.partsRefusal();
            return AssemblyStatus.REFUSED;
        }
        Optional<BoardCompiler.Outcome> outcome = BoardCompiler.request(plan.design().get(), plan.fingerprint());
        if (outcome.isEmpty()) {
            return AssemblyStatus.CHECKING;
        }
        if (outcome.get() instanceof BoardCompiler.Refused refused) {
            refusal = refused.issue().code();
            return AssemblyStatus.REFUSED;
        }
        return AssemblyStatus.READY;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return panel.transmuteCopy(ModItems.ETCHED_PANEL, 1);
    }

    @Override
    ItemStack look(ItemStack panel, double position) {
        return position < ETCHED_AT ? panel : ModItems.ETCHED_PANEL.toStack();
    }

    /** Cassée en plein travail, elle rend le panneau nu : son tracé n'est pas fini, et la commande est à compléter. */
    @Override
    List<ItemStack> refund(ItemStack panel) {
        SupervisionStationBlockEntity station = supervisor().get(level);
        if (station != null) {
            station.panelReturned(order(panel), boards(panel));
        }
        return List.of(ModItems.COPPER_CLAD_PANEL.toStack());
    }
}
