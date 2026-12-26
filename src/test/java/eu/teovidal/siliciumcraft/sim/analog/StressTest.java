package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Ratings.Quantity;

/** Tests des contraintes (P, I, U) de chaque composant, et de l'échauffement qui le fait griller. */
class StressTest {

    @Test
    @DisplayName("Limites changées en route : la chaleur reste, la charge mesurée est oubliée")
    void rerateKeepsHeat() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0));
        circuit.add(new Resistor(in, Node.GROUND, 25.0)); // 1 W
        List<Ratings> limits = List.of(Ratings.NONE, new Ratings(0.25, Double.POSITIVE_INFINITY, 250.0,
                Double.POSITIVE_INFINITY, 14.0));
        StressMonitor monitor = new StressMonitor(limits, 0.5);
        Solution solution = MnaSolver.solveDc(circuit);
        monitor.record(circuit.components(), solution, 0.5);
        monitor.record(circuit.components(), solution, 0.5);
        double heat = monitor.heat(1);
        assertTrue(heat > 0.2, "chauffe : " + heat);

        monitor.rerate(limits, 1.0e-3);
        assertEquals(heat, monitor.heat(1));
        monitor.hold(10.0); // aucune charge persistante connue : la chaleur ne fait que redescendre
        assertTrue(monitor.heat(1) < heat);
        assertThrows(IllegalArgumentException.class, () -> monitor.rerate(List.of(), 1.0));
    }

    private static final double INF = Double.POSITIVE_INFINITY;
    /** Résistance 1/4 W, τ = 14 s. */
    private static final Ratings QUARTER_WATT = new Ratings(0.25, INF, 250.0, INF, 14.0);

    /** Puissance fournie par les sources, moins celle dissipée par les composants, en watts. */
    private static double imbalanceW(Circuit circuit) {
        Solution solution = MnaSolver.solveDc(circuit);
        double sourcesW = 0.0;
        double heatW = 0.0;
        for (Component component : circuit.components()) {
            heatW += component.stress(solution).powerW();
            if (component instanceof VoltageSource source) {
                // Courant compté entrant par la borne + : une source qui fournit donne I < 0.
                sourcesW -= (solution.voltage(source.plus()) - solution.voltage(source.minus()))
                        * solution.current(source);
            }
        }
        assertTrue(sourcesW > 1.0e-4, "le montage doit consommer : " + sourcesW + " W");
        return (sourcesW - heatW) / sourcesW;
    }

    /*
     * Théorème de Tellegen : dans tout circuit, la puissance fournie égale la puissance dissipée.
     * C'est une vérification indépendante des formules de chaque modèle.
     */
    @Test
    @DisplayName("Bilan de puissance : ce que fournissent les sources est dissipé, pour chaque transistor")
    void powerIsBalanced() {
        MosfetModel nmos = new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
        MosfetModel pmos = new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);
        BjtModel npn = new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0);
        BjtModel pnp = new BjtModel(BjtModel.Polarity.PNP, 1.0e-14, 100.0, 2.0);

        for (int kind = 0; kind < 7; kind++) {
            Circuit circuit = new Circuit();
            Node vcc = circuit.addNode();
            Node control = circuit.addNode();
            Node out = circuit.addNode();
            circuit.add(new VoltageSource(vcc, Node.GROUND, 5.0));
            circuit.add(new Resistor(vcc, control, 10_000.0));
            circuit.add(new Resistor(control, Node.GROUND, 10_000.0));
            Node load = kind == 1 || kind == 3 ? Node.GROUND : vcc;
            circuit.add(new Resistor(load, out, 1_000.0));
            circuit.add(switch (kind) {
                case 0 -> new Mosfet(control, out, Node.GROUND, nmos);
                case 1 -> new Mosfet(control, out, vcc, pmos);
                case 2 -> new Bjt(control, out, Node.GROUND, npn);
                case 3 -> new Bjt(control, out, vcc, pnp);
                case 4 -> new Mosfet(control, Node.GROUND, out, nmos); // drain et source échangés
                case 5 -> new Bjt(control, Node.GROUND, out, npn);     // collecteur et émetteur échangés
                default -> new Diode(out, Node.GROUND, 2.52e-9, 1.752);
            });
            assertEquals(0.0, imbalanceW(circuit), 1.0e-4, "montage " + kind);
        }
    }

    @Test
    @DisplayName("Tensions limites : grille d'un MOSFET, inverse d'une diode, base-émetteur en inverse")
    void measuresBlockingVoltages() {
        Circuit circuit = new Circuit();
        Node high = circuit.addNode();
        circuit.add(new VoltageSource(high, Node.GROUND, 30.0));
        Solution solution = MnaSolver.solveDc(circuit);

        Stress gate = new Mosfet(high, Node.GROUND, Node.GROUND,
                new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02)).stress(solution);
        assertEquals(30.0, gate.controlV(), 1.0e-9);
        assertEquals(0.0, gate.powerW(), 1.0e-12);
        Stress diode = new Diode(Node.GROUND, high, 2.52e-9, 1.752).stress(solution);
        assertEquals(30.0, diode.voltageV(), 1.0e-9);
        Stress base = new Bjt(Node.GROUND, high, high,
                new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0)).stress(solution);
        assertEquals(30.0, base.controlV(), 1.0e-9);

        Ratings mosfet = new Ratings(0.35, 0.2, 60.0, 20.0, 5.0);
        assertTrue(mosfet.breaksDown(gate));
        assertEquals(new Ratings.Excess(Quantity.CONTROL_VOLTAGE, 30.0, 20.0), mosfet.worst(gate));
    }

    /** Fait passer un courant continu dans une résistance, et rend l'instant où elle grille. */
    private static double burnTimeS(double ohms, double maxS) {
        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        circuit.add(new VoltageSource(a, Node.GROUND, 5.0));
        circuit.add(new Resistor(a, Node.GROUND, ohms));
        StressMonitor monitor = new StressMonitor(List.of(Ratings.NONE, QUARTER_WATT), 1.0);
        TransientSolver solver = new TransientSolver(circuit, 1.0e-2);
        while (solver.timeS() < maxS) {
            monitor.record(solver.components(), solver.step(), solver.timeStepS());
            if (monitor.destroyed().isPresent()) {
                assertEquals(OptionalInt.of(1), monitor.destroyed());
                assertEquals(Quantity.POWER, monitor.worst(1).quantity());
                return solver.timeS();
            }
        }
        return INF;
    }

    /*
     * Sous une charge constante c, l'échauffement suit x(t) = c·(1 − exp(−t/τ)), comme un circuit RC.
     * Il atteint 2 à t = τ·ln(c / (c − 2)) :
     *   10 Ω sous 5 V : P = 2,5 W, c = 10, t = 14 × ln(10/8) = 3,12 s ;
     *   4 fois la puissance nominale (25 Ω) : t = 14 × ln 2 = 9,70 s.
     */
    @Test
    @DisplayName("Résistance 1/4 W : temps avant de griller conforme au calcul")
    void burnsAtTheComputedTime() {
        assertEquals(14.0 * Math.log(10.0 / 8.0), burnTimeS(10.0, 60.0), 0.02);
        assertEquals(14.0 * Math.log(2.0), burnTimeS(25.0, 60.0), 0.02);
        // Essai normalisé de surcharge : 2,5 fois la tension nominale, donc 6,25 fois la puissance, 5 s.
        assertEquals(INF, burnTimeS(16.0, 5.0));
        // À 1,5 fois sa limite, elle chauffe sans jamais griller.
        assertEquals(INF, burnTimeS(100.0 / 1.5, 200.0));
    }

    @Test
    @DisplayName("Un composant retiré ne grille pas une seconde fois")
    void disconnectedPartStaysCold() {
        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        circuit.add(new Resistor(a, Node.GROUND, 1.0));
        StressMonitor monitor = new StressMonitor(List.of(QUARTER_WATT), 1.0e-3);
        for (int step = 0; step < 5; step++) { // 2,5 ms : deux fenêtres pleines, une entamée
            monitor.record(circuit.components(), solutionAt(5.0), 0.5e-3);
        }
        monitor.hold(10.0);
        assertTrue(monitor.destroyed().isPresent());
        monitor.disconnect(0);
        for (int step = 0; step < 100; step++) {
            monitor.record(circuit.components(), solutionAt(5.0), 0.5e-3);
            monitor.hold(10.0);
        }
        assertFalse(monitor.destroyed().isPresent());
    }

    @Test
    @DisplayName("Aperçu au ralenti : une surcharge durable chauffe en temps réel, une pointe unique non")
    void holdsOnlyPersistentLoads() {
        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        circuit.add(new Resistor(a, Node.GROUND, 1.0));
        Solution overload = solutionAt(5.0); // 25 W, soit 100 fois la limite
        Solution rest = solutionAt(0.0);

        StressMonitor steady = new StressMonitor(List.of(QUARTER_WATT), 1.0e-3);
        StressMonitor spike = new StressMonitor(List.of(QUARTER_WATT), 1.0e-3);
        for (int window = 0; window < 4; window++) {
            steady.record(circuit.components(), overload, 1.0e-3);
            spike.record(circuit.components(), window == 0 ? overload : rest, 1.0e-3);
            steady.hold(0.05);
            spike.hold(0.05);
        }
        // Continue : 3 prolongations de 50 ms sous une charge de 100, x ≈ 100 × 0,15 / 14 = 1,07.
        assertEquals(1.07, steady.heat(0), 0.03);
        assertFalse(steady.destroyed().isPresent());
        steady.hold(0.2);
        assertTrue(steady.destroyed().isPresent());
        // Pointe : 1 ms seulement, x ≈ 100 × 0,001 / 14 = 0,007.
        assertEquals(0.007, spike.heat(0), 0.001);
    }

    /*
     * Créneau deux fois plus lent que la première fenêtre : une fenêtre sur deux serait vide, et la
     * charge persistante nulle. Charge moyenne 4,5 : claquage à 14 × ln(4,5 / 2,5) = 8,2 s, plus le
     * temps des premières fenêtres.
     */
    @Test
    @DisplayName("Aperçu au ralenti : un créneau plus lent que la fenêtre de mesure fait bien griller")
    void slowSquareWaveStillBurns() {
        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        circuit.add(new Resistor(a, Node.GROUND, 100.0));
        Solution high = solutionAt(15.0); // 2,25 W, soit 9 fois la limite
        Solution low = solutionAt(0.0);
        StressMonitor monitor = new StressMonitor(List.of(QUARTER_WATT), 5.0e-3);

        // 1 ms simulée toutes les 100 ms : ralenti ×1/100, période du créneau 10 ms.
        int ms = 0;
        while (monitor.destroyed().isEmpty() && ms < 300) {
            monitor.record(circuit.components(), ms++ / 5 % 2 == 0 ? low : high, 1.0e-3);
            monitor.hold(0.099);
        }
        assertEquals(10.0, ms * 0.1, 3.0, "secondes réelles avant de griller");
    }

    private static Solution solutionAt(double volts) {
        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        circuit.add(new VoltageSource(a, Node.GROUND, volts));
        return MnaSolver.solveDc(circuit);
    }
}
