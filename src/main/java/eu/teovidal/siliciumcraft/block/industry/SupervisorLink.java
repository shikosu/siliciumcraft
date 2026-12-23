package eu.teovidal.siliciumcraft.block.industry;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Lien d'une machine vers son poste. Le poste le renouvelle à chaque parcours du réseau : si un câble est
 * coupé, le lien s'éteint de lui-même.
 */
final class SupervisorLink {

    @Nullable
    private BlockPos station;
    private long until;

    /** @return faux si un autre poste commande déjà cette machine */
    boolean renew(BlockPos newStation, long now, long newUntil) {
        if (station != null && now < until && !station.equals(newStation)) {
            return false;
        }
        station = newStation;
        until = newUntil;
        return true;
    }

    /** @return le poste, s'il est relié et sous tension */
    @Nullable
    SupervisionStationBlockEntity get(Level level) {
        return station != null && level.getGameTime() < until && level.isLoaded(station)
                && level.getBlockEntity(station) instanceof SupervisionStationBlockEntity found && found.isPowered()
                ? found : null;
    }
}
