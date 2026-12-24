package eu.teovidal.siliciumcraft.network;

import java.util.Map;
import java.util.WeakHashMap;

import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception, côté serveur, des gestes sur la façade d'un rack. */
public final class RackPayloadHandlers {

    /** Gestes acceptés par joueur et par tick, en moyenne ; au-delà ils sont refusés. */
    public static final int EDITS_PER_TICK = 40;
    /** Réserve d'un joueur : après un gel du serveur, 10 s de gestes arrivent d'un coup. */
    public static final int EDITS_IN_RESERVE = 400;

    private static final Map<ServerPlayer, Quota> QUOTAS = new WeakHashMap<>();

    private static final class Quota {

        private int tick;
        private int left = EDITS_IN_RESERVE;
    }

    private RackPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void edit(RackEditPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            edit(player, payload);
        }
    }

    /**
     * Accepté : le geste part chez les autres joueurs. Dans tous les cas, chacun recevra peu après les réglages qui
     * font foi.
     *
     * @return vrai si le geste est accepté
     */
    public static boolean edit(ServerPlayer player, RackEditPayload payload) {
        ServerLevel level = player.serverLevel();
        // Le chunk d'abord : lire un bloc d'un chunk absent le ferait charger.
        if (!level.isLoaded(payload.pos())
                || !(level.getBlockEntity(payload.pos()) instanceof AudioRackBlockEntity rack)) {
            return false;
        }
        rack.heard(player, payload.number());
        // Fermer une porte n'est jamais refusé, sinon la note tiendrait toute seule.
        if (!payload.edit().closesGate() && !withinQuota(player)
                || !AudioRackBlockEntity.mayUse(player, level, payload.pos()) || !rack.edit(player, payload.edit())) {
            return false;
        }
        rack.broadcast(payload.edit(), player);
        return true;
    }

    /** Compte aussi les touches du clavier. */
    static boolean withinQuota(ServerPlayer player) {
        Quota quota = QUOTAS.computeIfAbsent(player, key -> new Quota());
        int tick = player.server.getTickCount();
        // long : après un long silence, le produit dépasse un int.
        quota.left = (int) Math.min(EDITS_IN_RESERVE, quota.left + (long) (tick - quota.tick) * EDITS_PER_TICK);
        quota.tick = tick;
        if (quota.left == 0) {
            return false;
        }
        quota.left--;
        return true;
    }
}
