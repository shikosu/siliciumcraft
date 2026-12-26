package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;

import java.util.HashMap;
import java.util.Map;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;

/**
 * Bobineuse et pompe à vide ({@code docs/02-PROGRESSION.md}, ères 1 et 2). Le produit est toujours choisi
 * par les ingrédients <b>présents</b>, jamais par leur quantité : une quantité insuffisante fait attendre
 * la machine, elle ne change pas ce qu'elle fabrique.
 */
public final class TubeProcesses {

    /** Bobine d'inductance : un petit noyau et deux tours de fil (les deux sorties). */
    private static final int INDUCTOR_WIRES = 2;
    private static final int INDUCTORS_PER_BATCH = 2;
    /** Relais : une bobine et ses contacts. */
    private static final int RELAY_WIRES = 4;
    private static final int RELAYS_PER_BATCH = 2;
    /** Transformateur : deux enroulements sur le même noyau. */
    private static final int TRANSFORMER_WIRES = 8;

    private TubeProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Noyau (emplacement d'entrée) et fil de cuivre : pépite de fer → bobines ; lingot et pépite d'or
     * (contacts) → relais ; lingot sans or → transformateur.
     */
    public static Attempt wind(MachineView machine) {
        ItemStack core = machine.stack(BOARD_SLOT);
        if (core.isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        Map<Integer, Integer> uses = new HashMap<>();
        uses.put(BOARD_SLOT, 1);
        if (core.is(Tags.Items.NUGGETS_IRON)) {
            return wound(machine, uses, INDUCTOR_WIRES, ModItems.INDUCTOR.toStack(INDUCTORS_PER_BATCH));
        }
        if (!core.is(Tags.Items.INGOTS_IRON)) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        // Une pépite d'or présente demande un relais ; elle n'est réservée que dans ce cas.
        return SiliconProcesses.take(machine, stack -> stack.is(Tags.Items.NUGGETS_GOLD), 1, uses)
                ? wound(machine, uses, RELAY_WIRES, ModItems.RELAY.toStack(RELAYS_PER_BATCH))
                : wound(machine, uses, TRANSFORMER_WIRES, ModItems.TRANSFORMER.toStack());
    }

    private static Attempt wound(MachineView machine, Map<Integer, Integer> uses, int wires, ItemStack result) {
        if (!SiliconProcesses.take(machine, stack -> stack.is(ModItems.COPPER_WIRE.get()), wires, uses)) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        // Le travail est le nom du produit : en changer (or ajouté, noyau remplacé) repart de zéro.
        return Attempt.run(result.getItem().getDescriptionId(), machine.kind().durationTicks(), uses, result);
    }

    /**
     * Fiole de verre (l'ampoule), pépite de fer (l'anode), charbon (le filament) et fil (les broches) :
     * diode à vide ; avec une grille en plus, triode.
     */
    public static Attempt seal(MachineView machine) {
        if (machine.stack(BOARD_SLOT).isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        boolean grid = !machine.stack(SECOND_SLOT).isEmpty();
        Map<Integer, Integer> uses = new HashMap<>();
        uses.put(BOARD_SLOT, 1);
        if (grid) {
            uses.put(SECOND_SLOT, 1);
        }
        if (!SiliconProcesses.take(machine, stack -> stack.is(Tags.Items.NUGGETS_IRON), 1, uses)
                || !SiliconProcesses.take(machine, stack -> stack.is(ItemTags.COALS), 1, uses)
                || !SiliconProcesses.take(machine, stack -> stack.is(ModItems.COPPER_WIRE.get()), 1, uses)) {
            return Attempt.stopped(MachineStatus.MISSING);
        }
        ItemStack result = (grid ? ModItems.TRIODE : ModItems.VACUUM_DIODE).toStack();
        return Attempt.run(result.getItem().getDescriptionId(), machine.kind().durationTicks(), uses, result);
    }
}
