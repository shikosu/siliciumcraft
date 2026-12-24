package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests du solveur transitoire (Euler implicite) : plan de validation TR-1 de
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §9, plus la bobine et les conditions initiales.
 *
 * <p>Deux types de référence sont utilisés :
 * <ul>
 *   <li>la <b>formule exacte du schéma discret</b> : en Euler implicite, un circuit RC
 *       (ou RL) a une solution connue en toute rigueur,
 *       {@code v_n = V·(1 − (1 + Δt/τ)^(-n))}. Elle vérifie l'implémentation à 1e-9 près ;</li>
 *   <li>la <b>solution continue</b> {@code V·(1 − e^(-t/τ))}, qui vérifie la physique, avec la
 *       tolérance de 1 % du plan de validation (le schéma d'ordre 1 s'en écarte un peu).</li>
 * </ul>
 */
class TransientSolverTest {

    /** Tolérance sur une formule discrète exacte : seuls les arrondis comptent. */
    private static final double REL_TOLERANCE_EXACT = 1.0e-9;

    /** Tolérance du plan de validation TR-1 (docs/04 §9) : 1 % vs solution continue. */
    private static final double REL_TOLERANCE_TR = 1.0e-2;

    private static final double SOURCE_V = 5.0;
    private static final double R_OHM = 1_000.0;
    private static final double C_F = 1.0e-6;
    private static final double L_H = 1.0;

    /** Constante de temps RC = 1 kΩ × 1 µF = 1 ms ; la constante L/R vaut aussi 1 ms. */
    private static final double TAU_S = R_OHM * C_F;

    private static final int STEPS_PER_TAU = 100;
    private static final double DT_S = TAU_S / STEPS_PER_TAU; // 10 µs
    private static final int FIVE_TAU_STEPS = 5 * STEPS_PER_TAU;

    private static void assertRelative(double expected, double actual, double relTolerance,
                                       String quantity) {
        assertEquals(expected, actual, Math.abs(expected) * relTolerance, quantity);
    }

    /** Circuit RC série alimenté par un échelon de 5 V ; condensateur initialement déchargé. */
    private record RcCircuit(Circuit circuit, Node output) {
        static RcCircuit charge() {
            Circuit circuit = new Circuit();
            Node in = circuit.addNode();
            Node out = circuit.addNode();
            circuit.add(new VoltageSource(in, Node.GROUND, SOURCE_V));
            circuit.add(new Resistor(in, out, R_OHM));
            circuit.add(new Capacitor(out, Node.GROUND, C_F));
            return new RcCircuit(circuit, out);
        }
    }

    // ---------------------------------------------------------------------
    // Charge RC
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Charge RC : suit la formule exacte d'Euler implicite à chaque pas")
    void rcChargeFollowsBackwardEulerClosedForm() {
        RcCircuit rc = RcCircuit.charge();
        TransientSolver solver = new TransientSolver(rc.circuit(), DT_S);
        double ratio = 1.0 + DT_S / TAU_S;

        for (int n = 1; n <= FIVE_TAU_STEPS; n++) {
            Solution solution = solver.step();
            double expected = SOURCE_V * (1.0 - Math.pow(ratio, -n));
            assertRelative(expected, solution.voltage(rc.output()), REL_TOLERANCE_EXACT,
                    "v_C au pas " + n);
        }
    }

    @Test
    @DisplayName("TR-1 : charge RC 1 kΩ / 1 µF, échelon 5 V, v_C(τ) = 63,2 % (à 1 %)")
    void rcChargeReaches63PercentAtTau() {
        RcCircuit rc = RcCircuit.charge();
        TransientSolver solver = new TransientSolver(rc.circuit(), DT_S);

        Solution solution = null;
        for (int n = 0; n < STEPS_PER_TAU; n++) {
            solution = solver.step();
        }

        assertEquals(TAU_S, solver.timeS(), TAU_S * 1.0e-9, "t = τ");
        double expectedV = SOURCE_V * (1.0 - Math.exp(-1.0)); // 63,2 % de 5 V = 3,1606 V
        assertRelative(expectedV, solution.voltage(rc.output()), REL_TOLERANCE_TR, "v_C(τ)");
    }

    @Test
    @DisplayName("Euler implicite est d'ordre 1 : diviser Δt par 2 divise l'erreur par ~2")
    void backwardEulerIsFirstOrder() {
        double error10 = errorAtTau(TAU_S / 10.0);
        double error20 = errorAtTau(TAU_S / 20.0);
        double error40 = errorAtTau(TAU_S / 40.0);

        assertEquals(2.0, error10 / error20, 0.1, "erreur(τ/10) / erreur(τ/20)");
        assertEquals(2.0, error20 / error40, 0.1, "erreur(τ/20) / erreur(τ/40)");
    }

    /** Écart absolu à la solution continue de la charge RC à t = τ, pour un pas donné. */
    private static double errorAtTau(double timeStepS) {
        RcCircuit rc = RcCircuit.charge();
        TransientSolver solver = new TransientSolver(rc.circuit(), timeStepS);
        int steps = (int) Math.round(TAU_S / timeStepS);
        Solution solution = null;
        for (int n = 0; n < steps; n++) {
            solution = solver.step();
        }
        return Math.abs(solution.voltage(rc.output()) - SOURCE_V * (1.0 - Math.exp(-1.0)));
    }

    // ---------------------------------------------------------------------
    // Charge RL
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Charge RL 1 kΩ / 1 H, échelon 5 V : courant i(τ) = 63,2 % de 5 mA")
    void rlChargeFollowsBackwardEulerAndReaches63PercentAtTau() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, SOURCE_V));
        circuit.add(new Resistor(in, out, R_OHM));
        circuit.add(new Inductor(out, Node.GROUND, L_H));
        TransientSolver solver = new TransientSolver(circuit, DT_S);

        final double FINAL_CURRENT_A = SOURCE_V / R_OHM; // 5 mA en régime établi
        double ratio = 1.0 + DT_S * R_OHM / L_H;          // 1 + Δt/τ, avec τ = L/R

        for (int n = 1; n <= FIVE_TAU_STEPS; n++) {
            Solution solution = solver.step();
            // Le courant de la bobine est celui de la résistance : (V_in − V_out) / R.
            double currentA = (solution.voltage(in) - solution.voltage(out)) / R_OHM;

            double expectedExactA = FINAL_CURRENT_A * (1.0 - Math.pow(ratio, -n));
            assertRelative(expectedExactA, currentA, REL_TOLERANCE_EXACT, "i_L au pas " + n);

            if (n == STEPS_PER_TAU) {
                double expectedContinuousA = FINAL_CURRENT_A * (1.0 - Math.exp(-1.0));
                assertRelative(expectedContinuousA, currentA, REL_TOLERANCE_TR, "i_L(τ)");
            }
        }
    }

    // ---------------------------------------------------------------------
    // Conditions initiales et attribution de l'état
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Deux condensateurs préchargés : chacun garde son état et sa constante de temps")
    void prechargedCapacitorsDischargeIndependently() {
        final double C1_V0 = 5.0;
        final double C2_V0 = 3.0;
        final double R1_OHM = 1_000.0;  // τ1 = 1 ms
        final double R2_OHM = 2_000.0;  // τ2 = 2 ms

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        circuit.add(new Capacitor(n1, Node.GROUND, C_F, C1_V0));
        circuit.add(new Resistor(n1, Node.GROUND, R1_OHM));
        circuit.add(new Capacitor(n2, Node.GROUND, C_F, C2_V0));
        circuit.add(new Resistor(n2, Node.GROUND, R2_OHM));
        TransientSolver solver = new TransientSolver(circuit, DT_S);

        double ratio1 = 1.0 + DT_S / (R1_OHM * C_F);
        double ratio2 = 1.0 + DT_S / (R2_OHM * C_F);

        for (int n = 1; n <= STEPS_PER_TAU; n++) {
            Solution solution = solver.step();
            assertRelative(C1_V0 * Math.pow(ratio1, -n), solution.voltage(n1),
                    REL_TOLERANCE_EXACT, "v_C1 au pas " + n);
            assertRelative(C2_V0 * Math.pow(ratio2, -n), solution.voltage(n2),
                    REL_TOLERANCE_EXACT, "v_C2 au pas " + n);
        }
    }

    // ---------------------------------------------------------------------
    // Cas d'erreur
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Régime continu pur : condensateur et bobine sont refusés explicitement")
    void dcSolveRejectsReactiveComponents() {
        Circuit withCapacitor = new Circuit();
        Node a = withCapacitor.addNode();
        withCapacitor.add(new VoltageSource(a, Node.GROUND, SOURCE_V));
        withCapacitor.add(new Capacitor(a, Node.GROUND, C_F));

        Circuit withInductor = new Circuit();
        Node b = withInductor.addNode();
        withInductor.add(new VoltageSource(b, Node.GROUND, SOURCE_V));
        withInductor.add(new Inductor(b, Node.GROUND, L_H));

        assertThrows(IllegalStateException.class, () -> MnaSolver.solveDc(withCapacitor));
        assertThrows(IllegalStateException.class, () -> MnaSolver.solveDc(withInductor));
    }

    @Test
    @DisplayName("Pas de temps invalide (0, négatif, NaN, infini) : IllegalArgumentException")
    void invalidTimeStepIsRejected() {
        Circuit circuit = RcCircuit.charge().circuit();

        assertThrows(IllegalArgumentException.class, () -> new TransientSolver(circuit, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new TransientSolver(circuit, -1.0e-6));
        assertThrows(IllegalArgumentException.class,
                () -> new TransientSolver(circuit, Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new TransientSolver(circuit, Double.POSITIVE_INFINITY));
    }

    @Test
    @DisplayName("Le circuit d'origine n'est pas modifié : deux simulations donnent le même résultat")
    void simulationDoesNotMutateTheCircuit() {
        RcCircuit rc = RcCircuit.charge();

        TransientSolver first = new TransientSolver(rc.circuit(), DT_S);
        for (int n = 0; n < 10; n++) {
            first.step();
        }
        TransientSolver second = new TransientSolver(rc.circuit(), DT_S);
        double secondFirstStepV = second.step().voltage(rc.output());

        // Au premier pas depuis 0 V : v = V·(Δt/τ)/(1 + Δt/τ), comme si la 1re simulation n'avait pas eu lieu.
        double ratio = 1.0 + DT_S / TAU_S;
        assertRelative(SOURCE_V * (1.0 - 1.0 / ratio), secondFirstStepV, REL_TOLERANCE_EXACT,
                "v_C au 1er pas de la 2e simulation");
    }

    /*
     * RC : 1 kΩ, 1 µF, 5 V. Euler implicite, pas à pas : V ← (V + 5·Δt/τ) / (1 + Δt/τ).
     *   Δt = 0,1 ms puis 0,5 ms : V1 = 0,5/1,1 = 0,45455 V ; V2 = (V1 + 2,5)/1,5 = 1,96970 V.
     */
    @Test
    @DisplayName("Changer Δt en cours de route : temps et tension conformes au calcul à la main")
    void timeStepCanChange() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0));
        circuit.add(new Resistor(in, out, 1_000.0));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6));
        TransientSolver solver = new TransientSolver(circuit, 1.0e-4);

        assertEquals(0.5 / 1.1, solver.step().voltage(out), 1.0e-9);
        solver.setTimeStepS(5.0e-4);
        assertEquals((0.5 / 1.1 + 2.5) / 1.5, solver.step().voltage(out), 1.0e-9);
        assertEquals(6.0e-4, solver.timeS(), 1.0e-15);
    }
}
