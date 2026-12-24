package eu.teovidal.siliciumcraft.client.sound;

import java.nio.ShortBuffer;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.audio.rack.Splice;

/**
 * File d'attente entre le fil de calcul et le fil du son, pour un seul flux.
 *
 * <p>Le jeu garde toujours {@value #QUEUED_BUFFERS} tampons dans OpenAL ({@code Channel}) et, une fois par tick,
 * remplace ceux qui sont finis. Juste après, 4 tampons attendent, dont le premier est entamé. Il suffit donc que le son
 * calculé et pas encore entendu dure 4 tampons, plus une petite marge :
 *
 * <pre>
 *   ┌───────────── avance constante : 0,143 s ─────────────┐
 *   entendu ► [ tampons d'OpenAL, 96 à 128 ms ][ file ] ◄ calculé
 * </pre>
 *
 * La file se remplit au rythme où OpenAL se vide ({@link #missing}), et non d'un coup après chaque tick : un geste
 * attendrait sinon un tick de plus.
 *
 * <p>Un seul fil écrit et un seul lit, sans verrou : chacun n'avance que son propre compteur volatile, après avoir
 * touché aux échantillons. Ni l'un ni l'autre n'attend jamais.
 */
final class RackFeed {

    /** Taille d'un tampon, en échantillons : 32 ms. Il en reste trois entiers après un tick, donc 96 ms de répit. */
    static final int BUFFER_SAMPLES = 1536;
    /** {@code Channel.QUEUED_BUFFER_COUNT}, qui est privé. */
    static final int QUEUED_BUFFERS = 4;
    /**
     * 15 ms : le fil de calcul se réveille en retard de quelques millisecondes, et la carte son avance par à-coups. Avec
     * 10 ms, la simulation de {@code RackFeedTest} montre un trou toutes les 25 minutes ; avec 15 ms, aucun en 16 heures.
     */
    private static final int MARGIN_SAMPLES = 15 * ModuleVoice.RATE_HZ / 1_000;
    static final int LEAD_SAMPLES = QUEUED_BUFFERS * BUFFER_SAMPLES + MARGIN_SAMPLES;

    private static final long SECOND_NS = 1_000_000_000L;
    private static final long BUFFER_NS = BUFFER_SAMPLES * SECOND_NS / ModuleVoice.RATE_HZ;
    /** Les tampons demandés au même tick se suivent de bien plus près, en nanosecondes. */
    private static final long SAME_TICK_NS = 5_000_000L;
    /** La carte son avance par à-coups de 10 à 25 ms : l'horloge n'est corrigée vers le bas qu'au-delà. */
    private static final long DEVICE_STEP_NS = 25_000_000L;
    /**
     * Retard donné à l'horloge à chaque tick, en nanosecondes. Il rattrape une carte son un peu plus lente que le
     * processeur ; la borne haute de {@link #heard} le corrige aussitôt s'il est de trop.
     */
    private static final long CLOCK_SLACK_NS = 20_000L;

    /** Puissance de deux, plus grande que l'avance. */
    private static final int CAPACITY = 1 << 13;

    private final short[] ring = new short[CAPACITY];
    /** Échantillons écrits depuis le début ; avancé par le fil de calcul. */
    private volatile long written;
    /** Échantillons lus depuis le début ; avancé par le fil du son. */
    private volatile long read;
    /** Instant où OpenAL aura tout joué, d'après l'horloge {@code System.nanoTime} ; écrit par le fil du son. */
    private volatile long emptyAtNs;
    /** Tampons demandés par le jeu : tant qu'il change, le flux est vivant. */
    private volatile int requests;
    private volatile int gaps;
    private volatile boolean closed;

    // ---- Fil du son ----
    private final Splice splice = new Splice();
    private boolean flowing;
    private long lastRequestNs;

    RackFeed(long nowNs) {
        emptyAtNs = nowNs;
        lastRequestNs = nowNs;
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /** @return le nombre d'échantillons à écrire pour tenir l'avance ; négatif s'il y en a trop */
    int missing(long nowNs) {
        long queued = Math.clamp((emptyAtNs - nowNs) * ModuleVoice.RATE_HZ / SECOND_NS, 0L,
                QUEUED_BUFFERS * (long) BUFFER_SAMPLES);
        return (int) (LEAD_SAMPLES - queued - waiting());
    }

    /** Ajoute des échantillons ; il ne faut pas en donner plus que {@link #missing}. */
    void write(short[] samples, int count) {
        long at = written;
        int start = (int) at & CAPACITY - 1;
        int first = Math.min(count, CAPACITY - start);
        System.arraycopy(samples, 0, ring, start, first);
        System.arraycopy(samples, first, ring, 0, count - first);
        written = at + count;
    }

    // ---- Fil du son ------------------------------------------------------------------------------------------

    /**
     * Remplit un tampon. S'il manque des échantillons, le son s'éteint en 10 ms, et il remontera de même : le fil du
     * son n'attend pas ceux qui sont en retard.
     */
    void read(ShortBuffer target, long nowNs) {
        heard(nowNs);
        long at = read;
        int count = target.remaining();
        int ready = Math.min(count, waiting());
        if (ready < count && flowing) {
            gaps++; // un seul fil écrit ce compteur
        }
        for (int i = 0; i < count; i++) {
            boolean present = i < ready;
            if (present != flowing) {
                flowing = present;
                splice.start();
            }
            target.put((short) Math.round(splice.next(present ? ring[(int) (at + i) & CAPACITY - 1] : 0.0)));
        }
        read = at + ready;
    }

    /** Met l'horloge à jour quand le jeu demande un tampon. */
    private void heard(long nowNs) {
        long emptyAt = emptyAtNs;
        if (nowNs - lastRequestNs > SAME_TICK_NS) {
            emptyAt += CLOCK_SLACK_NS;
            if (requests >= QUEUED_BUFFERS) {
                // À la fin du tick précédent, il restait au moins trois tampons entiers. Sert après une pause.
                emptyAt = later(emptyAt, lastRequestNs + (QUEUED_BUFFERS - 1) * BUFFER_NS - DEVICE_STEP_NS);
            }
        }
        // Avec ce tampon de plus, il n'y en a jamais plus de quatre.
        emptyAt = later(emptyAt, nowNs) + BUFFER_NS;
        long fullNs = nowNs + QUEUED_BUFFERS * BUFFER_NS;
        emptyAtNs = emptyAt - fullNs > 0 ? fullNs : emptyAt;
        lastRequestNs = nowNs;
        requests++; // un seul fil écrit ce compteur
    }

    /** {@code nanoTime} peut déborder : on ne compare que des différences. */
    private static long later(long a, long b) {
        return a - b > 0 ? a : b;
    }

    /** Le flux est fini : le jeu a coupé le son, ou l'a laissé s'arrêter. */
    void close() {
        closed = true;
    }

    // ---- N'importe quel fil ----------------------------------------------------------------------------------

    private int waiting() {
        return (int) (written - read);
    }

    boolean isClosed() {
        return closed;
    }

    /** @return le nombre de tampons demandés par le jeu depuis le début */
    int requests() {
        return requests;
    }

    /** @return combien de fois le son s'est interrompu, faute d'échantillons calculés à temps */
    int gaps() {
        return gaps;
    }
}
