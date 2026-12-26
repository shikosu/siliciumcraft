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
import java.util.concurrent.atomic.AtomicReference;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver.StepResult;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.ReactiveComponent;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.NonlinearComponent;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.scope.Acquisition;
import eu.teovidal.siliciumcraft.sim.scope.SampleBuffer;
import eu.teovidal.siliciumcraft.sim.scope.ScopeCapture;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Simulation d'aperçu, sur son propre fil : l'écran ne fait que lire {@link #latest()}.
 *
 * <p>Vitesse : le temps réel, mais au plus une division d'oscilloscope toutes les 100 ms (décision
 * D31). À 1 µs/div, on voit donc le circuit 100 000 fois au ralenti. Si le calcul ne suit pas, la
 * simulation ralentit encore, sans jamais bloquer le jeu.
 *
 * <p>Le solveur est celui des cartes posées ({@link AdaptiveSolver}) : ce que montre l'aperçu est ce que
 * fera la carte. L'oscilloscope garde au moins un point par pas de la base de temps, et ceux que le solveur
 * ajoute sur les fronts. Un réglage changé ({@link #adjust}) agit sur la simulation en cours.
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
    /** Points gardés par voie : au moins quatre écrans. */
    private static final int MEMORY_POINTS = 4 * TimeBase.SAMPLES * 4;
    /** Écart le plus serré entre deux points gardés, en fraction de l'intervalle régulier (sans unité). */
    private static final double MIN_SPACING = 0.25;
    /** Échauffement à partir duquel un composant est signalé, en fraction de sa limite. */
    private static final double WARM = 0.5;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "SiliciumCraft preview");
        thread.setDaemon(true); // n'empêche pas le jeu de se fermer
        return thread;
    });
    private Future<?> running;
    /** La simulation lancée en dernier. */
    private Run active;
    private volatile TriggerSettings trigger = TriggerSettings.DEFAULT;
    /** {@code volatile} : le fil de l'écran voit toujours la dernière photo publiée. */
    private volatile PreviewSnapshot latest =
            new PreviewSnapshot(0, 0.0, 0.0, new double[0], ScopeCapture.EMPTY, Map.of(),
                    Optional.empty(), Optional.empty(), Map.of());

    /**
     * Les composants du circuit au moment de la dernière photo : l'état que montre l'écran.
     *
     * @param setup      schéma simulé
     * @param components composants, dans l'ordre du circuit extrait
     * @param solution   tensions des nœuds ; {@code null} si aucun pas n'a abouti
     */
    private record Present(Setup setup, List<Component> components, Solution solution, double timeS) {
    }

    private volatile Present present;

    /**
     * Donne à un circuit l'état que montre la simulation : c'est lui qui décide, par exemple, de quel côté est une
     * bascule.
     *
     * @param circuit      circuit extrait du même dessin que celui qui est simulé, aux réglages près ; il peut avoir
     *                     un ampèremètre de plus, voir {@link CircuitExtractor#forPreview(SchematicDesign, Part, int)}
     * @param fromRevision première révision de la simulation en cours : l'état d'une simulation plus ancienne ne
     *                     compte pas
     * @return ses composants dans cet état, ou tels quels si rien n'est encore simulé
     */
    public List<Component> inPresentState(ExtractedCircuit circuit, int fromRevision) {
        List<Component> fresh = circuit.circuit().components();
        Present shown = present;
        if (shown == null || shown.setup.revision() < fromRevision || shown.components.size() > fresh.size()) {
            return fresh;
        }
        ExtractedCircuit simulated = shown.setup.circuit();
        // Mêmes nœuds : un composant inchangé reste tel quel, point de fonctionnement compris. Un ampèremètre ajouté
        // coupe une broche du composant qu'il mesure : celui-là est à relier autrement.
        boolean sameNodes = simulated.nodeOfNet().equals(circuit.nodeOfNet());
        boolean added = fresh.size() > shown.components.size();
        Part metered = added ? circuit.origins().getLast() : null;
        Solution at = !sameNodes || shown.solution == null ? null
                : added ? withMeter(shown.solution, (VoltageSource) fresh.getLast()) : shown.solution;
        List<Component> result = new ArrayList<>(fresh);
        for (int i = 0; i < shown.components.size(); i++) {
            Component old = shown.components.get(i);
            if (old.getClass() != fresh.get(i).getClass()) {
                return fresh;
            }
            Part origin = circuit.origins().get(i);
            if (sameNodes && origin.equals(simulated.origins().get(i)) && !origin.equals(metered)) {
                result.set(i, old);
                continue;
            }
            Component next = carried(old, fresh.get(i), shown.timeS);
            // Sans son point de fonctionnement, un AOP seul à repartir de 0 V suffit à retourner son trigger.
            result.set(i, at != null && next instanceof NonlinearComponent bent ? bent.linearizedAt(at) : next);
        }
        return result;
    }

    /** Une solution où l'ampèremètre ajouté a ses deux côtés à la même tension. */
    private static Solution withMeter(Solution shown, VoltageSource meter) {
        Map<Node, Double> volts = new HashMap<>(shown.nodeVoltagesV());
        volts.put(meter.minus(), shown.voltage(meter.plus()));
        return new Solution(volts, shown.sourceCurrentsA());
    }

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
        Run run = new Run(new Setup(revision, circuit, List.copyOf(probes), timeBase));
        active = run;
        running = executor.submit(run::loop);
    }

    /**
     * Change la simulation <b>en cours</b> sans la relancer : les valeurs des composants, les sondes ou la
     * base de temps. Les tensions des condensateurs, les courants des bobines, la position des relais et la
     * chaleur sont conservés.
     *
     * <p>L'appelant garantit que le dessin n'a changé que par ces réglages : mêmes composants aux mêmes
     * places, mêmes fils, même technologie.
     *
     * @return {@code false} si rien ne tourne, ou si le circuit n'a plus la même forme : il faut alors
     *         {@link #start relancer}
     */
    public boolean adjust(int revision, ExtractedCircuit circuit, List<GridPoint> probes, TimeBase timeBase) {
        if (running == null || running.isDone() || !active.accepts(circuit)) {
            return false;
        }
        Setup next = new Setup(revision, circuit, List.copyOf(probes), timeBase);
        Setup waiting;
        do {
            waiting = active.pending.get();
            if (waiting == CLOSED) {
                return false; // la simulation vient de s'arrêter : personne ne lirait ce changement
            }
        } while (!active.pending.compareAndSet(waiting, next));
        return true;
    }

    /** Change le réglage du déclenchement ; pris en compte à la photo suivante. */
    public void setTrigger(TriggerSettings settings) {
        trigger = settings;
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

    /** Marque d'une simulation terminée, dans la case des changements en attente. */
    private static final Setup CLOSED = new Setup(0, null, null, null);

    /** Ce que demande l'éditeur à la simulation. */
    private record Setup(int revision, ExtractedCircuit circuit, List<GridPoint> probes, TimeBase timeBase) {
    }

    /** Une simulation, du début à son interruption. Sauf mention contraire, n'existe que sur le fil de calcul. */
    private final class Run {
        /** Forme du circuit, fixée au départ : lue par le fil de l'écran. */
        private final ExtractedCircuit original;
        /** Changement demandé par l'écran, pas encore appliqué ; {@link #CLOSED} une fois la simulation finie. */
        private final AtomicReference<Setup> pending = new AtomicReference<>();
        private final StepResult result = new StepResult();
        private final Acquisition acquisition = new Acquisition();
        private Setup setup;
        private StressMonitor stress;
        private AdaptiveSolver solver;
        private List<Channel> channels;
        private boolean[] currents;
        private SampleBuffer memory;
        /** Point en cours d'écriture, une valeur par voie. */
        private double[] point;
        /** Origine des dates des points réguliers, et nombre de ceux qui sont passés. */
        private double sampleOriginS;
        private long samples;

        Run(Setup setup) {
            this.setup = setup;
            this.original = setup.circuit();
        }

        /** @return vrai si ce circuit a la même forme que celui de départ (appelée par le fil de l'écran) */
        boolean accepts(ExtractedCircuit changed) {
            List<Component> before = original.circuit().components();
            List<Component> after = changed.circuit().components();
            if (before.size() != after.size() || original.circuit().nodeCount() != changed.circuit().nodeCount()
                    || !original.nodeOfNet().equals(changed.nodeOfNet())) {
                return false;
            }
            for (int i = 0; i < before.size(); i++) {
                if (before.get(i).getClass() != after.get(i).getClass()) {
                    return false;
                }
            }
            return true;
        }

        void loop() {
            try {
                simulate();
            } finally {
                pending.set(CLOSED);
            }
        }

        private void simulate() {
            ExtractedCircuit circuit = setup.circuit();
            this.stress = new StressMonitor(circuit.ratings(), heatWindowS(setup.timeBase()));
            this.solver = new AdaptiveSolver(circuit.circuit().nodeCount(), circuit.circuit().components(),
                    setup.timeBase().timeStepS());
            resetMemory();
            if (circuit.circuit().components().isEmpty()) {
                pending.set(CLOSED);
                publish(0.0, 0.0, null, Optional.empty());
                return;
            }
            // Une panne avec un changement en attente n'arrête rien : le changement est essayé. Chaque
            // tour en consomme un, la boucle ne tourne donc pas seule.
            while (true) {
                try {
                    run();
                    return;
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt(); // arrêt demandé : rien à signaler
                    return;
                } catch (SingularMatrixException failure) {
                    if (stop(setup.circuit().explain(failure))) {
                        return;
                    }
                } catch (NonConvergenceException failure) {
                    if (stop(setup.circuit().explain(failure))) {
                        return;
                    }
                }
            }
        }

        /** @return {@code true} si la panne arrête la simulation : aucun changement n'attend */
        private boolean stop(ErcIssue issue) {
            if (!pending.compareAndSet(null, CLOSED)) {
                return false;
            }
            publish(solver.timeS(), 0.0, result.solution(), Optional.of(issue));
            return true;
        }

        private void run() throws InterruptedException {
            long publishedNs = System.nanoTime();
            double publishedS = solver.timeS();
            while (!Thread.currentThread().isInterrupted()) {
                Setup changed = pending.getAndSet(null);
                if (changed != null) {
                    apply(changed);
                }
                double targetSpeed = Math.min(1.0, setup.timeBase().divisionS() / MIN_DIVISION_REAL_S);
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
                if (stress.destroyed().isPresent()) {
                    pending.set(CLOSED); // avant la photo : l'écran qui la lit ne doit plus rien confier ici
                }
                publish(solver.timeS(), simulatedS / elapsedS, result.solution(), Optional.empty());
                if (stress.destroyed().isPresent()) {
                    return; // l'éditeur retire le composant et relance la simulation
                }
                publishedNs = nowNs;
                publishedS = solver.timeS();
            }
        }

        /** Applique un changement en gardant l'état du circuit. */
        private void apply(Setup changed) {
            ExtractedCircuit old = setup.circuit();
            ExtractedCircuit circuit = changed.circuit();
            boolean parts = !old.origins().equals(circuit.origins());
            for (int i = 0; i < circuit.origins().size(); i++) {
                // Un composant inchangé garde tout son état, point de fonctionnement compris.
                if (!old.origins().get(i).equals(circuit.origins().get(i))) {
                    solver.replace(i, carried(solver.components().get(i), circuit.circuit().components().get(i),
                            solver.timeS()));
                }
            }
            boolean base = !setup.timeBase().equals(changed.timeBase());
            boolean probes = !setup.probes().equals(changed.probes());
            // La fenêtre de mesure de la charge dépend aussi de la base de temps.
            if (parts || base) {
                stress.rerate(circuit.ratings(), heatWindowS(changed.timeBase()));
            }
            setup = changed;
            if (base) {
                solver.setMaxStepS(changed.timeBase().timeStepS());
            }
            if (base || probes) {
                resetMemory();
            } else {
                resetChannels(); // un ampèremètre a pu être reconstruit
            }
        }

        private void resetChannels() {
            ExtractedCircuit circuit = setup.circuit();
            channels = new ArrayList<>();
            currents = new boolean[setup.probes().size()];
            for (GridPoint probe : setup.probes()) {
                Optional<VoltageSource> ammeter = circuit.ammeterAt(probe).map(source -> (VoltageSource) solver
                        .components().get(circuit.circuit().components().indexOf(source)));
                currents[channels.size()] = ammeter.isPresent();
                channels.add(new Channel(ammeter.orElse(null), circuit.nodeAt(probe).orElse(null)));
            }
        }

        private void resetMemory() {
            resetChannels();
            memory = new SampleBuffer(channels.size(), MEMORY_POINTS);
            point = new double[channels.size()];
            sampleOriginS = solver.timeS();
            samples = 0;
            // Le réglage d'abord : un monocoup est ainsi armé à cette date, et non à la première photo.
            acquisition.configure(trigger, solver.timeS());
            acquisition.reset(solver.timeS());
        }

        /** Un pas du solveur, sans dépasser la date du prochain point régulier. */
        private void step() {
            double intervalS = setup.timeBase().timeStepS();
            // Date calculée par un produit : les arrondis des pas ne s'accumulent pas.
            double sampleS = sampleOriginS + (samples + 1) * intervalS;
            double stepS = solver.step(sampleS - solver.timeS(), result);
            stress.record(solver.components(), result.middle(), stepS * StepResult.MIDDLE_WEIGHT);
            stress.record(solver.components(), result.solution(), stepS * StepResult.END_WEIGHT);
            boolean regular = sampleS - solver.timeS() <= SAMPLE_MARGIN * intervalS;
            if (regular) {
                samples++;
            }
            // Les points des fronts sont gardés aussi, sans laisser les pas minuscules remplir la mémoire.
            if (regular || solver.timeS() - memory.newestS() >= MIN_SPACING * intervalS) {
                for (int i = 0; i < point.length; i++) {
                    point[i] = channels.get(i).read(result.solution());
                }
                memory.add(solver.timeS(), point);
            }
        }

        private void publish(double timeS, double speed, Solution solution, Optional<ErcIssue> issue) {
            ExtractedCircuit circuit = setup.circuit();
            double[] netVolts = new double[circuit.nets().netCount()];
            Arrays.fill(netVolts, Double.NaN);
            if (solution != null) {
                for (Map.Entry<Integer, Node> entry : circuit.nodeOfNet().entrySet()) {
                    netVolts[entry.getKey()] = solution.voltage(entry.getValue());
                }
            }
            acquisition.configure(trigger, timeS);
            ScopeCapture scope = acquisition.capture(memory, currents,
                    TimeBase.DIVISIONS * setup.timeBase().divisionS());
            if (!Thread.currentThread().isInterrupted()) {
                present = new Present(setup, solver.components(), solution, timeS);
                latest = new PreviewSnapshot(setup.revision(), timeS, speed, netVolts, scope, warmParts(),
                        burn(), issue, motion());
            }
        }

        private Map<Part, Double> warmParts() {
            Map<Part, Double> warm = new HashMap<>();
            List<Part> origins = setup.circuit().origins();
            for (int i = 0; i < origins.size(); i++) {
                if (stress.heat(i) >= WARM) {
                    warm.merge(origins.get(i), stress.heat(i), Math::max);
                }
            }
            return Map.copyOf(warm);
        }

        private Map<Part, Double> motion() {
            Map<Part, Double> moving = new HashMap<>();
            List<Part> origins = setup.circuit().origins();
            for (int i = 0; i < origins.size(); i++) {
                Part part = origins.get(i);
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
                    setup.circuit().origins().get(destroyed.getAsInt()), stress.worst(destroyed.getAsInt())));
        }
    }

    /**
     * Le composant neuf, dans l'état de l'ancien : tension d'un condensateur, courant d'une bobine, armature
     * d'un relais, chaleur d'un filament, phase d'un sinus.
     */
    static Component carried(Component old, Component fresh, double timeS) {
        Component next = fresh;
        if (next instanceof EvolvingComponent evolving && old instanceof EvolvingComponent before) {
            next = evolving.withMemory(before.memory());
        }
        if (next instanceof ReactiveComponent reactive && old instanceof ReactiveComponent before) {
            next = reactive.withState(before.state());
        }
        if (next instanceof VoltageSource source && source.waveform() instanceof Waveform.Sine sine
                && old instanceof VoltageSource before && before.waveform() instanceof Waveform.Sine previous) {
            next = new VoltageSource(source.plus(), source.minus(), sine.continuing(previous, timeS));
        }
        return next;
    }

    private static double heatWindowS(TimeBase timeBase) {
        return HEAT_WINDOW_DIVISIONS * TimeBase.STEPS_PER_DIVISION * timeBase.timeStepS();
    }

    /**
     * Ce que lit une voie de l'oscilloscope.
     *
     * @param ammeter {@code null} si la sonde mesure une tension
     * @param node    {@code null} si la sonde ne touche rien
     */
    private record Channel(VoltageSource ammeter, Node node) {

        double read(Solution solution) {
            return ammeter != null ? solution.current(ammeter)
                    : node != null ? solution.voltage(node) : Double.NaN;
        }
    }
}
