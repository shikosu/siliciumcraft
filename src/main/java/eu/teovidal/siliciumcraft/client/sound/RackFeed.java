package eu.teovidal.siliciumcraft.client.sound;

import java.nio.ShortBuffer;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.audio.rack.Splice;

/**
 * File d'attente entre le fil de calcul et le fil du son, pour un seul flux.
 *
 * <p>Le jeu garde toujours {@value #QUEUED_BUFFERS} tampons dans OpenAL ({@code Channel}) ; {@link RackPump} remplace
 * ceux qui sont finis. Juste après, 4 tampons attendent, dont le premier est entamé. Il suffit donc que le son calculé
 * et pas encore entendu dure 4 tampons, plus une petite marge :
 *
 * <pre>
 *   ┌──────────── avance constante : 75 ms ────────────┐
 *   entendu ► [ tampons d'OpenAL, 45 à 60 ms ][ file ] ◄ calculé
 * </pre>
 *
 * La file se remplit au rythme où OpenAL se vide ({@link #missing}), et non d'un coup après chaque demande.
 *
 * <p>Un seul fil écrit et un seul lit, sans verrou : chacun n'avance que son propre compteur volatile, après avoir
 * touché aux échantillons. Ni l'un ni l'autre n'attend jamais.
 */
final class RackFeed {

    /** Taille habituelle, 15 ms : trois tampons couvrent deux pas d'une carte son qui avance de 21 ms à la fois. */
    static final int SHORT_BUFFER_SAMPLES = 720;
    /** Taille de repli, 32 ms, pour une carte son qui avance par plus grands pas. */
    static final int LONG_BUFFER_SAMPLES = 1536;
    /** {@code Channel.QUEUED_BUFFER_COUNT}, qui est privé. */
    static final int QUEUED_BUFFERS = 4;
    /**
     * 15 ms : le fil de calcul se réveille en retard de quelques millisecondes, et la carte son avance par à-coups. Dans
     * la simulation de {@code RackFeedTest}, avec un arrêt du jeu de 0 à 20 ms chaque seconde, 12 ms donnent deux trous
     * en 18 heures ; 15 ms, aucun.
     */
    private static final int MARGIN_SAMPLES = 15 * ModuleVoice.RATE_HZ / 1_000;

    private static final long SECOND_NS = 1_000_000_000L;
    /** Les tampons demandés d'un coup se suivent de bien plus près, en nanosecondes. */
    private static final long SAME_REFILL_NS = 2_000_000L;
    /** La carte son avance par à-coups de 10 à 25 ms : l'horloge n'est corrigée vers le bas qu'au-delà. */
    private static final long DEVICE_STEP_NS = 25_000_000L;
    /**
     * L'horloge est retardée de 1/{@value} du temps passé. Cela rattrape une carte son un peu plus lente que le
     * processeur, et en moins de 10 s l'avance de trop prise pendant une pause ; la borne haute de {@link #heard}
     * corrige aussitôt ce qui est de trop.
     */
    private static final long CLOCK_SLACK_DIVISOR = 250L;

    /** Un arrêt plus long que quatre tampons longs aurait vidé n'importe quel flux. */
    private static final long HOPELESS_NS = QUEUED_BUFFERS * LONG_BUFFER_SAMPLES * SECOND_NS / ModuleVoice.RATE_HZ;

    /** Puissance de deux, plus grande que l'avance. */
    private static final int CAPACITY = 1 << 13;

    private final int bufferSamples;
    private final long bufferNs;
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
    /** Le flux s'est arrêté parce qu'il s'est vidé. */
    private volatile boolean starved;
    /** On sait déjà pourquoi il s'est arrêté. */
    private volatile boolean judged;
    private volatile boolean closed;

    // ---- Fil du son ----
    private final Splice splice = new Splice();
    private boolean flowing;
    private long lastRequestNs;
    /** Le dernier remplissage est arrivé trop tard, ou presque. */
    private boolean lateRefill;

    /** @param bufferSamples taille des tampons, au plus {@link #LONG_BUFFER_SAMPLES} */
    RackFeed(long nowNs, int bufferSamples) {
        this.bufferSamples = bufferSamples;
        this.bufferNs = bufferSamples * SECOND_NS / ModuleVoice.RATE_HZ;
        emptyAtNs = nowNs;
        lastRequestNs = nowNs;
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /** @return le nombre d'échantillons à écrire pour tenir l'avance ; négatif s'il y en a trop */
    int missing(long nowNs) {
        long queued = Math.clamp((emptyAtNs - nowNs) * ModuleVoice.RATE_HZ / SECOND_NS, 0L,
                QUEUED_BUFFERS * (long) bufferSamples);
        return (int) (QUEUED_BUFFERS * bufferSamples + MARGIN_SAMPLES - queued - waiting());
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
        if (nowNs - lastRequestNs > SAME_REFILL_NS) {
            lateRefill = isLow(nowNs);
            emptyAt += (nowNs - lastRequestNs) / CLOCK_SLACK_DIVISOR;
            if (requests >= QUEUED_BUFFERS) {
                // Après la demande précédente, il restait au moins trois tampons entiers. Sert après une pause.
                emptyAt = later(emptyAt, lastRequestNs + (QUEUED_BUFFERS - 1) * bufferNs - DEVICE_STEP_NS);
            }
        }
        // Avec ce tampon de plus, il n'y en a jamais plus de quatre.
        emptyAt = later(emptyAt, nowNs) + bufferNs;
        long fullNs = nowNs + QUEUED_BUFFERS * bufferNs;
        emptyAtNs = emptyAt - fullNs > 0 ? fullNs : emptyAt;
        lastRequestNs = nowNs;
        requests++; // un seul fil écrit ce compteur
    }

    /** @return vrai si le flux est vide, à un pas de la carte son près, et que des tampons plus longs l'auraient évité */
    private boolean isLow(long nowNs) {
        return requests >= QUEUED_BUFFERS && emptyAtNs - nowNs < DEVICE_STEP_NS && nowNs - lastRequestNs < HOPELESS_NS;
    }

    /** Le canal s'est arrêté. Encore plein, c'est le jeu qui l'a coupé. */
    void stopped(long nowNs) {
        if (!judged) {
            starved = isLow(nowNs);
            judged = true;
        }
    }

    /** {@code nanoTime} peut déborder : on ne compare que des différences. */
    private static long later(long a, long b) {
        return a - b > 0 ? a : b;
    }

    /** Le flux est fini : le jeu a coupé le son, ou l'a laissé s'arrêter. */
    void close() {
        if (!judged) { // le jeu a vu l'arrêt avant la pompe : il vient de regarnir, puis ferme
            starved = lateRefill;
            judged = true;
        }
        closed = true;
    }

    // ---- N'importe quel fil ----------------------------------------------------------------------------------

    private int waiting() {
        return (int) (written - read);
    }

    boolean isClosed() {
        return closed;
    }

    int bufferSamples() {
        return bufferSamples;
    }

    /** @return le nombre de tampons demandés par le jeu depuis le début */
    int requests() {
        return requests;
    }

    /** @return vrai si le flux s'est arrêté faute de tampons, et non parce que le jeu l'a coupé */
    boolean isStarved() {
        return starved;
    }

    /** @return combien de fois le son s'est interrompu, faute d'échantillons calculés à temps */
    int gaps() {
        return gaps;
    }
}
