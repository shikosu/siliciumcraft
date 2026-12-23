package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.MountedParts;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Placeuse : pose les composants sur un panneau couvert de pâte. Elle les prend un par un dans ses chargeurs ;
 * on peut donc les recharger en cours de route. S'il en manque un, elle attend, panneau en place.
 */
final class PickAndPlaceBlockEntity extends AssemblyMachineBlockEntity {

    /** Composants posés par tick à puissance nominale : 40 par seconde. */
    private static final double PARTS_PER_TICK = 2.0;
    /** Durée minimale d'un panneau, en ticks (2 s). */
    private static final double MIN_TICKS = 40;
    /** Bobines d'un même composant qu'un bras ou un convoyeur peut charger, au plus. */
    private static final int MAX_FEEDERS_PER_PART = 2;

    private static final String JOB_KEY = "job_plan";

    private final MountedParts mounted = new MountedParts();
    /** Copie du plan suivi : retirer l'original ne change rien au panneau commencé. */
    private ItemStack jobPlan = ItemStack.EMPTY;
    /** Plans lus, longs à relire : celui du panneau en cours, et celui de l'emplacement. */
    @Nullable
    private Plan job;
    @Nullable
    private Plan own;

    PickAndPlaceBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    // ---- Plans -----------------------------------------------------------------------------------

    @Nullable
    private Plan ownPlan() {
        ItemStack stack = stack(AssemblyKind.FIRST_SUPPLY_SLOT);
        if (own == null || !own.isFrom(stack)) {
            own = Plan.read(stack);
        }
        return own;
    }

    @Nullable
    private Plan jobPlan() {
        if (job == null || !job.isFrom(jobPlan)) {
            job = Plan.read(jobPlan);
        }
        return job;
    }

    /** @return l'item du plan de ce panneau, dans la machine ou au poste ; vide s'il est inconnu */
    private ItemStack planStack(DesignRef wanted) {
        Plan mine = ownPlan();
        if (mine != null && mine.fingerprint().equals(wanted.fingerprint())) {
            return stack(AssemblyKind.FIRST_SUPPLY_SLOT);
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        return station == null ? ItemStack.EMPTY : station.planStack(wanted.fingerprint());
    }

    /** @return le plan du panneau en cours, sinon celui du panneau qui attend, sinon celui de l'emplacement */
    @Nullable
    private Plan currentPlan() {
        if (isBusy()) {
            return jobPlan();
        }
        DesignRef next = design(stack(AssemblyKind.PANEL_SLOT));
        Plan plan = next == null ? null : planOf(next);
        return plan == null ? ownPlan() : plan;
    }

    @Nullable
    private Plan planOf(DesignRef wanted) {
        Plan mine = ownPlan();
        if (mine != null && mine.fingerprint().equals(wanted.fingerprint())) {
            return mine;
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        return station == null ? null : station.plan(wanted.fingerprint());
    }

    @Override
    boolean isFollowingOwnPlan() {
        return currentPlan() != null && ownPlan() != null
                && currentPlan().fingerprint().equals(ownPlan().fingerprint());
    }

    // ---- Travail ---------------------------------------------------------------------------------

    /** Les bobines vides sortent même à l'arrêt : sinon, une sortie vidée trop tard laisserait des chargeurs pris. */
    @Override
    AssemblyStatus work() {
        returnEmptyReels();
        return super.work();
    }

    @Override
    AssemblyStatus prepare(ItemStack panel) {
        Plan plan = planOf(design(panel));
        if (plan == null) {
            return AssemblyStatus.NO_PLAN;
        }
        if (plan.parts() == null) {
            refusal = plan.partsRefusal() == null ? ErcIssue.Code.BAD_CIRCUIT : plan.partsRefusal();
            return AssemblyStatus.REFUSED;
        }
        if (Mounting.needsThroughHole(plan.parts())) {
            return AssemblyStatus.THROUGH_HOLE;
        }
        if (!stack(kind().outputSlot()).isEmpty()
                && !fits(kind().outputSlot(), populated(panel, plan))) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        return missingPart(plan.parts(), 1) == null ? AssemblyStatus.READY : AssemblyStatus.MISSING_PARTS;
    }

    @Override
    double start(ItemStack panel) {
        jobPlan = planStack(design(panel)).copyWithCount(1);
        return Math.max(MIN_TICKS, needed(panel) / PARTS_PER_TICK);
    }

    private int needed(ItemStack panel) {
        Plan plan = jobPlan();
        return plan == null || plan.parts() == null ? 0 : plan.parts().total() * boards(panel);
    }

    @Override
    AssemblyStatus process(ItemStack panel) {
        int needed = needed(panel);
        int done = mounted.total();
        double perPart = needed == 0 ? duration : duration / needed;
        if (done < needed && feeder(panel) < 0) {
            progress = Math.min(progress, perPart * done);
            pause();
            return AssemblyStatus.MISSING_PARTS;
        }
        AssemblyStatus result = advance(duration);
        while (done < needed && progress + EPSILON_TICKS >= perPart * (done + 1)) {
            int slot = feeder(panel);
            if (slot < 0) {
                progress = perPart * done;
                break;
            }
            mounted.add(part(stack(slot)), 1);
            takeOne(slot);
            done++;
        }
        return result;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        Plan plan = jobPlan();
        mounted.clear();
        jobPlan = ItemStack.EMPTY;
        return plan == null ? panel : populated(panel, plan);
    }

    private static ItemStack populated(ItemStack panel, Plan plan) {
        ItemStack result = panel.transmuteCopy(ModItems.POPULATED_PANEL, 1);
        plan.design().ifPresent(design -> BoardStacks.write(result, design));
        return result;
    }

    // ---- Chargeurs -------------------------------------------------------------------------------

    /** @return ce que distribue ce chargeur : le composant de la bobine, ou la puce elle-même */
    private static ItemStack part(ItemStack feeder) {
        ReelContent content = feeder.get(ModDataComponents.REEL);
        return content == null ? feeder : new ItemStack(content.item());
    }

    private static int count(ItemStack feeder) {
        ReelContent content = feeder.get(ModDataComponents.REEL);
        return content == null ? feeder.getCount() : content.count();
    }

    /** @return un chargeur qui a une pièce à poser sur ce panneau ; −1 s'il n'y en a pas */
    private int feeder(ItemStack panel) {
        PartsList parts = jobPlan().parts();
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            if (!stack(slot).isEmpty() && mounted.missing(parts, boards(panel), part(stack(slot))) > 0) {
                return slot;
            }
        }
        return -1;
    }

    private void takeOne(int slot) {
        ItemStack feeder = stack(slot);
        ReelContent content = feeder.get(ModDataComponents.REEL);
        if (content == null) {
            items().extractItem(slot, 1, false);
        } else if (content.count() > 1) {
            ItemStack reel = feeder.copy();
            reel.set(ModDataComponents.REEL, content.withCount(content.count() - 1));
            items().setStackInSlot(slot, reel);
        } else {
            items().setStackInSlot(slot, ModItems.EMPTY_REEL.toStack());
        }
    }

    /** Sort les bobines vides des chargeurs. Celles qui ne tiennent pas dans la sortie y restent en attendant. */
    private void returnEmptyReels() {
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            ItemStack stack = stack(slot);
            if (stack.is(ModItems.EMPTY_REEL.get()) && fits(kind().wasteSlot(), stack)) {
                store(kind().wasteSlot(), stack);
                items().setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    // ---- Besoins ---------------------------------------------------------------------------------

    /** @return le nom d'une pièce dont il reste moins que nécessaire pour ces cartes ; {@code null} si tout y est */
    @Nullable
    private Component missingPart(PartsList parts, int copies) {
        for (Map.Entry<String, Integer> line : parts.discrete().counts().entrySet()) {
            if (ownedComponents(line.getKey()) < line.getValue() * copies) {
                return ModItems.forComponent(line.getKey()).map(Item::getDescription)
                        .orElse(Component.literal(line.getKey()));
            }
        }
        for (PartsList.Chips chip : parts.chips()) {
            if (ownedChips(chip.key()) < chip.count() * copies) {
                return Component.literal(chip.name() + " " + chip.key().tier().name());
            }
        }
        return null;
    }

    @Override
    public Component report() {
        Plan plan = status() == AssemblyStatus.MISSING_PARTS ? currentPlan() : null;
        Component missing = plan == null || plan.parts() == null ? null : missingPart(plan.parts(), currentBoards());
        return missing == null ? super.report() : Component.translatable(MISSING_KEY, missing);
    }

    /** @return le nombre de cartes du panneau en cours, ou qui attend, ou que l'on ferait avec ce plan */
    private int currentBoards() {
        ItemStack panel = isBusy() ? inside() : stack(AssemblyKind.PANEL_SLOT);
        if (!panel.isEmpty()) {
            return boards(panel);
        }
        Plan plan = currentPlan();
        return plan == null || plan.parts() == null ? 1 : PanelLayout.boards(plan.parts().total());
    }

    @Override
    public Map<String, Integer> requiredComponents() {
        Plan plan = currentPlan();
        if (plan == null || plan.parts() == null) {
            return Map.of();
        }
        int boards = currentBoards();
        Map<String, Integer> required = new HashMap<>(plan.parts().discrete().counts());
        required.replaceAll((id, count) -> count * boards);
        return required;
    }

    @Override
    public int ownedComponents(String kindId) {
        int owned = mounted.count(kindId);
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            if (MountedParts.componentId(part(stack(slot))).equals(kindId)) {
                owned += count(stack(slot));
            }
        }
        return owned;
    }

    @Override
    public List<PartsList.Chips> requiredChips() {
        Plan plan = currentPlan();
        if (plan == null || plan.parts() == null) {
            return List.of();
        }
        int boards = currentBoards();
        return plan.parts().chips().stream()
                .map(chip -> new PartsList.Chips(chip.key(), chip.name(), chip.count() * boards)).toList();
    }

    @Override
    public int ownedChips(ChipKey key) {
        int owned = mounted.count(key);
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            if (key.equals(MountedParts.chipKey(stack(slot)))) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
    }

    // ---- Approvisionnement automatique ---------------------------------------------------------------

    /**
     * Un bras ne charge que ce que demande un plan connu, et la seconde bobine d'un composant seulement s'il
     * reste de la place pour ceux qui n'en ont aucune. Sans cette règle, un coffre en vrac boucherait tout.
     */
    @Override
    boolean isWanted(int slot, ItemStack stack) {
        if (slot < AssemblyKind.SECOND_SUPPLY_SLOT || slot >= kind().outputSlot()) {
            return true;
        }
        Set<Object> wanted = wantedParts();
        Object offered = identity(stack);
        if (!wanted.remove(offered)) {
            return false;
        }
        int feeders = 0;
        int free = 0;
        for (int i = AssemblyKind.SECOND_SUPPLY_SLOT; i < kind().outputSlot(); i++) {
            Object loaded = stack(i).isEmpty() ? null : identity(stack(i));
            if (loaded == null) {
                free++;
            } else if (loaded.equals(offered)) {
                feeders++;
            } else {
                wanted.remove(loaded);
            }
        }
        boolean tops = !stack(slot).isEmpty();
        return tops || feeders == 0 || feeders < MAX_FEEDERS_PER_PART && free > wanted.size();
    }

    /** @return ce qui distingue une pièce d'une autre : l'identité d'une puce, ou le type d'un composant */
    private static Object identity(ItemStack feeder) {
        ChipKey chip = MountedParts.chipKey(feeder);
        return chip != null ? chip : MountedParts.componentId(part(feeder));
    }

    private Set<Object> wantedParts() {
        List<Plan> plans = new ArrayList<>();
        SupervisionStationBlockEntity station = supervisor().get(level);
        if (station != null) {
            plans.addAll(station.activePlans());
        }
        plans.add(ownPlan());
        plans.add(currentPlan());
        Set<Object> wanted = new HashSet<>();
        for (Plan plan : plans) {
            if (plan != null && plan.parts() != null) {
                wanted.addAll(plan.parts().discrete().counts().keySet());
                plan.parts().chips().forEach(chip -> wanted.add(chip.key()));
            }
        }
        return wanted;
    }

    // ---- Sauvegarde ------------------------------------------------------------------------------

    @Override
    void dropContents() {
        super.dropContents();
        mounted.takeAll().forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        mounted.save(tag, registries);
        tag.put(JOB_KEY, jobPlan.saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mounted.load(tag, registries);
        jobPlan = ItemStack.parseOptional(registries, tag.getCompound(JOB_KEY));
    }
}
