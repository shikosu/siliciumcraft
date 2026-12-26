package eu.teovidal.siliciumcraft.cleanroom;

import java.util.List;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;

/** Salle détectée et l'état de son air. */
final class Room {

    final Set<RoomScanner.Pos> volume;
    final List<RoomScanner.Doorway> doorways;
    final int leaks;
    /** Ticks pendant lesquels chaque porte a été ouverte depuis la dernière mise à jour de l'air. */
    final int[] openTicks;
    double particlesPerM3;
    /** Tick du serveur à partir duquel les parois sont à vérifier. */
    int nextScanTick;

    Room(RoomScanner scanner, double particlesPerM3, int nextScanTick) {
        this.volume = scanner.volume();
        this.doorways = scanner.doorways();
        this.leaks = scanner.leaks();
        this.openTicks = new int[doorways.size()];
        this.particlesPerM3 = particlesPerM3;
        this.nextScanTick = nextScanTick;
    }

    /** @return volume en m³ : une case fait 1 m³ */
    double volumeM3() {
        return volume.size();
    }
}
