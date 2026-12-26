package eu.teovidal.siliciumcraft.sim.cpu;

import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;

/**
 * Aiguille chaque accès du processeur vers la mémoire morte, la mémoire vive ou les périphériques
 * ({@link MemoryMap}). Une soustraction puis une comparaison sans signe suffisent à tester une zone : une
 * adresse plus basse que la zone devient un très grand nombre. Sans carte d'entrées-sorties, la zone des
 * périphériques ne répond pas.
 */
public final class SystemBus implements CpuBus {

    private final RomImage rom;
    private final int romBytes;
    private final Ram ram;
    private final Peripherals devices;
    private final boolean io;
    private int lastFetched;
    private int activity;

    public SystemBus(ComputerSpec spec, Ram ram, Peripherals devices) {
        this.rom = spec.rom();
        this.romBytes = spec.romBytes();
        this.ram = ram;
        this.devices = devices;
        this.io = spec.io();
    }

    /** @return les bits d'un mot qui correspondent à ces octets validés */
    static int byteMask(int byteEnable) {
        return (byteEnable & 1) * 0xFF | (byteEnable >> 1 & 1) * 0xFF00
                | (byteEnable >> 2 & 1) * 0xFF_0000 | (byteEnable >> 3 & 1) * 0xFF00_0000;
    }

    /** Le programme peut aussi s'exécuter en mémoire vive, après s'y être copié. */
    @Override
    public int fetch(int address) {
        // La mémoire morte d'abord : c'est le cas de presque toutes les instructions.
        lastFetched = Integer.compareUnsigned(address, romBytes) < 0 ? rom.word(address >>> 2)
                : readMemory(address, Cause.FETCH_FAULT);
        return lastFetched;
    }

    @Override
    public int load(int address) {
        int device = address - MemoryMap.DEVICES;
        if (!isDevice(device)) {
            return readMemory(address, Cause.LOAD_FAULT);
        }
        if (Peripherals.isClock(device)) {
            activity++; // sa valeur change toute seule
        }
        return devices.read(device);
    }

    private int readMemory(int address, Cause fault) {
        int offset = address - MemoryMap.RAM;
        if (Integer.compareUnsigned(offset, ram.bytes()) < 0) {
            return ram.read(offset);
        }
        if (Integer.compareUnsigned(address, romBytes) < 0) {
            return rom.word(address >>> 2);
        }
        throw new CpuTrap(fault, address);
    }

    /** @return vrai si cette adresse est en mémoire morte ou vive, qui se lisent sans effet */
    boolean isMapped(int address) {
        return Integer.compareUnsigned(address - MemoryMap.RAM, ram.bytes()) < 0
                || Integer.compareUnsigned(address, romBytes) < 0;
    }

    /** @return le mot à cette adresse, multiple de 4 et {@link #isMapped mappée}, pour le débogueur */
    int peek(int address) {
        return readMemory(address, Cause.LOAD_FAULT);
    }

    @Override
    public void store(int address, int value, int byteEnable) {
        activity++;
        int offset = address - MemoryMap.RAM;
        int device = address - MemoryMap.DEVICES;
        if (Integer.compareUnsigned(offset, ram.bytes()) < 0) {
            ram.write(offset, value, byteEnable);
        } else if (isDevice(device)) {
            devices.write(device, value, byteEnable);
        } else {
            throw new CpuTrap(Cause.STORE_FAULT, address);
        }
    }

    private boolean isDevice(int offset) {
        return io && Integer.compareUnsigned(offset, Peripherals.SIZE_BYTES) < 0;
    }

    /** @return la dernière instruction lue */
    int lastFetched() {
        return lastFetched;
    }

    /**
     * @return un compteur qui change à chaque écriture et à chaque lecture de l'horloge. S'il n'a pas bougé
     *         et que les registres sont les mêmes, le programme tourne en rond.
     */
    int activity() {
        return activity;
    }
}
