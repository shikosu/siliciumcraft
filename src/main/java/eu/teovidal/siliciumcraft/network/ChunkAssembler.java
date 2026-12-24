package eu.teovidal.siliciumcraft.network;

import java.util.Optional;

import eu.teovidal.siliciumcraft.design.BlobStore;

/**
 * Recolle un fichier envoyé par morceaux. La taille annoncée est vérifiée avant toute allocation, les
 * morceaux doivent se suivre, et un envoi qui n'avance plus expire.
 *
 * <p>Classe sans import Minecraft, testée en JUnit. Le temps est compté en ticks.
 */
public final class ChunkAssembler {

    /** Taille maximale d'un morceau, en octets. */
    public static final int CHUNK_BYTES = 16 * 1024;
    /** Sans nouveau morceau pendant 10 s, l'envoi est abandonné. */
    public static final int TIMEOUT_TICKS = 200;
    /** Débit admis : un morceau tous les 50 ms, soit un par tick d'un client à pleine vitesse. */
    private static final double BYTES_PER_MS = CHUNK_BYTES / 50.0;

    /**
     * @return la limite de débit des morceaux d'un joueur. Son temps est en <b>millisecondes réelles</b>, pas en
     *         ticks : un serveur lent ou un à-coup du réseau livre les morceaux groupés. La réserve vaut le plus
     *         gros fichier entier ; la mémoire reste bornée par l'envoi unique et la taille annoncée.
     */
    static TokenBucket uploadBucket() {
        return new TokenBucket(BlobStore.MAX_BLOB_BYTES, BYTES_PER_MS);
    }

    private final byte[] data;
    private int received;
    private long lastTick;

    private ChunkAssembler(int total, long now) {
        data = new byte[total];
        lastTick = now;
    }

    /** @return vide si la taille annoncée est nulle, négative ou au-delà de {@code maxBytes} */
    public static Optional<ChunkAssembler> start(int total, int maxBytes, long now) {
        return total <= 0 || total > maxBytes ? Optional.empty() : Optional.of(new ChunkAssembler(total, now));
    }

    /**
     * @return {@code false} si le morceau ne suit pas le précédent, est vide, trop gros ou dépasse la
     *         taille annoncée, ou si l'envoi a expiré : il est alors à abandonner
     */
    public boolean append(int offset, byte[] chunk, long now) {
        if (expired(now) || offset != received || chunk.length == 0 || chunk.length > CHUNK_BYTES
                || chunk.length > data.length - received) {
            return false;
        }
        System.arraycopy(chunk, 0, data, received, chunk.length);
        received += chunk.length;
        lastTick = now;
        return true;
    }

    public boolean expired(long now) {
        return now - lastTick > TIMEOUT_TICKS;
    }

    public int total() {
        return data.length;
    }

    public boolean complete() {
        return received == data.length;
    }

    /** @return le fichier entier, quand {@link #complete} */
    public byte[] data() {
        if (!complete()) {
            throw new IllegalStateException("Envoi inachevé");
        }
        return data;
    }
}
