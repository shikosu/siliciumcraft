package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;

/**
 * Tout ce qui distingue les quatre machines de la chaîne PCB ({@code docs/07-FABRICATION.md}) :
 * emplacements, durée et puissance. Le bloc, la BlockEntity, le menu et l'écran sont communs.
 *
 * <p>Les emplacements sont numérotés dans cet ordre : entrées, composants à souder, sortie.
 */
public enum MachineKind implements StringRepresentable {

    /** Stratifié + lingot de cuivre → plaque cuivrée. */
    LAMINATING_PRESS("laminating_press", 24.0, 240.0, 200, 2, 0),
    /** Plaque cuivrée + plan (non consommé) → plaque gravée. */
    ETCHING_STATION("etching_station", 24.0, 48.0, 400, 2, 0),
    /** Plaque gravée → plaque percée. */
    CNC_DRILL("cnc_drill", 24.0, 96.0, 200, 1, 0),
    /** Plaque percée + plan + composants → carte. Sa durée minimale est de 2 s. */
    SOLDERING_STATION("soldering_station", 24.0, 48.0, 40, 2, 18);

    /** Emplacement de la plaque (ou du stratifié), commun à toutes les machines. */
    public static final int BOARD_SLOT = 0;
    /** Emplacement du lingot (presse) ou du plan (gravure et soudure). */
    public static final int SECOND_SLOT = 1;

    public static final Codec<MachineKind> CODEC = StringRepresentable.fromEnum(MachineKind::values);

    private final String id;
    private final double nominalV;
    private final double nominalW;
    private final int durationTicks;
    private final int inputSlots;
    private final int componentSlots;

    MachineKind(String id, double nominalV, double nominalW, int durationTicks, int inputSlots,
                int componentSlots) {
        this.id = id;
        this.nominalV = nominalV;
        this.nominalW = nominalW;
        this.durationTicks = durationTicks;
        this.inputSlots = inputSlots;
        this.componentSlots = componentSlots;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** @return tension nominale en volts */
    public double nominalV() {
        return nominalV;
    }

    /** @return puissance nominale en watts */
    public double nominalW() {
        return nominalW;
    }

    /** @return durée d'une opération à puissance nominale, en ticks (pour la soudure : durée minimale) */
    public int durationTicks() {
        return durationTicks;
    }

    public int inputSlots() {
        return inputSlots;
    }

    public int componentSlots() {
        return componentSlots;
    }

    public int outputSlot() {
        return inputSlots + componentSlots;
    }

    public int slotCount() {
        return outputSlot() + 1;
    }

    /** @return vrai si l'item peut être déposé dans cet emplacement ; la sortie n'accepte rien */
    public boolean accepts(int slot, ItemStack stack) {
        if (slot >= outputSlot()) {
            return false;
        }
        if (slot >= inputSlots) {
            return ModItems.components().stream().anyMatch(item -> stack.is(item.get()));
        }
        boolean board = slot == BOARD_SLOT;
        return switch (this) {
            case LAMINATING_PRESS -> board ? stack.is(ModItems.LAMINATE.get()) : stack.is(Tags.Items.INGOTS_COPPER);
            case ETCHING_STATION -> board ? stack.is(ModItems.COPPER_CLAD.get()) : isPlan(stack);
            case CNC_DRILL -> stack.is(ModItems.ETCHED_BOARD.get());
            case SOLDERING_STATION -> board ? stack.is(ModItems.DRILLED_BOARD.get()) : isPlan(stack);
        };
    }

    /** Une carte peut être logique ou analogique. */
    private static boolean isPlan(ItemStack stack) {
        return stack.is(ModItems.LOGIC_PLAN.get()) || stack.is(ModItems.SCHEMATIC_PLAN.get());
    }
}
