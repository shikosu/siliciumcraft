package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioBench;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Atelier commun à tous les racks : les fils qui remesurent les modules et construisent les voix, et la mémoire des
 * mesures déjà faites. Ses fils s'arrêtent d'eux-mêmes quand il n'y a plus rien à faire.
 */
public final class ModuleWorkshop implements AutoCloseable {

    static final String THREAD_NAME = "SiliciumCraft rack workshop";
    /** Fils des mesures, qui durent jusqu'à dix secondes. */
    private static final int BENCH_THREADS = 2;
    /** Fil des voix sans mesure, prêtes en quelques millisecondes : elles n'attendent pas derrière les mesures. */
    private static final int BUILD_THREADS = 1;
    private static final long IDLE_S = 5;
    /** Mesures gardées, les plus récemment utilisées ; une pèse de 5 à 20 ko, une percussion 0,4 Mo au plus. */
    private static final int MAX_REPORTS = 128;
    private static final float LOAD_FACTOR = 0.75F;

    private final Function<SchematicDesign, AudioReport> bench;
    private final ThreadPoolExecutor benchThreads = threads(BENCH_THREADS);
    private final ThreadPoolExecutor buildThreads = threads(BUILD_THREADS);
    private final Map<SchematicDesign, AudioReport> reports = new LinkedHashMap<>(16, LOAD_FACTOR, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<SchematicDesign, AudioReport> eldest) {
            return size() > MAX_REPORTS;
        }
    };

    public ModuleWorkshop() {
        this(AudioBench::test);
    }

    ModuleWorkshop(Function<SchematicDesign, AudioReport> bench) {
        this.bench = bench;
    }

    private static ThreadPoolExecutor threads(int count) {
        ThreadPoolExecutor threads = new ThreadPoolExecutor(count, count, IDLE_S, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), task -> {
                    Thread thread = new Thread(task, THREAD_NAME);
                    thread.setDaemon(true); // n'empêche pas le jeu de se fermer
                    thread.setPriority(Thread.MIN_PRIORITY + 1); // le jeu et le son passent d'abord
                    return thread;
                });
        threads.allowCoreThreadTimeOut(true);
        return threads;
    }

    /**
     * Après {@link #close}, la tâche est simplement oubliée.
     *
     * @param measures vrai si la tâche appelle {@link #measure}
     */
    Future<?> submit(Runnable task, boolean measures) {
        try {
            return (measures ? benchThreads : buildThreads).submit(task);
        } catch (RejectedExecutionException closed) {
            return CompletableFuture.completedFuture(null);
        }
    }

    /** Interrompt une tâche, ou la retire de la file si elle attend encore. */
    void cancel(Future<?> task) {
        task.cancel(true);
        // submit range la tâche qu'il rend : c'est le même objet.
        benchThreads.getQueue().remove(task);
        buildThreads.getQueue().remove(task);
    }

    /**
     * Mesure un circuit, ou retrouve sa mesure. Dure jusqu'à dix secondes : à n'appeler que depuis {@link #submit}.
     *
     * @throws java.util.concurrent.CancellationException si la tâche est interrompue
     * @throws IllegalArgumentException si le schéma est mal formé : il vient d'une fiche fabriquée à la main
     */
    AudioReport measure(SchematicDesign design) {
        synchronized (reports) {
            AudioReport known = reports.get(design);
            if (known != null) {
                return known;
            }
        }
        List<ErcIssue> issues = DesignValidator.validate(design);
        if (!issues.isEmpty()) {
            throw new IllegalArgumentException("Schéma mal formé : " + issues.getFirst());
        }
        AudioReport report = bench.apply(design);
        synchronized (reports) {
            reports.put(design, report);
        }
        return report;
    }

    /** Interrompt les mesures en cours et arrête les fils. */
    @Override
    public void close() {
        benchThreads.shutdownNow();
        buildThreads.shutdownNow();
    }
}
