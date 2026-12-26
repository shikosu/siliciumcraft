package eu.teovidal.siliciumcraft.sim.audio;

import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;

/**
 * Écoute d'un schéma, calculée sur son propre fil. L'écran la lance, lit son avancement, puis prend le son avec
 * {@link #poll}. Le circuit extrait n'est plus jamais modifié : retoucher le schéma ne change pas le calcul en cours.
 *
 * <p>Toutes les méthodes s'appellent depuis le même fil, celui de l'écran.
 */
public final class ListeningSession implements AutoCloseable {

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "SiliciumCraft listening");
        thread.setDaemon(true); // n'empêche pas le jeu de se fermer
        return thread;
    });
    private SoundCalculation calculation;
    private Future<ListeningResult> running;

    /** Lance un calcul ; celui qui était en cours est abandonné. */
    public void start(ExtractedCircuit circuit, ListenedSignal signal) {
        start(new SoundCalculation(circuit, signal));
    }

    void start(SoundCalculation next) {
        cancel();
        calculation = next;
        running = executor.submit(next::run);
    }

    /** Abandonne le calcul en cours, s'il y en a un : il s'arrête au pas suivant. */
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
     * @return le son, une seule fois, dès que le calcul est fini
     * @throws IllegalStateException si le calcul s'est arrêté sur une erreur de programme
     */
    public Optional<ListeningResult> poll() {
        if (running == null || !running.isDone()) {
            return Optional.empty();
        }
        Future<ListeningResult> finished = running;
        running = null;
        try {
            return Optional.of(finished.get());
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException failure) {
            throw new IllegalStateException("L'écoute s'est arrêtée sur une erreur", failure.getCause());
        }
    }

    @Override
    public void close() {
        cancel();
        executor.shutdownNow();
    }
}
