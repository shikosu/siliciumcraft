package eu.teovidal.siliciumcraft.design;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.cpu.ComputerState;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Peripherals;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** État d'un ordinateur dans la sauvegarde. Une page de mémoire jamais écrite ne prend que quelques octets. */
final class ComputerStateTag {

    private static final String REGISTERS = "registers";
    private static final String PC = "pc";
    private static final String STOP = "stop";
    private static final String STOP_VALUE = "stop_value";
    private static final String PAUSED = "paused";
    private static final String CYCLES = "cycles_q8";
    private static final String CREDIT = "credit_q8";
    private static final String REMAINDER = "remainder";
    private static final String RAM = "ram";
    private static final String GPIO_OUT = "gpio_out";
    private static final String GPIO_DIRECTIONS = "gpio_directions";
    private static final String REDSTONE = "redstone";
    private static final String RECEIVED = "received";

    /** Absents des sauvegardes sans débogueur. */
    private static final String BREAKPOINTS = "breakpoints";
    private static final String STEP_OVER = "step_over";

    private ComputerStateTag() {
        // Classe utilitaire : pas d'instance.
    }

    static boolean isComputer(CompoundTag tag) {
        return tag.contains(REGISTERS);
    }

    static CompoundTag write(ComputerState state) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray(REGISTERS, state.registers());
        tag.putInt(PC, state.pc());
        state.stop().ifPresent(cause -> tag.putString(STOP, cause.name()));
        tag.putInt(STOP_VALUE, state.stopValue());
        tag.putBoolean(PAUSED, state.paused());
        tag.putLong(CYCLES, state.cyclesQ8());
        tag.putLong(CREDIT, state.creditQ8());
        tag.putLong(REMAINDER, state.remainder());
        ListTag ram = new ListTag();
        state.ram().forEach(page -> ram.add(new IntArrayTag(page))); // sans copie : une page photographiée est figée
        tag.put(RAM, ram);
        tag.putIntArray(GPIO_OUT, state.devices().out());
        tag.putIntArray(GPIO_DIRECTIONS, state.devices().directions());
        tag.putIntArray(REDSTONE, state.devices().redstone());
        tag.putByteArray(RECEIVED, state.devices().received());
        if (!state.debug().breakpoints().isEmpty()) {
            tag.putIntArray(BREAKPOINTS, state.debug().breakpoints());
        }
        state.debug().stepOver().ifPresent(over -> tag.putIntArray(STEP_OVER,
                new int[] {over.returnAddress(), over.stackPointer()}));
        return tag;
    }

    /** @throws IllegalArgumentException si l'état est abîmé */
    static ComputerState read(CompoundTag tag) {
        ListTag ram = tag.getList(RAM, Tag.TAG_INT_ARRAY);
        List<int[]> pages = new ArrayList<>(ram.size());
        for (int i = 0; i < ram.size(); i++) {
            pages.add(ram.getIntArray(i));
        }
        List<Byte> received = new ArrayList<>();
        for (byte value : tag.getByteArray(RECEIVED)) {
            received.add(value);
        }
        return new ComputerState(tag.getInt(PC), ints(tag, REGISTERS),
                tag.contains(STOP) ? Optional.of(CpuTrap.Cause.valueOf(tag.getString(STOP))) : Optional.empty(),
                tag.getInt(STOP_VALUE), tag.getBoolean(PAUSED), tag.getLong(CYCLES), tag.getLong(CREDIT),
                tag.getLong(REMAINDER), pages,
                new Peripherals.State(ints(tag, GPIO_OUT), ints(tag, GPIO_DIRECTIONS), ints(tag, REDSTONE),
                        received),
                debug(tag));
    }

    private static ComputerState.Debug debug(CompoundTag tag) {
        int[] over = tag.getIntArray(STEP_OVER);
        return new ComputerState.Debug(ints(tag, BREAKPOINTS),
                over.length == 2 ? Optional.of(new ComputerState.StepOver(over[0], over[1])) : Optional.empty());
    }

    private static List<Integer> ints(CompoundTag tag, String key) {
        return Arrays.stream(tag.getIntArray(key)).boxed().toList();
    }
}
