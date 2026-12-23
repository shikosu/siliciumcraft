package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * Machines de la ligne de montage ({@code docs/14-INDUSTRIE.md}).
 *
 * <p>Emplacements, dans cet ordre : le panneau qui arrive, les matières, le panneau fini, puis les bobines
 * vides pour la placeuse.
 */
public enum AssemblyKind implements StringRepresentable {

    /** Panneau percé + pâte, à travers un pochoir. Matières : la pâte, puis quatre pochoirs. */
    SCREEN_PRINTER("screen_printer", 1, 24.0, 96.0, 5, false),
    /** Panneau pâté + composants. Matières : le plan, puis dix-huit chargeurs. */
    PICK_AND_PLACE("pick_and_place", 2, 24.0, 240.0, 19, true),
    /** Panneau garni → panneau soudé. */
    REFLOW_OVEN("reflow_oven", 3, 48.0, 600.0, 0, false),
    /** Panneau soudé → cartes. */
    DEPANELER("depaneler", 1, 24.0, 96.0, 0, false);

    /** Cases de la plus longue machine. */
    public static final int MAX_CELLS = 3;

    public static final int PANEL_SLOT = 0;
    /** Pâte à braser, ou plan de la placeuse. */
    public static final int FIRST_SUPPLY_SLOT = 1;
    /** Premier pochoir, ou premier chargeur. */
    public static final int SECOND_SUPPLY_SLOT = 2;

    public static final Codec<AssemblyKind> CODEC = StringRepresentable.fromEnum(AssemblyKind::values);

    private final String id;
    private final int cells;
    private final double nominalV;
    private final double nominalW;
    private final int supplySlots;
    private final boolean hasWaste;

    AssemblyKind(String id, int cells, double nominalV, double nominalW, int supplySlots, boolean hasWaste) {
        this.id = id;
        this.cells = cells;
        this.nominalV = nominalV;
        this.nominalW = nominalW;
        this.supplySlots = supplySlots;
        this.hasWaste = hasWaste;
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

    /** @return l'emplacement du panneau fini */
    public int outputSlot() {
        return FIRST_SUPPLY_SLOT + supplySlots;
    }

    /** @return l'emplacement des bobines vides ; il n'existe que pour la placeuse */
    public int wasteSlot() {
        return outputSlot() + 1;
    }

    public int slotCount() {
        return outputSlot() + (hasWaste ? 2 : 1);
    }

    /** @return vrai si l'item peut être déposé dans cet emplacement ; une sortie n'accepte rien */
    public boolean accepts(int slot, ItemStack stack) {
        if (slot >= outputSlot()) {
            return false;
        }
        return switch (this) {
            case SCREEN_PRINTER -> switch (slot) {
                case PANEL_SLOT -> stack.is(ModItems.DRILLED_PANEL.get());
                case FIRST_SUPPLY_SLOT -> stack.is(ModItems.SOLDER_PASTE.get());
                default -> stack.is(ModItems.STENCIL.get());
            };
            case PICK_AND_PLACE -> switch (slot) {
                case PANEL_SLOT -> stack.is(ModItems.PASTED_PANEL.get());
                case FIRST_SUPPLY_SLOT -> stack.is(ModItems.LOGIC_PLAN.get())
                        || stack.is(ModItems.SCHEMATIC_PLAN.get());
                default -> stack.has(ModDataComponents.REEL) || isSurfaceMountChip(stack);
            };
            case REFLOW_OVEN -> stack.is(ModItems.POPULATED_PANEL.get());
            case DEPANELER -> stack.is(ModItems.ASSEMBLED_PANEL.get());
        };
    }

    /** @return nombre d'objets que tient un emplacement : une seule bobine par chargeur */
    public int stackLimit(ItemStack stack) {
        return stack.has(ModDataComponents.REEL) ? 1 : stack.getMaxStackSize();
    }

    private static boolean isSurfaceMountChip(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip != null && !chip.box().isThroughHole();
    }
}
