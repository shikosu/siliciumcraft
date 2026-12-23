package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.Objects;

/**
 * Ce que contient un châssis, vu de l'émulateur.
 *
 * @param cpu         processeur
 * @param rom         programme
 * @param romBytes    capacité de la mémoire morte, en octets ; 0 sans carte ROM
 * @param ramBytes    capacité de la mémoire vive, en octets, multiple de {@link Ram#PAGE_BYTES} ; 0 sans carte
 * @param romAccessPs temps d'accès de la mémoire morte, en picosecondes
 * @param ramAccessPs temps d'accès de la mémoire vive, en picosecondes
 * @param io          vrai si une carte d'entrées-sorties est présente
 */
public record ComputerSpec(CpuSpec cpu, RomImage rom, int romBytes, int ramBytes, long romAccessPs,
                           long ramAccessPs, boolean io) {

    public ComputerSpec {
        Objects.requireNonNull(cpu, "cpu");
        Objects.requireNonNull(rom, "rom");
        if (rom.size() > romBytes || romBytes > MemoryMap.REGION_BYTES
                || ramBytes < 0 || ramBytes > MemoryMap.REGION_BYTES || ramBytes % Ram.PAGE_BYTES != 0
                || romAccessPs < 0 || ramAccessPs < 0) {
            throw new IllegalArgumentException("Mémoires impossibles");
        }
    }

    /** @return la période d'horloge, en picosecondes : la plus courte que permettent CPU et mémoires */
    public long periodPs() {
        return cpu.timing().periodPs(romAccessPs, ramAccessPs);
    }
}
