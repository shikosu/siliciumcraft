package eu.teovidal.siliciumcraft.certification;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;

/**
 * Calcule les certifications de tous les bancs du serveur sur <b>un seul fil</b>, de basse priorité.
 *
 * <p>Chaque essai avance d'une tranche, puis retourne au bout de la file : les bancs sont servis à tour de
 * rôle. Le fil du serveur ne lit que la progression et le verdict, publiés par des champs {@code volatile}
 * (l'équivalent du {@code volatile} de C#).
 *
 * <p>Un essai commencé garde son circuit en mémoire, plus de 10 Mo pour un processeur. Il y en a au plus
 * {@link #MAX_LOADED} à la fois : les suivants attendent, et un essai suspendu cède sa place.
 */
public final class CertificationService {

    /** Un essai, qui avance par petits pas. Une instance n'est touchée que par le fil de calcul. */
    public interface Trial {

        /**
         * @param work budget de ce pas, en événements et évaluations de portes
         * @return le verdict, ou vide s'il reste du travail
         */
        Optional<CertificationReport> advance(int work);

        /** @return le nombre de tests terminés */
        int testsDone();

        /** Libère la mémoire du circuit simulé ; l'essai reprendra au dernier test terminé. */
        void release();
    }

    /** Ce que le banc garde d'un essai demandé. */
    public static final class Job {
        private final Supplier<Trial> factory;
        /** Créé à la première tranche, sur le fil de calcul. */
        @Nullable
        private Trial trial;
        private volatile int testsDone;
        @Nullable
        private volatile CertificationReport report;
        private volatile boolean running;
        private volatile boolean cancelled;
        /** Exécuteur dont la file contient ce travail ; {@code null} s'il n'est dans aucune. */
        @Nullable
        private ExecutorService queuedOn;

        private Job(Supplier<Trial> factory) {
            this.factory = factory;
        }

        public int testsDone() {
            return testsDone;
        }

        /** @return le verdict, ou vide tant que l'essai n'est pas fini */
        public Optional<CertificationReport> report() {
            return Optional.ofNullable(report);
        }
    }

    /** Durée visée d'une tranche : un autre banc n'attend pas plus longtemps son tour. */
    private static final long TURN_NANOS = TimeUnit.MILLISECONDS.toNanos(40);
    /** Travail d'un pas, en événements et évaluations : quelques millisecondes, entre deux contrôles. */
    private static final int STEP_WORK = 100_000;
    /** Essais dont le circuit est en mémoire. */
    static final int MAX_LOADED = 4;

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Le service du serveur en cours ; arrêté avec lui. */
    public static final CertificationService SERVER =
            new CertificationService(SiliciumCraft.MODID + "-certification", TURN_NANOS);

    private final String threadName;
    private final long turnNanos;
    @Nullable
    private ExecutorService executor;
    /** Essais dont le circuit est en mémoire, du plus ancien au plus récent. */
    private final Set<Job> loaded = new LinkedHashSet<>();
    /** Essais qui attendent une place, dans l'ordre d'arrivée. */
    private final Deque<Job> waiting = new ArrayDeque<>();

    /** @param turnNanos durée d'une tranche ; 0 pour un seul pas par tour (tests) */
    CertificationService(String threadName, long turnNanos) {
        this.threadName = threadName;
        this.turnNanos = turnNanos;
    }

    /**
     * @param factory construit l'essai, sur le fil de calcul
     * @return un travail suspendu : {@link #setRunning} le met dans la file
     */
    public Job submit(Supplier<Trial> factory) {
        return new Job(Objects.requireNonNull(factory, "factory"));
    }

    /** Suspend ou reprend un essai. Peut être rappelée à chaque tick. */
    public synchronized void setRunning(Job job, boolean running) {
        job.running = running;
        if (runnable(job) && (executor == null || job.queuedOn != executor)) {
            if (executor == null) {
                executor = newExecutor(); // créé au premier besoin
            }
            enqueue(job, executor);
        }
    }

    /** Abandonne un essai : la tranche en cours s'arrête à son prochain pas. */
    public synchronized void cancel(Job job) {
        job.cancelled = true;
        loaded.remove(job);
        waiting.remove(job);
        if (executor != null) {
            wakeWaiting(executor);
        }
    }

    /** Arrête le fil. Un essai demandé ensuite en crée un autre. */
    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
            loaded.clear();
            waiting.clear();
        }
    }

    private static boolean runnable(Job job) {
        return job.running && !job.cancelled && job.report == null;
    }

    private ExecutorService newExecutor() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, threadName);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
    }

    private void enqueue(Job job, ExecutorService owner) {
        job.queuedOn = owner;
        owner.execute(() -> turn(job, owner));
    }

    private void turn(Job job, ExecutorService owner) {
        synchronized (this) {
            if (owner != executor) {
                job.queuedOn = null;
                return;
            }
            if (!runnable(job)) {
                job.queuedOn = null;
                wakeWaiting(owner); // suspendu : il peut céder sa place
                return;
            }
            if (!load(job)) {
                waiting.add(job); // queuedOn ne change pas : il est toujours dans une file
                return;
            }
        }
        advance(job);
        synchronized (this) {
            if (job.report != null || job.cancelled) {
                job.trial = null; // libère le circuit simulé
                loaded.remove(job);
            }
            if (owner != executor) {
                job.queuedOn = null;
                return;
            }
            if (runnable(job)) {
                enqueue(job, owner); // au bout de la file
            } else {
                job.queuedOn = null;
                wakeWaiting(owner);
            }
        }
    }

    /** Donne à un essai sa place en mémoire, au besoin celle d'un essai suspendu. @return faux s'il n'y en a pas */
    private boolean load(Job job) {
        if (loaded.contains(job)) {
            return true;
        }
        if (loaded.size() >= MAX_LOADED) {
            Job idle = suspended();
            if (idle == null) {
                return false;
            }
            if (idle.trial != null) {
                idle.trial.release();
            }
            loaded.remove(idle);
        }
        loaded.add(job);
        return true;
    }

    /** @return un essai en mémoire qui n'avance plus, ou {@code null} */
    @Nullable
    private Job suspended() {
        for (Job job : loaded) {
            if (!runnable(job)) {
                return job;
            }
        }
        return null;
    }

    /** Remet dans la file le premier essai en attente, s'il y a une place pour lui. */
    private void wakeWaiting(ExecutorService owner) {
        if (!waiting.isEmpty() && (loaded.size() < MAX_LOADED || suspended() != null)) {
            enqueue(waiting.poll(), owner);
        }
    }

    private void advance(Job job) {
        try {
            if (job.trial == null) {
                job.trial = job.factory.get();
            }
            long start = System.nanoTime();
            do {
                Optional<CertificationReport> verdict = job.trial.advance(STEP_WORK);
                job.testsDone = job.trial.testsDone();
                job.report = verdict.orElse(null);
            } while (runnable(job) && !Thread.currentThread().isInterrupted()
                    && System.nanoTime() - start < turnNanos);
        } catch (Throwable bug) { // même une Error : le fil doit survivre, et le banc répondre
            LOGGER.error("Échec du calcul d'une certification", bug);
            job.report = new CertificationReport.Crashed();
        }
    }
}
