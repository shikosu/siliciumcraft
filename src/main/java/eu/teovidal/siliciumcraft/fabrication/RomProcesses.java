package eu.teovidal.siliciumcraft.fabrication;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;

import java.util.Map;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import net.minecraft.world.item.ItemStack;

/**
 * Graveur de ROM : recopie le programme d'une bande sur une carte ROM. La bande n'est pas consommée, et une
 * carte déjà gravée se regrave, comme une EPROM après effacement aux ultraviolets.
 */
public final class RomProcesses {

    private RomProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    public static Attempt burn(MachineView machine) {
        ItemStack card = machine.stack(BOARD_SLOT);
        ItemStack tape = machine.stack(SECOND_SLOT);
        if (card.isEmpty() || tape.isEmpty()) {
            return Attempt.stopped(MachineStatus.IDLE);
        }
        BlobRef program = tape.get(ModDataComponents.PROGRAM);
        if (program == null) {
            return Attempt.stopped(MachineStatus.BLANK_TAPE);
        }
        if (!machine.isStored(program)) {
            return Attempt.stopped(MachineStatus.PROGRAM_MISSING);
        }
        int capacity = CardStacks.content(card).map(ComputerAssembler::memoryBytes).orElse(0);
        if (capacity == 0) {
            return Attempt.stopped(MachineStatus.EMPTY_CARD);
        }
        if (program.size() > capacity) {
            return Attempt.stopped(MachineStatus.PROGRAM_TOO_LARGE);
        }
        ItemStack result = card.copyWithCount(1);
        result.set(ModDataComponents.PROGRAM, program);
        result.set(ModDataComponents.SYMBOLS, tape.get(ModDataComponents.SYMBOLS)); // null : retiré
        return Attempt.run("burn " + program.sha256(), machine.kind().durationTicks(), Map.of(BOARD_SLOT, 1), result);
    }
}
