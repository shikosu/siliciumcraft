package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import eu.teovidal.siliciumcraft.sim.cpu.CpuBus;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;

/** Mémoire unique du banc, programme et données mêlés à partir de l'adresse 0. */
class WordMemory implements CpuBus {

    static final int BYTES = 64 * 1024;

    private final int[] words = new int[BYTES / 4];

    WordMemory(byte[] image) {
        ByteBuffer padded = ByteBuffer.wrap(Arrays.copyOf(image, BYTES)).order(ByteOrder.LITTLE_ENDIAN);
        padded.asIntBuffer().get(words);
    }

    static boolean contains(int address) {
        return Integer.compareUnsigned(address, BYTES) < 0;
    }

    /** @return le mot à cette adresse ; 0 hors de la mémoire */
    int peek(int address) {
        return contains(address) ? words[address >>> 2] : 0;
    }

    @Override
    public int fetch(int address) {
        require(address, CpuTrap.Cause.FETCH_FAULT);
        return words[address >>> 2];
    }

    @Override
    public int load(int address) {
        require(address, CpuTrap.Cause.LOAD_FAULT);
        return words[address >>> 2];
    }

    @Override
    public void store(int address, int value, int byteEnable) {
        require(address, CpuTrap.Cause.STORE_FAULT);
        int mask = byteMask(byteEnable);
        words[address >>> 2] = words[address >>> 2] & ~mask | value & mask;
    }

    /** @return les bits des octets validés */
    static int byteMask(int byteEnable) {
        int mask = 0;
        for (int lane = 0; lane < 4; lane++) {
            if ((byteEnable >> lane & 1) != 0) {
                mask |= 0xFF << 8 * lane;
            }
        }
        return mask;
    }

    private static void require(int address, CpuTrap.Cause cause) {
        if (!contains(address)) {
            throw new CpuTrap(cause, address);
        }
    }
}
