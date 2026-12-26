package eu.teovidal.siliciumcraft.sim.curves;

import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Tracés calculés sur leur propre fil. L'écran lance un calcul, lit son avancement, puis prend le résultat avec
 * {@link #poll}. Une nouvelle demande abandonne la précédente.
 *
 * <p>Toutes les méthodes s'appellent depuis le même fil, celui de l'écran.
 */
public final class CurveSession implements AutoCloseable {

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "SiliciumCraft curves");
        thread.setDaemon(true); // n'empêche pas le jeu de se fermer
        return thread;
    });
    private CurveCalculation calculation;
    private Future<CurveResult> running;

    /** Lance un calcul ; celui qui était en cours est abandonné. */
    public void start(CurveCalculation next) {
        cancel();
        calculation = next;
        running = executor.submit(next::run);
    }

    /** Abandonne le calcul en cours, s'il y en a un : il s'arrête à la résolution suivante. */
    public void cancel() {
        if (running != null) {
            running.cancel(true);
            running = null;
        }
    }

    /** @return vrai entre {@link #start} et le résultat rendu par {@link #poll} */
    public boolean isRunning() {
        return running != null;
    }

    /** @return l'avancement du calcul, de 0 à 1 ; 0 sans calcul */
    public double progress() {
        return running == null ? 0.0 : calculation.progress();
    }

    /**
     * @return le résultat, une seule fois, dès que le calcul est fini
     * @throws IllegalStateException si le calcul s'est arrêté sur une erreur de programme
     */
    public Optional<CurveResult> poll() {
        if (running == null || !running.isDone()) {
            return Optional.empty();
        }
        Future<CurveResult> finished = running;
        running = null;
        try {
            return Optional.of(finished.get());
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Le tracé s'est arrêté sur une erreur", failure.getCause());
        }
    }

    @Override
    public void close() {
        cancel();
        executor.shutdownNow();
    }
}
