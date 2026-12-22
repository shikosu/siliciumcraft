package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests de la diode et de la boucle de Newton-Raphson : plan de validation NL-1 de
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §9, plus les cas limites du solveur.
 */
class DiodeTest {

    /** Tolérance du plan de validation NL-1 (docs/04 §9) : 1 % vs LTspice. */
    private static final double REL_TOLERANCE_LTSPICE = 1.0e-2;

    /** Tolérance sur la loi de Shockley elle-même, une fois Newton convergé. */
    private static final double REL_TOLERANCE_SHOCKLEY = 1.0e-6;

    /** Tolérance du transitoire vs solution continue (Euler implicite, ordre 1). */
    private static final double REL_TOLERANCE_TR = 1.0e-2;

    /** Diode 1N4148 : I_S et n du modèle « standard.dio » livré avec LTspice 26.1.1. */
    private static final double IS_1N4148_A = 2.52e-9;
    private static final double N_1N4148 = 1.752;

    private static final double SLOPE_V = N_1N4148 * Junction.THERMAL_VOLTAGE_V;

    private static void assertRelative(double expected, double actual, double relTolerance,
                                       String quantity) {
        assertEquals(expected, actual, Math.abs(expected) * relTolerance, quantity);
    }

    /** Courant attendu : loi de Shockley, plus la fuite G_min de 1 nS (décision D16). */
    private static double shockleyA(double junctionV) {
        return IS_1N4148_A * Math.expm1(junctionV / SLOPE_V) + 1.0e-9 * junctionV;
    }

    /** Source, résistance et diode en série ; la cathode est à la masse. */
    private record SeriesDiode(Circuit circuit, VoltageSource source, Node anode) {
        static SeriesDiode of(double sourceV, double seriesOhm) {
            Circuit circuit = new Circuit();
            Node in = circuit.addNode();
            Node anode = circuit.addNode();
            VoltageSource source = circuit.add(new VoltageSource(in, Node.GROUND, sourceV));
            circuit.add(new Resistor(in, anode, seriesOhm));
            circuit.add(new Diode(anode, Node.GROUND, IS_1N4148_A, N_1N4148));
            return new SeriesDiode(circuit, source, anode);
        }
    }

    // ---------------------------------------------------------------------
    // Régime continu
    // ---------------------------------------------------------------------

    /*
     * Référence : src/test/resources/ltspice/nl1-diode-1n4148.asc, LTspice 26.1.1, « .op ».
     *     V(d)  = 0,6532294 V
     *     I(D1) = 4,346771 mA
     *
     * Notre diode n'a pas la résistance série du modèle LTspice (Rs = 0,568 Ω). L'écart
     * attendu est donc Rs × I_D = 0,568 × 4,35 mA ≈ 2,5 mV, soit 0,4 % de V_D.
     */
    @Test
    @DisplayName("NL-1 : 5 V, 1 kΩ, 1N4148, comparé à LTspice (à 1 %)")
    void forwardBiasMatchesLtspice() {
        final double LTSPICE_VD_V = 0.6532294;
        final double LTSPICE_ID_A = 4.346771e-3;

        SeriesDiode series = SeriesDiode.of(5.0, 1_000.0);
        Solution solution = MnaSolver.solveDc(series.circuit());

        assertRelative(LTSPICE_VD_V, solution.voltage(series.anode()), REL_TOLERANCE_LTSPICE, "V_D");
        assertRelative(LTSPICE_ID_A, -solution.current(series.source()), REL_TOLERANCE_LTSPICE, "I_D");
    }

    @Test
    @DisplayName("Diode en inverse : elle ne laisse passer que quelques nanoampères")
    void reverseBiasOnlyLeaksNanoamps() {
        SeriesDiode series = SeriesDiode.of(-5.0, 1_000.0);
        Solution solution = MnaSolver.solveDc(series.circuit());

        assertRelative(-5.0, solution.voltage(series.anode()), 1.0e-5, "V_D ≈ -5 V");
        // Fuite = I_S + G_min × 5 V = 2,52 nA + 5 nA = 7,52 nA.
        assertRelative(-7.52e-9, -solution.current(series.source()), 1.0e-4, "I_D");
    }

    @Test
    @DisplayName("Deux diodes en série bloquées : le nœud du milieu n'est pas flottant (G_min)")
    void blockedSeriesDiodesShareTheVoltage() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node middle = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, -5.0));
        circuit.add(new Diode(in, middle, IS_1N4148_A, N_1N4148));
        circuit.add(new Diode(middle, Node.GROUND, IS_1N4148_A, N_1N4148));

        // Deux diodes identiques : par symétrie, chacune prend la moitié de la tension.
        assertRelative(-2.5, MnaSolver.solveDc(circuit).voltage(middle), 1.0e-6, "V(milieu)");
    }

    @Test
    @DisplayName("230 V, 10 Ω : la limitation de jonction évite exp() → ∞")
    void highVoltageNeedsJunctionLimiting() {
        // Sans limitation, la 1re itération demanderait exp(230 V / 45 mV) = exp(5079) = Infinity.
        SeriesDiode series = SeriesDiode.of(230.0, 10.0);
        Solution solution = MnaSolver.solveDc(series.circuit());

        double junctionV = solution.voltage(series.anode());
        assertRelative((230.0 - junctionV) / 10.0, shockleyA(junctionV), REL_TOLERANCE_SHOCKLEY,
                "courant de la résistance = courant de Shockley");
    }

    @Test
    @DisplayName("Diode aux bornes d'une source idéale de 0,7 V : le courant suit Shockley")
    void idealSourceAcrossDiodeDoesNotConvergeTooEarly() {
        // Piège : la source impose 0,7 V dès la 1re itération. Un critère qui ne regarderait que
        // la variation des tensions de nœuds s'arrêterait aussitôt, avec un courant faux.
        Circuit circuit = new Circuit();
        Node anode = circuit.addNode();
        VoltageSource source = circuit.add(new VoltageSource(anode, Node.GROUND, 0.7));
        circuit.add(new Diode(anode, Node.GROUND, IS_1N4148_A, N_1N4148));

        Solution solution = MnaSolver.solveDc(circuit);

        assertRelative(shockleyA(0.7), -solution.current(source), REL_TOLERANCE_SHOCKLEY, "I_D");
    }

    // ---------------------------------------------------------------------
    // Régime transitoire
    // ---------------------------------------------------------------------

    /*
     * Condensateur préchargé à V0 qui se vide dans la diode : C·dv/dt = -I_S·(exp(v/nV_T) - 1).
     * Avec u = v / nV_T et k = I_S / (C·nV_T) :  du/dt = -k·(e^u - 1).
     * Or d/dt ln(1 - e^-u) = u' / (e^u - 1) = -k, d'où la solution exacte :
     *     1 - e^-u(t) = (1 - e^-u0)·e^-kt
     */
    @Test
    @DisplayName("Transitoire : décharge d'un condensateur dans la diode, comparée à la solution exacte (à 1 %)")
    void capacitorDischargesThroughDiode() {
        final double C_F = 1.0e-6;
        final double V0_V = 0.6;
        final double DT_S = 1.0e-6;
        final int STEPS = 1_000;

        Circuit circuit = new Circuit();
        Node top = circuit.addNode();
        circuit.add(new Capacitor(top, Node.GROUND, C_F, V0_V));
        circuit.add(new Diode(top, Node.GROUND, IS_1N4148_A, N_1N4148));
        TransientSolver solver = new TransientSolver(circuit, DT_S);

        double decayPerS = IS_1N4148_A / (C_F * SLOPE_V);
        double start = -Math.expm1(-V0_V / SLOPE_V); // 1 - e^-u0
        for (int n = 1; n <= STEPS; n++) {
            double actualV = solver.step().voltage(top);
            double expectedV = -SLOPE_V * Math.log1p(-start * Math.exp(-decayPerS * n * DT_S));
            assertRelative(expectedV, actualV, REL_TOLERANCE_TR, "v_C au pas " + n);
        }
    }

    // ---------------------------------------------------------------------
    // Cas d'erreur
    // ---------------------------------------------------------------------

    /*
     * Diode volontairement irréaliste : I_S = 1e-300 A place son coude vers 31 V. La limitation
     * n'accorde que ~0,45 V par itération, donc 50 itérations de Newton ne suffisent pas. La mise
     * sous tension progressive (décision D28) y arrive en plusieurs étapes.
     */
    private static Circuit unreachableKnee() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node anode = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 1_000.0));
        circuit.add(new Resistor(in, anode, 1_000.0));
        circuit.add(new Diode(anode, Node.GROUND, 1.0e-300, N_1N4148));
        return circuit;
    }

    @Test
    @DisplayName("Newton plafonné : NonConvergenceException au lieu d'une boucle sans fin")
    void iterationCapRaisesExplicitError() {
        Circuit circuit = unreachableKnee();

        assertThrows(NonConvergenceException.class, () -> MnaSolver.solve(circuit.nodeCount(),
                new ArrayList<>(circuit.components()), circuit.voltageSources(),
                MnaSolver.DC_TIME_STEP_S, 0.0));
    }

    @Test
    @DisplayName("Mise sous tension progressive : elle trouve le point que Newton seul rate")
    void powerUpReachesFarKnee() {
        double anodeV = MnaSolver.solveDc(unreachableKnee()).voltage(new Node(2));

        // Bilan des courants : ce qui traverse la résistance traverse la diode.
        double resistorA = (1_000.0 - anodeV) / 1_000.0;
        double diodeA = 1.0e-300 * Math.exp(anodeV / SLOPE_V) + 1.0e-9 * anodeV;
        assertRelative(resistorA, diodeA, 1.0e-4, "courant");
    }

    @Test
    @DisplayName("Paramètres invalides : IllegalArgumentException")
    void invalidParametersAreRejected() {
        Node anode = new Node(1);

        assertThrows(IllegalArgumentException.class,
                () -> new Diode(anode, Node.GROUND, 0.0, N_1N4148));
        assertThrows(IllegalArgumentException.class,
                () -> new Diode(anode, Node.GROUND, Double.NaN, N_1N4148));
        assertThrows(IllegalArgumentException.class,
                () -> new Diode(anode, Node.GROUND, IS_1N4148_A, -1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new Diode(anode, Node.GROUND, IS_1N4148_A, N_1N4148, Double.NaN));
    }
}
