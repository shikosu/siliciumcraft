package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver.StepResult;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Simulation d'aperçu, sur son propre fil : l'écran ne fait que lire {@link #latest()}.
 *
 * <p>Vitesse : le temps réel, mais au plus une division d'oscilloscope toutes les 100 ms (décision
 * D31). À 1 µs/div, on voit donc le circuit 100 000 fois au ralenti. Si le calcul ne suit pas, la
 * simulation ralentit encore, sans jamais bloquer le jeu.
 *
 * <p>Le solveur est celui des cartes posées ({@link AdaptiveSolver}) : ce que montre l'aperçu est ce que
 * fera la carte. L'oscilloscope garde un point par pas de la base de temps ; entre deux points, le solveur
 * fait autant de pas qu'il lui en faut.
 */
public final class PreviewSession implements AutoCloseable {

    /** Durée réelle minimale d'une division, en secondes. */
    private static final double MIN_DIVISION_REAL_S = 0.1;
    /** Période de publication, en millisecondes : environ 50 images par seconde. */
    private static final long PUBLISH_PERIOD_MS = 20;
    private static final double NS_PER_S = 1.0e9;
    /** Première fenêtre de mesure de la charge thermique, en divisions : un demi-écran d'oscilloscope. */
    private static final int HEAT_WINDOW_DIVISIONS = TimeBase.DIVISIONS / 2;
    /** Écart admis sur la date d'un point, en fraction de l'intervalle entre deux points : les arrondis. */
    private static final double SAMPLE_MARGIN = 1.0e-6;
    /** Échauffement à partir duquel un composant est signalé, en fraction de sa limite. */
    private static final double WARM = 0.5;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "SiliciumCraft preview");
        thread.setDaemon(true); // n'empêche pas le jeu de se fermer
        return thread;
    });
    private Future<?> running;
    /** {@code volatile} : le fil de l'écran voit toujours la dernière photo publiée. */
    private volatile PreviewSnapshot latest =
            new PreviewSnapshot(0, 0.0, 0.0, new double[0], List.of(), Map.of(),
                    Optional.empty(), Optional.empty(), Map.of());

    /**
     * Remplace la simulation en cours par une nouvelle, qui repart de t = 0.
     *
     * @param revision numéro du schéma, recopié dans les photos
     * @param circuit  circuit extrait par {@link CircuitExtractor#forPreview}
     * @param probes   points mesurés
     * @param timeBase base de temps, qui fixe aussi le pas de calcul
     */
    public void start(int revision, ExtractedCircuit circuit, List<GridPoint> probes,
                      TimeBase timeBase) {
        stop();
        running = executor.submit(() -> new Run(revision, circuit, probes, timeBase).loop());
    }

    /** Arrête la simulation en cours ; la dernière photo reste lisible. */
    public void stop() {
        if (running != null) {
            running.cancel(true); // interrompt le fil : la boucle s'arrête au pas suivant
        }
    }

    /** @return la dernière photo publiée */
    public PreviewSnapshot latest() {
        return latest;
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }

    /** Une simulation, du début à son interruption. N'existe que sur le fil de calcul. */
    private final class Run {
        private final int revision;
        private final ExtractedCircuit circuit;
        private final List<Channel> channels = new ArrayList<>();
        private final TimeBase timeBase;
        private final StressMonitor stress;
        private final AdaptiveSolver solver;
        private final StepResult result = new StepResult();
        /** Points d'oscilloscope déjà enregistrés. */
        private long samples;

        Run(int revision, ExtractedCircuit circuit, List<GridPoint> probes, TimeBase timeBase) {
            this.revision = revision;
            this.circuit = circuit;
            this.timeBase = timeBase;
            this.stress = new StressMonitor(circuit.ratings(),
                    HEAT_WINDOW_DIVISIONS * TimeBase.STEPS_PER_DIVISION * timeBase.timeStepS());
            this.solver = new AdaptiveSolver(circuit.circuit().nodeCount(), circuit.circuit().components(),
                    timeBase.timeStepS());
            for (GridPoint probe : probes) {
                channels.add(new Channel(circuit.ammeterAt(probe).orElse(null),
                        circuit.nodeAt(probe).orElse(null)));
            }
        }

        void loop() {
            if (circuit.circuit().components().isEmpty()) {
                publish(0.0, 0.0, null, Optional.empty());
                return;
            }
            double targetSpeed = Math.min(1.0, timeBase.divisionS() / MIN_DIVISION_REAL_S);
            long publishedNs = System.nanoTime();
            double publishedS = 0.0;
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    // Avance jusqu'à la date visée, ou jusqu'à la fin du temps de calcul permis.
                    double goalS = publishedS + targetSpeed * PUBLISH_PERIOD_MS / 1.0e3;
                    long deadlineNs = publishedNs + PUBLISH_PERIOD_MS * 1_000_000;
                    do {
                        step();
                    } while (solver.timeS() < goalS && System.nanoTime() < deadlineNs
                            && stress.destroyed().isEmpty()
                            && !Thread.currentThread().isInterrupted());

                    long waitMs = (deadlineNs - System.nanoTime()) / 1_000_000;
                    if (waitMs > 0) {
                        Thread.sleep(waitMs);
                    }
                    long nowNs = System.nanoTime();
                    double elapsedS = (nowNs - publishedNs) / NS_PER_S;
                    double simulatedS = solver.timeS() - publishedS;
                    // La simulation est au ralenti, pas la chaleur.
                    stress.hold(Math.max(0.0, elapsedS - simulatedS));
                    publish(solver.timeS(), simulatedS / elapsedS, result.solution(), Optional.empty());
                    if (stress.destroyed().isPresent()) {
                        return; // l'éditeur retire le composant et relance la simulation
                    }
                    publishedNs = nowNs;
                    publishedS = solver.timeS();
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt(); // arrêt demandé : rien à signaler
            } catch (SingularMatrixException failure) {
                publish(solver.timeS(), 0.0, result.solution(), Optional.of(circuit.explain(failure)));
            } catch (NonConvergenceException failure) {
                publish(solver.timeS(), 0.0, result.solution(), Optional.of(circuit.explain(failure)));
            }
        }

        /** Un pas du solveur, sans dépasser la date du prochain point d'oscilloscope. */
        private void step() {
            // Date calculée par un produit : les arrondis des pas ne s'accumulent pas.
            double sampleS = (samples + 1) * timeBase.timeStepS();
            double stepS = solver.step(sampleS - solver.timeS(), result);
            stress.record(solver.components(), result.middle(), stepS * StepResult.MIDDLE_WEIGHT);
            stress.record(solver.components(), result.solution(), stepS * StepResult.END_WEIGHT);
            if (sampleS - solver.timeS() <= SAMPLE_MARGIN * timeBase.timeStepS()) {
                samples++;
                for (Channel channel : channels) {
                    channel.record(result.solution());
                }
            }
        }

        private void publish(double timeS, double speed, Solution solution, Optional<ErcIssue> issue) {
            double[] netVolts = new double[circuit.nets().netCount()];
            Arrays.fill(netVolts, Double.NaN);
            if (solution != null) {
                for (Map.Entry<Integer, Node> entry : circuit.nodeOfNet().entrySet()) {
                    netVolts[entry.getKey()] = solution.voltage(entry.getValue());
                }
            }
            if (!Thread.currentThread().isInterrupted()) {
                latest = new PreviewSnapshot(revision, timeS, speed, netVolts,
                        channels.stream().map(Channel::trace).toList(), warmParts(), burn(), issue, motion());
            }
        }

        private Map<Part, Double> warmParts() {
            Map<Part, Double> warm = new HashMap<>();
            for (int i = 0; i < circuit.origins().size(); i++) {
                if (stress.heat(i) >= WARM) {
                    warm.merge(circuit.origins().get(i), stress.heat(i), Math::max);
                }
            }
            return Map.copyOf(warm);
        }

        private Map<Part, Double> motion() {
            Map<Part, Double> moving = new HashMap<>();
            for (int i = 0; i < circuit.origins().size(); i++) {
                Part part = circuit.origins().get(i);
                switch (solver.components().get(i)) {
                    case Relay relay -> moving.put(part, relay.position());
                    case Triode triode -> moving.put(part, Math.min(1.0, triode.heat()));
                    case VacuumDiode diode -> moving.put(part, Math.min(1.0, diode.heat()));
                    default -> { }
                }
            }
            return Map.copyOf(moving);
        }

        private Optional<PreviewSnapshot.Burn> burn() {
            OptionalInt destroyed = stress.destroyed();
            return destroyed.isEmpty() ? Optional.empty() : Optional.of(new PreviewSnapshot.Burn(
                    circuit.origins().get(destroyed.getAsInt()), stress.worst(destroyed.getAsInt())));
        }
    }

    /** Mémoire d'une voie : un tableau circulaire des derniers échantillons. */
    private static final class Channel {
        private final VoltageSource ammeter; // null : la sonde mesure une tension
        private final Node node;             // null : la sonde ne touche rien
        private final double[] ring = new double[TimeBase.SAMPLES];
        private long count;

        Channel(VoltageSource ammeter, Node node) {
            this.ammeter = ammeter;
            this.node = node;
        }

        void record(Solution solution) {
            double value = ammeter != null ? solution.current(ammeter)
                    : node != null ? solution.voltage(node) : Double.NaN;
            ring[(int) (count % ring.length)] = value;
            count++;
        }

        /** Recopie les échantillons dans l'ordre du temps. */
        PreviewSnapshot.Trace trace() {
            int size = (int) Math.min(count, ring.length);
            double[] samples = new double[size];
            for (int i = 0; i < size; i++) {
                samples[i] = ring[(int) ((count - size + i) % ring.length)];
            }
            return new PreviewSnapshot.Trace(ammeter != null, samples);
        }
    }
}
