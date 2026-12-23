package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.MountedParts;
import eu.teovidal.siliciumcraft.fabrication.SeriesRecipe;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ligne de composants en série : des matières et une bobine vide donnent une bobine pleine.
 *
 * <p>Elle travaille en flux tiré. Chaque colonne porte un modèle, et une bobine pleine d'avance dessous ; prendre cette
 * bobine suffit à en relancer une. Les modèles se servent à tour de rôle.
 */
final class SeriesLineBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée d'une bobine, en ticks : 20 s pour les passifs, 30 s pour les semi-conducteurs. */
    private static final double PASSIVES_TICKS = 400;
    private static final double DISCRETES_TICKS = 600;

    /** Pièces visibles sur le tapis, et durée de leur traversée en ticks. */
    private static final int VISIBLE_PARTS = 6;
    private static final double CROSSING_TICKS = 120;

    private static final String COLUMN_KEY = "column";
    private static final String TAKEN_KEY = "taken";

    /** Colonne du modèle en cours, ou du dernier fabriqué. */
    private int column;
    /** Ce que le travail en cours a consommé, pour le rendre tel quel si la ligne est cassée. */
    private final List<ItemStack> taken = new ArrayList<>();
    /** Première matière qui manque ; {@code null} s'il n'en manque pas. */
    @Nullable
    private Component missing;

    SeriesLineBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    AssemblyStatus work() {
        if (isBusy()) {
            AssemblyStatus result = advance(duration);
            if (isDone(result)) {
                items().setStackInSlot(kind().outputSlot() + column,
                        ComponentReelItem.of(new ReelContent(inside().getItem(), ReelContent.CAPACITY)));
                taken.clear();
                end();
            }
            return result;
        }
        pause();
        ControlPins.Command wired = isRemote() ? command(Direction.UP).orElse(ControlPins.Command.NONE)
                : ControlPins.Command.NONE;
        SupervisionStationBlockEntity station = isRemote() && !wired.run() ? supervisor().get(level) : null;
        boolean ordered = isRemote() ? wired.run() || station != null : cycleRequested;
        cycleRequested = false;
        int selected = wired.run() ? wired.select() : 0;
        AssemblyStatus result = selected == 0 ? AssemblyStatus.NO_MODEL : AssemblyStatus.EMPTY_COLUMN;
        for (int i = 1; i <= SeriesRecipe.COLUMNS; i++) {
            int candidate = (column + i) % SeriesRecipe.COLUMNS;
            ItemStack model = stack(AssemblyKind.SECOND_SUPPLY_SLOT + candidate);
            if (model.isEmpty() || selected != 0 && selected != candidate + 1) {
                continue;
            }
            AssemblyStatus found = station != null && !station.needsPart(MountedParts.componentId(model))
                    ? AssemblyStatus.AWAITING_ORDER : check(candidate, model);
            if (found == AssemblyStatus.READY) {
                if (ordered) {
                    start(candidate, model);
                }
                return found;
            }
            result = moreUseful(result, found);
        }
        return result;
    }

    /** Entre deux raisons de ne rien faire : une panne d'abord, puis un stock plein, puis l'absence de commande. */
    private static AssemblyStatus moreUseful(AssemblyStatus known, AssemblyStatus found) {
        boolean nothingKnown = known == AssemblyStatus.NO_MODEL || known == AssemblyStatus.EMPTY_COLUMN
                || known == AssemblyStatus.AWAITING_ORDER;
        return nothingKnown || found.isFault() && !known.isFault() ? found : known;
    }

    private AssemblyStatus check(int candidate, ItemStack model) {
        SeriesRecipe recipe = SeriesRecipe.of(kind(), model).orElse(null);
        if (recipe == null) {
            return AssemblyStatus.NO_MODEL;
        }
        ItemStack reel = stack(kind().outputSlot() + candidate);
        if (!reel.isEmpty()) {
            // Le modèle a pu changer après coup : la bobine d'un autre composant bloque la colonne.
            return ComponentReelItem.isReelOf(reel, model.getItem())
                    ? AssemblyStatus.STOCKED : AssemblyStatus.OTHER_REEL;
        }
        if (stack(AssemblyKind.PANEL_SLOT).isEmpty()) {
            return AssemblyStatus.NO_REEL;
        }
        for (SeriesRecipe.Material material : recipe.materials()) {
            if (IntStream.range(0, kind().outputSlot()).filter(slot -> holds(slot, material))
                    .map(slot -> stack(slot).getCount()).sum() < material.count()) {
                missing = material.choices().get().getFirst().getHoverName();
                return AssemblyStatus.MISSING_MATERIALS;
            }
        }
        return AssemblyStatus.READY;
    }

    private boolean holds(int slot, SeriesRecipe.Material material) {
        return kind().isMaterialSlot(slot) && material.test().test(stack(slot));
    }

    private void start(int candidate, ItemStack model) {
        column = candidate;
        taken.clear();
        taken.add(items().extractItem(AssemblyKind.PANEL_SLOT, 1, false));
        for (SeriesRecipe.Material material : SeriesRecipe.of(kind(), model).orElseThrow().materials()) {
            int left = material.count();
            for (int slot = 0; slot < kind().outputSlot() && left > 0; slot++) {
                if (holds(slot, material)) {
                    ItemStack used = items().extractItem(slot, left, false);
                    left -= used.getCount();
                    taken.add(used);
                }
            }
        }
        // La pièce, pas la bobine : c'est elle qu'on voit défiler.
        begin(model.copyWithCount(1), kind() == AssemblyKind.PASSIVES_LINE ? PASSIVES_TICKS : DISCRETES_TICKS);
    }

    @Override
    AssemblyStatus prepare(ItemStack panel) {
        throw new UnsupportedOperationException("Une ligne de composants ne travaille pas de panneau");
    }

    @Override
    double start(ItemStack panel) {
        throw new UnsupportedOperationException("Une ligne de composants ne travaille pas de panneau");
    }

    @Override
    ItemStack finish(ItemStack panel) {
        throw new UnsupportedOperationException("Une ligne de composants ne travaille pas de panneau");
    }

    /** Cassée en plein travail, elle rend la bobine vide et les matières mêmes qu'elle avait prises. */
    @Override
    List<ItemStack> refund(ItemStack work) {
        return List.copyOf(taken);
    }

    /** Les bobines ne sont pas des cartes : une commande n'attend pas après elles. */
    @Override
    public boolean isHoldingWork() {
        return false;
    }

    @Override
    public Component report() {
        return status() == AssemblyStatus.MISSING_MATERIALS && missing != null
                ? Component.translatable(MISSING_KEY, missing) : super.report();
    }

    /** Les modèles se posent à la main ; une même matière n'occupe qu'un emplacement. */
    @Override
    boolean isWanted(int slot, ItemStack stack) {
        return !kind().isModelSlot(slot) && IntStream.range(0, kind().outputSlot()).noneMatch(other -> other != slot
                && kind().isMaterialSlot(other) && ItemStack.isSameItem(stack(other), stack));
    }

    /** Des pièces à la file, d'un bout à l'autre du tapis. */
    @Override
    public List<PanelView> panels(double partialTick) {
        if (inside().isEmpty()) {
            return List.of();
        }
        double shift = (progress + speed() * partialTick) * VISIBLE_PARTS / CROSSING_TICKS % 1;
        return IntStream.range(0, VISIBLE_PARTS)
                .mapToObj(i -> new PanelView(inside(), (i + shift) / VISIBLE_PARTS)).toList();
    }

    // ---- Sauvegarde ------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(COLUMN_KEY, column);
        ListTag consumed = new ListTag();
        taken.forEach(stack -> consumed.add(stack.save(registries)));
        tag.put(TAKEN_KEY, consumed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        column = Math.clamp(tag.getInt(COLUMN_KEY), 0, SeriesRecipe.COLUMNS - 1);
        taken.clear();
        tag.getList(TAKEN_KEY, Tag.TAG_COMPOUND)
                .forEach(saved -> ItemStack.parse(registries, saved).ifPresent(taken::add));
    }
}
