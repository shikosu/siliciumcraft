package eu.teovidal.siliciumcraft.sim.cpu;

/** Carte mémoire de l'ordinateur ({@code docs/09-CPU-RV32I.md}). */
public final class MemoryMap {

    public static final int ROM = 0x0000_0000;
    public static final int RAM = 0x1000_0000;
    public static final int DEVICES = 0xF000_0000;

    /** Taille d'une zone, en octets. */
    public static final int REGION_BYTES = 0x1000_0000;

    private MemoryMap() {
    }
}
