package eu.teovidal.siliciumcraft.network;

import java.util.function.LongSupplier;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import net.minecraft.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Ce que le serveur retient d'un joueur pour les terminaux : celui qu'il regarde, son envoi en cours et
 * ses limites de débit. Accroché au joueur, non sauvegardé : une déconnexion emporte tout.
 */
public final class TerminalSession {

    /**
     * Un envoi en cours.
     *
     * @param tape la bande tenue au début : c'est elle qui sera écrite, ou aucune
     */
    public record Upload(InteractionHand hand, ItemStack tape, String name, boolean source,
                         ChunkAssembler chunks) {
    }

    // Seaux en octets pour le clavier et les envois, en demandes pour le reste.
    final TokenBucket keys = new TokenBucket(512, 64);
    final TokenBucket controls = new TokenBucket(10, 0.5);
    final TokenBucket watches = new TokenBucket(6, 0.1);
    final TokenBucket sources = new TokenBucket(4, 0.05);
    final TokenBucket uploads = new TokenBucket(4, 0.05);
    final TokenBucket uploadBytes = ChunkAssembler.uploadBucket();
    /** Débogueur : un cran de molette fait une demande. */
    final TokenBucket debugs = new TokenBucket(20, 1);
    /** Le débogueur du terminal regardé est ouvert : lui seul reçoit ce qu'il montre. */
    boolean debugging;
    private LongSupplier uploadClockMs = Util::getMillis;

    @Nullable
    private TerminalBlockEntity watched;
    @Nullable
    private Upload upload;

    long uploadTimeMs() {
        return uploadClockMs.getAsLong();
    }

    /** Réservé aux tests : remplace l'horloge de la limite de débit des envois. */
    public void setUploadClock(LongSupplier clockMs) {
        uploadClockMs = clockMs;
    }

    /** Un joueur ne regarde qu'un terminal à la fois. */
    public void watch(TerminalBlockEntity terminal) {
        if (watched != terminal) {
            upload = null;
        }
        debugging = false; // un écran qui s'ouvre n'a pas encore son débogueur
        watched = terminal;
    }

    public void leave(TerminalBlockEntity terminal) {
        if (watched == terminal) {
            watched = null;
            upload = null;
            debugging = false;
        }
    }

    public boolean isDebugging() {
        return debugging;
    }

    public boolean isWatching(TerminalBlockEntity terminal) {
        return watched == terminal;
    }

    @Nullable
    public TerminalBlockEntity watched() {
        return watched;
    }

    @Nullable
    public Upload upload() {
        return upload;
    }

    void setUpload(@Nullable Upload next) {
        upload = next;
    }

    /** Libère la mémoire d'un envoi qui n'avance plus. */
    public void expire(long now) {
        if (upload != null && upload.chunks().expired(now)) {
            upload = null;
        }
    }
}
