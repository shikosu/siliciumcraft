package eu.teovidal.siliciumcraft.sim.cpu.cert;

import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * Temps d'accès des mémoires gravées au même tier que le processeur, en picosecondes. Ordres de grandeur
 * d'une ROM 2732 puis 27C256, et d'une SRAM 6116 puis de cache (valeurs de jeu).
 */
public final class MemoryTimings {

    private MemoryTimings() {
    }

    public static long romAccessPs(Lithography tier) {
        return switch (tier) {
            case T1 -> 450_000;
            case T2 -> 150_000;
            case T3 -> 45_000;
        };
    }

    public static long ramAccessPs(Lithography tier) {
        return switch (tier) {
            case T1 -> 200_000;
            case T2 -> 70_000;
            case T3 -> 10_000;
        };
    }
}
