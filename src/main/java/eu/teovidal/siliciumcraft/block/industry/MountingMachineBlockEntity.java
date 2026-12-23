package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.MountedParts;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.menu.AssemblyMenu;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * Machine qui pose des composants sur un panneau : placeuse ou inséreuse. Elle les prend un par un dans ses
 * chargeurs ; on peut donc les recharger en cours de route. S'il en manque un, elle attend, panneau en place.
 *
 * <p>Chacune ne pose que sa part du plan ({@link AssemblyKind#share}).
 */
abstract class MountingMachineBlockEntity extends AssemblyMachineBlockEntity {

    /** Chargeurs d'un même composant qu'un bras ou un convoyeur peut remplir, au plus. */
    private static final int MAX_FEEDERS_PER_PART = 2;

    private static final String JOB_KEY = "job_plan";
    private static final String JOB_DIP_KEY = "job_dip";

    private final MountedParts mounted = new MountedParts();
    /** Copie du plan suivi : retirer l'original ne change rien au panneau commencé. */
    private ItemStack jobPlan = ItemStack.EMPTY;
    /** Vrai si les petites puces du panneau en cours sont en DIP. */
    private boolean jobDip;

    /** Plans lus, longs à relire : celui du panneau en cours, celui de l'emplacement, celui du panneau qui attend. */
    @Nullable
    private Plan job;
    @Nullable
    private Plan own;
    @Nullable
    private Plan carried;
    /** Dernière part calculée, et ce dont elle dépend. */
    private PartsList shareOf = PartsList.EMPTY;
    private boolean shareDip;
    private PartsList share = PartsList.EMPTY;

    MountingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return composants posés par tick, à puissance nominale */
    abstract double partsPerTick();

    /** @return durée minimale d'un panneau, en ticks */
    abstract double minTicks();

    /**
     * @param panel panneau à travailler ; vide pour un plan à venir
     * @return vrai si ses puces de 40 broches au plus sont en DIP
     */
    abstract boolean smallChipsInDip(ItemStack panel);

    /** @return {@link AssemblyStatus#READY}, ou ce qui empêche de travailler ce panneau, son plan étant bon */
    abstract AssemblyStatus check(ItemStack panel, Plan plan);

    /** @return ce que devient le panneau */
    abstract ItemStack result(ItemStack panel, Plan plan, boolean smallChipsInDip);

    // ---- Plans -----------------------------------------------------------------------------------

    @Nullable
    private static Plan reread(@Nullable Plan known, ItemStack stack) {
        return known != null && known.isFrom(stack) ? known : Plan.read(stack);
    }

    @Nullable
    private Plan ownPlan() {
        own = reread(own, stack(AssemblyKind.FIRST_SUPPLY_SLOT));
        return own;
    }

    @Nullable
    private Plan jobPlan() {
        job = reread(job, jobPlan);
        return job;
    }

    private static boolean isFor(@Nullable Plan plan, DesignRef wanted) {
        return plan != null && plan.fingerprint().equals(wanted.fingerprint());
    }

    /** @return l'item du plan de ce panneau : lui-même, dans la machine, ou au poste ; vide s'il est inconnu */
    private ItemStack planStack(ItemStack panel) {
        DesignRef wanted = design(panel);
        carried = reread(carried, panel); // un panneau déjà garni porte son plan
        if (isFor(carried, wanted)) {
            return panel;
        }
        if (isFor(ownPlan(), wanted)) {
            return stack(AssemblyKind.FIRST_SUPPLY_SLOT);
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        return station == null ? ItemStack.EMPTY : station.planStack(wanted.fingerprint());
    }

    @Nullable
    private Plan planOf(ItemStack panel) {
        DesignRef wanted = design(panel);
        carried = reread(carried, panel);
        if (isFor(carried, wanted)) {
            return carried;
        }
        if (isFor(ownPlan(), wanted)) {
            return ownPlan();
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        return station == null ? null : station.plan(wanted.fingerprint());
    }

    /** @return le plan du panneau en cours, sinon celui du panneau qui attend, sinon celui de l'emplacement */
    @Nullable
    private Plan currentPlan() {
        if (isBusy()) {
            return jobPlan();
        }
        ItemStack next = stack(AssemblyKind.PANEL_SLOT);
        Plan plan = design(next) == null ? null : planOf(next);
        return plan == null ? ownPlan() : plan;
    }

    @Override
    final int currentPlanSlot() {
        Plan current = currentPlan();
        if (current == null) {
            return NO_SLOT;
        }
        Plan mine = ownPlan();
        if (mine != null && mine.fingerprint().equals(current.fingerprint())) {
            return AssemblyKind.FIRST_SUPPLY_SLOT;
        }
        ItemStack next = stack(AssemblyKind.PANEL_SLOT);
        carried = reread(carried, next);
        return carried != null && carried.fingerprint().equals(current.fingerprint())
                ? AssemblyKind.PANEL_SLOT : NO_SLOT;
    }

    /** {@inheritDoc} Une empreinte réduite à 15 bits : une valeur de menu voyage sur 16 bits signés. */
    @Override
    final int currentPlanId() {
        Plan current = currentPlan();
        return current == null ? AssemblyMenu.NO_PLAN_ID : AssemblyMenu.planId(current.fingerprint());
    }

    @Override
    final boolean isCurrentDip() {
        return isBusy() ? jobDip : smallChipsInDip(stack(AssemblyKind.PANEL_SLOT));
    }

    // ---- Part de cette machine -----------------------------------------------------------------------

    private PartsList share(PartsList parts, boolean smallChipsInDip) {
        if (parts != shareOf || smallChipsInDip != shareDip) {
            shareOf = parts;
            shareDip = smallChipsInDip;
            share = kind().share(parts, smallChipsInDip);
        }
        return share;
    }

    /** @return ce que cette machine pose sur chaque carte du panneau en cours */
    private PartsList jobShare() {
        Plan plan = jobPlan();
        return plan == null || plan.parts() == null ? PartsList.EMPTY : share(plan.parts(), jobDip);
    }

    /** @return ce qu'elle pose, ou poserait, d'après le plan suivi */
    private PartsList currentShare() {
        Plan plan = currentPlan();
        return plan == null || plan.parts() == null ? PartsList.EMPTY : share(plan.parts(), isCurrentDip());
    }

    // ---- Travail ---------------------------------------------------------------------------------

    @Override
    final AssemblyStatus prepare(ItemStack panel) {
        Plan plan = planOf(panel);
        if (plan == null) {
            return AssemblyStatus.NO_PLAN;
        }
        if (plan.parts() == null) {
            refusal = plan.partsRefusal() == null ? ErcIssue.Code.BAD_CIRCUIT : plan.partsRefusal();
            return AssemblyStatus.REFUSED;
        }
        AssemblyStatus checked = check(panel, plan);
        if (checked != AssemblyStatus.READY) {
            return checked;
        }
        boolean dip = smallChipsInDip(panel);
        if (!stack(kind().outputSlot()).isEmpty() && !fits(kind().outputSlot(), result(panel, plan, dip))) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        return missingPart(share(plan.parts(), dip), 1) == null ? AssemblyStatus.READY : AssemblyStatus.MISSING_PARTS;
    }

    @Override
    final double start(ItemStack panel) {
        jobDip = smallChipsInDip(panel);
        jobPlan = planStack(panel).copyWithCount(1);
        return Math.max(minTicks(), needed(panel) / partsPerTick());
    }

    private int needed(ItemStack panel) {
        return jobShare().total() * boards(panel);
    }

    @Override
    final AssemblyStatus process(ItemStack panel) {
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
    final ItemStack finish(ItemStack panel) {
        Plan plan = jobPlan();
        ItemStack finished = plan == null ? panel : result(panel, plan, jobDip);
        mounted.clear();
        jobPlan = ItemStack.EMPTY;
        return finished;
    }

    // ---- Chargeurs -------------------------------------------------------------------------------

    /** @return ce que distribue ce chargeur : le composant de la bobine, ou la pièce elle-même */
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
        PartsList parts = jobShare();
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
                return Component.literal(chip.name() + " " + chip.key().tier().name() + " "
                        + kind().chipBox().name());
            }
        }
        return null;
    }

    @Override
    public final Component report() {
        Component missing = status() == AssemblyStatus.MISSING_PARTS ? missingPart(currentShare(), currentBoards())
                : null;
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
    public final Map<String, Integer> requiredComponents() {
        int boards = currentBoards();
        Map<String, Integer> required = new HashMap<>(currentShare().discrete().counts());
        required.replaceAll((id, count) -> count * boards);
        return required;
    }

    @Override
    public final int ownedComponents(String kindId) {
        int owned = mounted.count(kindId);
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            if (MountedParts.componentId(part(stack(slot))).equals(kindId)) {
                owned += count(stack(slot));
            }
        }
        return owned;
    }

    @Override
    public final List<PartsList.Chips> requiredChips() {
        int boards = currentBoards();
        return currentShare().chips().stream().map(chip -> chip.withCount(chip.count() * boards)).toList();
    }

    @Override
    public final int ownedChips(ChipKey key) {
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
     * Un bras ne charge que ce que demande un plan connu, et le second chargeur d'un composant seulement s'il
     * reste de la place pour ceux qui n'en ont aucun. Sans cette règle, un coffre en vrac boucherait tout.
     */
    @Override
    final boolean isWanted(int slot, ItemStack stack) {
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

    /** @return les pièces de tous les plans connus que cette machine pose, ou pourrait poser */
    private Set<Object> wantedParts() {
        Set<Object> wanted = new HashSet<>();
        addParts(wanted, currentShare()); // dans le boîtier du panneau en cours, même si le réglage a changé
        boolean dip = smallChipsInDip(ItemStack.EMPTY);
        Plan mine = ownPlan();
        if (mine != null && mine.parts() != null) {
            addParts(wanted, kind().share(mine.parts(), dip));
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        if (station != null) {
            station.activePlans().stream().map(Plan::parts).filter(Objects::nonNull)
                    .forEach(parts -> addParts(wanted, kind().share(parts, dip)));
        }
        return wanted;
    }

    private static void addParts(Set<Object> wanted, PartsList parts) {
        wanted.addAll(parts.discrete().counts().keySet());
        parts.chips().forEach(chip -> wanted.add(chip.key()));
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
        tag.putBoolean(JOB_DIP_KEY, jobDip);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mounted.load(tag, registries);
        jobPlan = ItemStack.parseOptional(registries, tag.getCompound(JOB_KEY));
        jobDip = tag.getBoolean(JOB_DIP_KEY);
    }
}
