package eu.teovidal.siliciumcraft.cleanroom;

import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Propreté de l'air dans un monde. */
public final class CleanRooms {

    private CleanRooms() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return classe ISO de l'air à cette position ; coût constant */
    public static int isoClass(ServerLevel level, BlockPos pos) {
        Room room = CleanRoomManager.get(level).roomAt(pos);
        return room == null ? CleanAir.OPEN_AIR_ISO : CleanAir.isoClass(room.particlesPerM3);
    }
}
