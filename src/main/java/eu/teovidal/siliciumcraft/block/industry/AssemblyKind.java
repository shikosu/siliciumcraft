package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.fabrication.MountedParts;
import eu.teovidal.siliciumcraft.fabrication.SeriesRecipe;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import java.util.Arrays;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Machines de la ligne de montage ({@code docs/14-INDUSTRIE.md}).
 *
 * <p>Emplacements, dans cet ordre : le panneau qui arrive, les matières, le panneau fini, puis les bobines
 * vides pour la placeuse.
 */
public enum AssemblyKind implements StringRepresentable {

    /**
     * Bobine vide + matières → bobine pleine de composants passifs. Entrées : la céramique, puis neuf modèles, puis
     * neuf matières ; en sortie, une bobine par modèle.
     */
    PASSIVES_LINE("passives_line", 3, 24.0, 360.0, 1 + 2 * SeriesRecipe.COLUMNS, SeriesRecipe.COLUMNS),
    /** La même pour les diodes et les transistors, à partir de tranches de silicium. */
    DISCRETES_LINE("discretes_line", 3, 48.0, 600.0, 1 + 2 * SeriesRecipe.COLUMNS, SeriesRecipe.COLUMNS),
    /** Panneau cuivré + plan → panneau gravé. Matière : le plan. */
    ETCHING_LINE("etching_line", 3, 24.0, 360.0, 1, 1),
    /** Panneaux gravés → panneaux percés. */
    SPINDLE_DRILL("spindle_drill", 2, 24.0, 240.0, 0, 1),
    /** Panneau percé + pâte, à travers un pochoir. Matières : la pâte, puis quatre pochoirs. */
    SCREEN_PRINTER("screen_printer", 1, 24.0, 96.0, 5, 1),
    /** Panneau pâté + composants. Matières : le plan, puis dix-huit chargeurs. */
    PICK_AND_PLACE("pick_and_place", 2, 24.0, 240.0, 19, 2),
    /** Panneau garni → panneau soudé. */
    REFLOW_OVEN("reflow_oven", 3, 48.0, 600.0, 0, 1),
    /** Panneau soudé en surface + composants traversants. Matières : le plan, puis neuf magasins. */
    INSERTER("inserter", 2, 24.0, 240.0, 10, 1),
    /** Panneau garni de composants traversants → panneau fini. Matière : la soudure. */
    WAVE_SOLDERER("wave_solderer", 3, 48.0, 600.0, 1, 1),
    /** Panneau fini → cartes. */
    DEPANELER("depaneler", 1, 24.0, 96.0, 0, 1),

    // Semi-conducteurs par lots : ce qui circule est une boîte de wafers, posée sur un port du dessus.

    /** Boîte vide + wafers → boîte pleine. Matières : les wafers. */
    POD_LOADER("pod_loader", 2, 24.0, 96.0, 4, 1),
    /** Lot + masques + résine → lot insolé. Matières : la machine de lithographie, 4 jeux de masques, la résine. */
    PHOTO_CELL("photo_cell", 3, 48.0, 960.0, 9, 1),
    /** Lot insolé + matière de la couche → lot avec une couche de plus. */
    PROCESS_CELL("process_cell", 3, 48.0, 1_200.0, 9, 1),
    /** Lot fini + plan + boîtiers → puces. Matières : 4 plans, puis les boîtiers ; en sortie, la boîte vide d'abord. */
    WAFER_PROBER("wafer_prober", 2, 24.0, 240.0, 9, 10);

    /** Cases de la plus longue machine. */
    public static final int MAX_CELLS = 3;

    /** Panneau à travailler, bobines vides, ou boîte qui arrive. */
    public static final int PANEL_SLOT = 0;
    /** Pâte à braser, soudure, plan à suivre, ou support des composants. */
    public static final int FIRST_SUPPLY_SLOT = 1;
    /** Premier pochoir, premier chargeur, premier magasin ou premier modèle. */
    public static final int SECOND_SUPPLY_SLOT = 2;
    /** Première matière d'une ligne de composants, après ses modèles. */
    public static final int FIRST_MATERIAL_SLOT = SECOND_SUPPLY_SLOT + SeriesRecipe.COLUMNS;

    /** Jeux de masques d'une cellule de lithographie, et plans d'un testeur de lots. */
    static final int LIBRARY_SLOTS = 4;

    public static final Codec<AssemblyKind> CODEC = StringRepresentable.fromEnum(AssemblyKind::values);

    private final String id;
    private final int cells;
    private final double nominalV;
    private final double nominalW;
    private final int supplySlots;
    private final int outputs;

    AssemblyKind(String id, int cells, double nominalV, double nominalW, int supplySlots, int outputs) {
        this.id = id;
        this.cells = cells;
        this.nominalV = nominalV;
        this.nominalW = nominalW;
        this.supplySlots = supplySlots;
        this.outputs = outputs;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** @return longueur en cases */
    public int cells() {
        return cells;
    }

    public double nominalV() {
        return nominalV;
    }

    public double nominalW() {
        return nominalW;
    }

    /** @return vrai pour une ligne qui fabrique des composants, et non des cartes */
    public boolean isSeries() {
        return this == PASSIVES_LINE || this == DISCRETES_LINE;
    }

    /** @return vrai pour une machine à lots de wafers, dont les boîtes se posent sur le dessus */
    public boolean isPodMachine() {
        return podStage() != null;
    }

    /** @return ce que doit attendre une boîte pour entrer dans cette machine ; {@code null} si elle n'en prend pas */
    @Nullable
    public PodContent.Stage podStage() {
        return switch (this) {
            case POD_LOADER -> PodContent.Stage.EMPTY;
            case PHOTO_CELL -> PodContent.Stage.TO_EXPOSE;
            case PROCESS_CELL -> PodContent.Stage.TO_PROCESS;
            case WAFER_PROBER -> PodContent.Stage.FINISHED;
            default -> null;
        };
    }

    /** @return vrai si le lot repasse par cette machine à chaque couche */
    public boolean isInLotLoop() {
        return this == PHOTO_CELL || this == PROCESS_CELL;
    }

    /** @return la case du port où se posent les boîtes qui arrivent */
    int podInput() {
        return 1;
    }

    /** @return la case du port où se prennent les boîtes prêtes : la même, s'il n'y a qu'un port */
    int podOutput() {
        return cells - 1;
    }

    /** @return les emplacements des masques, ou des plans, d'une machine à lots */
    IntStream librarySlots() {
        int first = this == PHOTO_CELL ? SECOND_SUPPLY_SLOT : FIRST_SUPPLY_SLOT;
        return this == PHOTO_CELL || this == WAFER_PROBER ? IntStream.range(first, first + LIBRARY_SLOTS)
                : IntStream.empty();
    }

    /** @return vrai pour l'emplacement d'un jeu de masques, ou d'un plan, d'une machine à lots */
    public boolean isLibrarySlot(int slot) {
        return librarySlots().anyMatch(library -> library == slot);
    }

    /** @return l'emplacement du panneau fini, de la première bobine finie, ou de la boîte prête */
    public int outputSlot() {
        return FIRST_SUPPLY_SLOT + supplySlots;
    }

    /** @return l'emplacement des bobines vides ; il n'existe que pour la placeuse */
    public int wasteSlot() {
        return outputSlot() + 1;
    }

    public int slotCount() {
        return outputSlot() + outputs;
    }

    /**
     * Une boîte de wafers, elle, reste sur son port : poussée d'office dans la machine voisine, elle boucherait
     * l'entrée des lots qui reviennent.
     *
     * @return vrai si ce qui est là sort par le bout de la ligne ; les bobines vides de la placeuse, non
     */
    public boolean isProductSlot(int slot) {
        return isPodMachine() || isSeries() ? slot >= outputSlot() + (isPodMachine() ? 1 : 0) : slot == outputSlot();
    }

    /** @return vrai pour l'emplacement d'un modèle : un composant à reproduire, jamais consommé */
    public boolean isModelSlot(int slot) {
        return isSeries() && slot >= SECOND_SUPPLY_SLOT && slot < FIRST_MATERIAL_SLOT;
    }

    /** @return vrai pour l'emplacement d'une matière d'une ligne de composants, support compris */
    public boolean isMaterialSlot(int slot) {
        return isSeries() && (slot == FIRST_SUPPLY_SLOT || slot >= FIRST_MATERIAL_SLOT && slot < outputSlot());
    }

    /** @return la même chose que {@link #accepts(int, ItemStack)}, sans deux fois le même modèle */
    public boolean accepts(int slot, ItemStack stack, IItemHandler contents) {
        return accepts(slot, stack) && !(isModelSlot(slot)
                && IntStream.range(SECOND_SUPPLY_SLOT, FIRST_MATERIAL_SLOT).anyMatch(other -> other != slot
                        && ItemStack.isSameItem(contents.getStackInSlot(other), stack)));
    }

    /** @return vrai si l'item peut être déposé dans cet emplacement ; une sortie n'accepte rien */
    public boolean accepts(int slot, ItemStack stack) {
        if (slot >= outputSlot()) {
            return false;
        }
        return switch (this) {
            case PASSIVES_LINE, DISCRETES_LINE -> slot == PANEL_SLOT ? stack.is(ModItems.EMPTY_REEL.get())
                    : slot == FIRST_SUPPLY_SLOT ? SeriesRecipe.isBase(this, stack)
                    : isModelSlot(slot) ? SeriesRecipe.of(this, stack).isPresent()
                    : SeriesRecipe.isMaterial(this, stack) && !SeriesRecipe.isBase(this, stack);
            case ETCHING_LINE -> slot == PANEL_SLOT ? stack.is(ModItems.COPPER_CLAD_PANEL.get())
                    : SupervisionStationBlockEntity.isPlan(stack);
            case SPINDLE_DRILL -> stack.is(ModItems.ETCHED_PANEL.get());
            case SCREEN_PRINTER -> switch (slot) {
                case PANEL_SLOT -> stack.is(ModItems.DRILLED_PANEL.get());
                case FIRST_SUPPLY_SLOT -> stack.is(ModItems.SOLDER_PASTE.get());
                default -> stack.is(ModItems.STENCIL.get());
            };
            case PICK_AND_PLACE -> switch (slot) {
                case PANEL_SLOT -> stack.is(ModItems.PASTED_PANEL.get())
                        || AssemblyMachineBlockEntity.isThroughHoleOnly(stack);
                case FIRST_SUPPLY_SLOT -> SupervisionStationBlockEntity.isPlan(stack);
                default -> stack.has(ModDataComponents.REEL) || isChip(stack, chipBox());
            };
            case REFLOW_OVEN -> stack.is(ModItems.POPULATED_PANEL.get())
                    || AssemblyMachineBlockEntity.isThroughHoleOnly(stack);
            case INSERTER -> switch (slot) {
                // Un panneau percé, sans détour par le four, si tout son plan est traversant.
                case PANEL_SLOT -> stack.is(ModItems.ASSEMBLED_PANEL.get()) || stack.is(ModItems.DRILLED_PANEL.get());
                case FIRST_SUPPLY_SLOT -> SupervisionStationBlockEntity.isPlan(stack);
                default -> Mounting.isThroughHole(MountedParts.componentId(stack)) || isChip(stack, chipBox());
            };
            case WAVE_SOLDERER -> slot == PANEL_SLOT
                    // Un panneau sans composant traversant la traverse sans être soudé.
                    ? stack.is(ModItems.INSERTED_PANEL.get()) || stack.is(ModItems.ASSEMBLED_PANEL.get())
                    : stack.is(ModItems.SOLDER_BAR.get());
            case DEPANELER -> stack.is(ModItems.ASSEMBLED_PANEL.get()) || stack.is(ModItems.WAVE_SOLDERED_PANEL.get());
            case POD_LOADER, PHOTO_CELL, PROCESS_CELL, WAFER_PROBER -> slot == PANEL_SLOT
                    ? stack.is(ModItems.WAFER_POD.get()) && WaferPodItem.stage(stack) == podStage()
                    : acceptsLotSupply(slot, stack);
        };
    }

    private boolean acceptsLotSupply(int slot, ItemStack stack) {
        return switch (this) {
            case POD_LOADER -> stack.has(ModDataComponents.WAFER);
            case PHOTO_CELL -> slot == FIRST_SUPPLY_SLOT ? LotProcesses.opticsTier(stack).isPresent()
                    : stack.is(isLibrarySlot(slot) ? ModItems.MASK_SET.get() : ModItems.PHOTORESIST.get());
            case PROCESS_CELL -> Arrays.stream(ProcessStep.Material.values())
                    .anyMatch(material -> LotProcesses.isMaterial(stack, material));
            case WAFER_PROBER -> isLibrarySlot(slot)
                    ? stack.is(ModItems.LOGIC_PLAN.get()) || stack.is(ModItems.MACRO_PLAN.get())
                    : stack.is(ModItems.DIP_PACKAGE.get()) || stack.is(ModItems.QFP_PACKAGE.get());
            default -> false;
        };
    }

    /** @return vrai si la machine chauffe : son ordre est alors « reste allumée », pas « un cycle » */
    public boolean isHeated() {
        return this == REFLOW_OVEN || this == WAVE_SOLDERER;
    }

    /** @return les pièces d'un plan que pose cette machine ; aucune si elle n'en pose pas */
    public PartsList share(PartsList parts, boolean smallChipsInDip) {
        return switch (this) {
            case PICK_AND_PLACE -> Mounting.surface(parts, smallChipsInDip);
            case INSERTER -> Mounting.throughHole(parts, smallChipsInDip);
            default -> PartsList.EMPTY;
        };
    }

    /** @return le boîtier des puces que pose cette machine ; {@code null} si elle n'en pose pas */
    @Nullable
    public ChipPackage chipBox() {
        return this == PICK_AND_PLACE ? ChipPackage.QFP : this == INSERTER ? ChipPackage.DIP : null;
    }

    /** @return nombre d'objets que tient un emplacement : une seule bobine par chargeur, un seul modèle */
    public int stackLimit(int slot, ItemStack stack) {
        boolean single = stack.has(ModDataComponents.REEL) || isModelSlot(slot) || isLibrarySlot(slot)
                || this == PHOTO_CELL && slot == FIRST_SUPPLY_SLOT;
        return single ? 1 : stack.getMaxStackSize();
    }

    private static boolean isChip(ItemStack stack, ChipPackage box) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip != null && chip.box() == box;
    }
}
