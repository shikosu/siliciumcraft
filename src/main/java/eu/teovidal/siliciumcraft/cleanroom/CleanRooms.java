package eu.teovidal.siliciumcraft.cleanroom;

import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Propreté de l'air dans un monde. */
public final class CleanRooms {

    private CleanRooms() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return classe ISO de l'air à cette position */
    public static int isoClass(ServerLevel level, BlockPos pos) {
        return CleanAir.OPEN_AIR_ISO;
    }
}
