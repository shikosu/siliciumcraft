package eu.teovidal.siliciumcraft.client.sound;

import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;

/**
 * Le fil qui calcule le son de tous les racks audibles. Il sert chacun à son tour, par petits morceaux, et ne fait
 * qu'entretenir l'avance de leurs files ({@link RackFeed}) et faire regarnir leurs flux ({@link RackPump}).
 *
 * <p>Un lecteur n'est calculé que par ce fil. Une fois {@link #close} appelé, ses racks ne servent plus à personne.
 */
final class RackSoundThread implements AutoCloseable {

    /** Échantillons calculés d'affilée pour un rack : 2,7 ms de son. */
    private static final int CHUNK_SAMPLES = 4 * RackPlayer.BLOCK;
    /** Sieste quand toutes les files sont pleines, en nanosecondes : moins qu'un morceau de son. */
    private static final long NAP_NS = 2_000_000L;
    /** La même quand le jeu est en pause. */
    private static final long PAUSED_NAP_NS = 50_000_000L;

    /** @param feed file du flux ouvert ; un nouveau flux donne une nouvelle ligne */
    record Line(RackPlayer player, RackFeed feed, RackPump pump) {
    }

    /** Remplacé en entier à chaque changement, par le fil du jeu. */
    private volatile Line[] lines = {};
    private volatile boolean paused;
    private volatile boolean open = true;
    private final Thread thread;

    RackSoundThread() {
        thread = new Thread(this::run, "SiliciumCraft rack sound");
        thread.setDaemon(true); // n'empêche pas le jeu de se fermer
        thread.setPriority(Thread.NORM_PRIORITY + 2); // un retard s'entend
        thread.start();
    }

    // ---- Fil du jeu ------------------------------------------------------------------------------------------

    void add(Line line) {
        Line[] more = Arrays.copyOf(lines, lines.length + 1);
        more[lines.length] = line;
        lines = more;
        LockSupport.unpark(thread);
    }

    void remove(Line line) {
        lines = Arrays.stream(lines).filter(other -> other != line).toArray(Line[]::new);
    }

    /** En pause, rien n'est calculé : le son reprendra exactement où il en était. */
    void setPaused(boolean paused) {
        this.paused = paused;
        LockSupport.unpark(thread);
    }

    /** Arrête le fil : il finit son morceau, moins d'une milliseconde. */
    @Override
    public void close() {
        open = false;
        LockSupport.unpark(thread);
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    private void run() {
        short[] chunk = new short[CHUNK_SAMPLES];
        while (open) {
            if (paused) {
                LockSupport.parkNanos(this, PAUSED_NAP_NS);
            } else if (!serve(lines, chunk)) {
                LockSupport.parkNanos(this, NAP_NS);
            }
        }
    }

    /** @return vrai si au moins une file manquait de son */
    private static boolean serve(Line[] lines, short[] chunk) {
        boolean busy = false;
        for (Line line : lines) {
            if (!line.feed().isClosed() && line.feed().missing(System.nanoTime()) >= CHUNK_SAMPLES) {
                line.player().render(chunk, CHUNK_SAMPLES);
                line.feed().write(chunk, CHUNK_SAMPLES);
                busy = true;
            } else {
                line.pump().ask(System.nanoTime()); // la file est pleine : le flux y trouvera ce qu'il lui faut
            }
        }
        return busy;
    }
}
