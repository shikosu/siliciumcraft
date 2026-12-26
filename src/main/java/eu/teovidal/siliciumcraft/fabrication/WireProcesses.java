package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;

import java.util.Map;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.ItemStack;

/**
 * Tréfileuse ({@code docs/02-PROGRESSION.md}, ère 0). Le produit est choisi par la présence du papier, jamais
 * par les quantités.
 */
public final class WireProcesses {

    /** Fils par lingot, contre 6 à la main. */
    public static final int WIRES_PER_INGOT = 8;
    /**
     * Lingots d'un bloc de câble de puissance : 6 mm², quatre fois les 1,5 mm² du câble de cuivre, qui en coûte
     * un demi à la main.
     */
    private static final int INGOTS_PER_POWER_CABLE = 2;

    private WireProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /** Lingot de cuivre → fils ; lingots et papier (l'isolant) → câble de puissance. */
    public static Attempt draw(MachineView machine) {
        ItemStack ingots = machine.stack(BOARD_SLOT);
        if (ingots.isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        boolean cable = !machine.stack(SECOND_SLOT).isEmpty();
        if (cable && ingots.getCount() < INGOTS_PER_POWER_CABLE) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        Map<Integer, Integer> uses = cable
                ? Map.of(BOARD_SLOT, INGOTS_PER_POWER_CABLE, SECOND_SLOT, 1) : Map.of(BOARD_SLOT, 1);
        ItemStack result = cable ? ModItems.POWER_CABLE.toStack() : ModItems.COPPER_WIRE.toStack(WIRES_PER_INGOT);
        // Le travail est le nom du produit : en changer (papier ajouté ou retiré) repart de zéro.
        return Attempt.run(result.getItem().getDescriptionId(), machine.kind().durationTicks(), uses, result);
    }
}
