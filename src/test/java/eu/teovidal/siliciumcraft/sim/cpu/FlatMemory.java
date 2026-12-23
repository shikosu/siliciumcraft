package eu.teovidal.siliciumcraft.sim.cpu;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Mémoire unique, programme et données mêlés, à partir de l'adresse 0. */
final class FlatMemory implements CpuBus {

    private final ByteBuffer bytes;

    FlatMemory(byte[] program, int size) {
        bytes = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).put(0, program);
    }

    static FlatMemory of(int... words) {
        ByteBuffer program = ByteBuffer.allocate(4 * words.length).order(ByteOrder.LITTLE_ENDIAN);
        program.asIntBuffer().put(words);
        return new FlatMemory(program.array(), 4096);
    }

    @Override
    public int fetch(int address) {
        return read(address, CpuTrap.Cause.FETCH_FAULT);
    }

    @Override
    public int load(int address) {
        return read(address, CpuTrap.Cause.LOAD_FAULT);
    }

    private int read(int address, CpuTrap.Cause cause) {
        check(address, cause);
        return bytes.getInt(address);
    }

    @Override
    public void store(int address, int value, int byteEnable) {
        check(address, CpuTrap.Cause.STORE_FAULT);
        for (int lane = 0; lane < 4; lane++) {
            if ((byteEnable >> lane & 1) == 1) {
                bytes.put(address + lane, (byte) (value >> 8 * lane));
            }
        }
    }

    private void check(int address, CpuTrap.Cause cause) {
        if (address < 0 || address >= bytes.capacity()) {
            throw new CpuTrap(cause, address);
        }
    }
}
