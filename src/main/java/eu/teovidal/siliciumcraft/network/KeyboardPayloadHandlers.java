package eu.teovidal.siliciumcraft.network;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.AudioKeyboardBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception, côté serveur, de ce qui se joue sur un bloc clavier. */
public final class KeyboardPayloadHandlers {

    private KeyboardPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void key(KeyboardKeyPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            key(player, payload);
        }
    }

    static void leave(LeaveKeyboardPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            leave(player, payload);
        }
    }

    /**
     * La touche entre dans le rack relié, et part chez les autres joueurs.
     *
     * @return vrai si la touche est arrivée au rack
     */
    public static boolean key(ServerPlayer player, KeyboardKeyPayload payload) {
        ServerLevel level = player.serverLevel();
        AudioKeyboardBlockEntity keyboard = keyboardAt(level, payload.pos());
        if (keyboard == null || !AudioRackBlockEntity.mayUse(player, level, payload.pos())) {
            return false;
        }
        // Un double clic ouvre l'écran deux fois, et fermer le premier libère la place : jouer la reprend.
        if (!keyboard.isSeated(player) && !(payload.key().open() && keyboard.sit(player))) {
            return false;
        }
        BlockPos at = keyboard.linkedRack().filter(level::isLoaded).orElse(null);
        if (at == null || !(level.getBlockEntity(at) instanceof AudioRackBlockEntity rack)) {
            return false;
        }
        // Lâcher une touche tenue n'est jamais refusé, sinon la note tiendrait toute seule.
        boolean releases = !payload.key().open() && rack.signals().key().open();
        if (!releases && !RackPayloadHandlers.withinQuota(player)) {
            return false;
        }
        rack.playKey(payload.key(), payload.dateMs(), player);
        return true;
    }

    /** L'écran est fermé : la place est libre. */
    public static void leave(ServerPlayer player, LeaveKeyboardPayload payload) {
        AudioKeyboardBlockEntity keyboard = keyboardAt(player.serverLevel(), payload.pos());
        if (keyboard != null && keyboard.isSeated(player)) {
            keyboard.stand();
        }
    }

    @Nullable
    private static AudioKeyboardBlockEntity keyboardAt(ServerLevel level, BlockPos pos) {
        // Le tronçon d'abord : lire un bloc d'un tronçon absent le ferait charger.
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AudioKeyboardBlockEntity keyboard
                ? keyboard : null;
    }
}
