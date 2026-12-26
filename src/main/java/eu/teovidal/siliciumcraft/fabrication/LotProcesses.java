package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import java.util.Optional;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Règles des machines à lots ({@code docs/14-INDUSTRIE.md}) : ce qu'elles consomment, et la propreté de leur air. */
public final class LotProcesses {

    /** Une dose de résine ou de matière sert à quatre wafers du même lot ; à l'atelier, à un seul. */
    public static final int WAFERS_PER_DOSE = 4;
    /** Classes ISO gagnées : les wafers ne quittent leur boîte fermée que dans l'air filtré des machines. */
    private static final int ISO_GAIN = 1;
    private static final int BEST_ISO = 1;

    private LotProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return doses pour une étape de ce lot */
    public static int doses(int wafers) {
        return Math.ceilDiv(wafers, WAFERS_PER_DOSE);
    }

    /**
     * @param roomIso classe ISO de la pièce
     * @return défauts qu'ajoute une étape, en centièmes de défaut par cm²
     */
    public static int addedDefects(Lithography tier, int roomIso) {
        return ChipYield.addedDefects(tier, Math.max(BEST_ISO, roomIso - ISO_GAIN));
    }

    /** @return la finesse de la machine de lithographie que porte cet item ; vide si ce n'en est pas une */
    public static Optional<Lithography> opticsTier(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof MachineBlock machine
                ? machine.kind().tier() : Optional.empty();
    }

    public static boolean isMaterial(ItemStack stack, ProcessStep.Material material) {
        return switch (material) {
            case GAS -> stack.is(ModItems.PROCESS_GAS.get());
            case N_DOPANT -> stack.is(ModTags.N_DOPANTS);
            case P_DOPANT -> stack.is(ModTags.P_DOPANTS);
            case METAL -> stack.is(ModItems.COPPER_WIRE.get());
        };
    }
}
