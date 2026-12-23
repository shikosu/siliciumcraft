package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Armature d'un relais dans {@link AdaptiveSolver} : références LTspice {@code tr4-relay-coil.asc} et
 * {@code tr5-relay-buzzer.asc}, puis cas limites.
 */
class RelayDynamicsTest {

    private static final double TICK_S = 0.05;
    private static final double COIL_V = 12.0;
    /** Durée du vol complet de l'armature. */
    private static final double FLIGHT_S = 0.9e-3;
    private static final double SWITCH_ON_OHM = 0.1;
    private static final double SWITCH_OFF_OHM = 1.0e9;

    /** Montage sous simulation, avec ses relais. */
    private static final class Bench {
        final Circuit circuit = new Circuit();
        final AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        AdaptiveSolver solver;

        AdaptiveSolver start() {
            return start(TICK_S);
        }

        AdaptiveSolver start(double maxStepS) {
            solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), maxStepS);
            return solver;
        }

        int index(Component component) {
            return circuit.components().indexOf(component);
        }

        Relay relay(int index) {
            return (Relay) solver.components().get(index);
        }

        double step(double limitS) {
            return solver.step(limitS, result);
        }

        void runTo(double timeS) {
            while (timeS - solver.timeS() > 1.0e-12) {
                step(timeS - solver.timeS());
            }
        }
    }

    /**
     * Alimentation 12 V, interrupteur, bobine seule (sans diode de roue libre) ; 5 V sur le commun et
     * 1 kΩ sur chaque contact.
     */
    private static final class Switched {
        final Bench bench = new Bench();
        final Node coil;
        final Node nc;
        final Node no;
        final Resistor closed;
        final int switchIndex;
        final int relayIndex;

        Switched(double supplyV) {
            Circuit circuit = bench.circuit;
            Node supply = circuit.addNode();
            coil = circuit.addNode();
            Node common = circuit.addNode();
            nc = circuit.addNode();
            no = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, supplyV));
            closed = circuit.add(new Resistor(supply, coil, SWITCH_ON_OHM));
            Relay relay = circuit.add(new Relay(coil, Node.GROUND, common, nc, no, COIL_V));
            circuit.add(new VoltageSource(common, Node.GROUND, 5.0));
            circuit.add(new Resistor(nc, Node.GROUND, 1.0e3));
            circuit.add(new Resistor(no, Node.GROUND, 1.0e3));
            switchIndex = bench.index(closed);
            relayIndex = bench.index(relay);
        }

        void open() {
            bench.solver.replace(switchIndex, new Resistor(closed.a(), closed.b(), SWITCH_OFF_OHM));
        }

        Relay relay() {
            return bench.relay(relayIndex);
        }

        /** @return l'instant où la position atteint un état de ce contact, à partir de maintenant */
        double timeOf(Relay.Contact contact, double untilS) {
            while (bench.solver.timeS() < untilS) {
                bench.step(untilS - bench.solver.timeS());
                if (Relay.contactAt(relay().position(), relay().pulled()) == contact) {
                    return bench.solver.timeS();
                }
            }
            throw new AssertionError("Contact jamais atteint : " + contact);
        }
    }

    @Test
    @DisplayName("LTspice tr4 : courant de bobine, fermeture, surtension sans diode, relâchement (à 1 %)")
    void coilMatchesLtspice() {
        Switched relay = new Switched(COIL_V);
        relay.bench.start();
        double[][] currents = {{0.5e-3, 0.00293265658}, {2.0e-3, 0.00820990907}};
        relay.bench.runTo(currents[0][0]);
        assertEquals(currents[0][1], relay.relay().currentA(), currents[0][1] * 0.01);
        relay.bench.runTo(currents[1][0]);
        assertEquals(currents[1][1], relay.relay().currentA(), currents[1][1] * 0.01);
        assertEquals(2.48429843e-3, relay.timeOf(Relay.Contact.NO, 5.0e-3), 2.484e-3 * 0.01);
        relay.bench.runTo(5.0e-3);
        assertEquals(0.01163663389, relay.relay().currentA(), 0.01163663389 * 0.01);
        relay.bench.runTo(9.9e-3);
        assertEquals(0.01243597328, relay.relay().currentA(), 0.01243597328 * 0.01);
        relay.bench.runTo(10.0e-3);

        relay.open();
        double peakV = 0.0;
        while (relay.bench.solver.timeS() < 10.1e-3 - 1.0e-12) {
            relay.bench.step(10.1e-3 - relay.bench.solver.timeS());
            peakV = Math.min(peakV, Math.min(relay.bench.result.middle().voltage(relay.coil),
                    relay.bench.result.solution().voltage(relay.coil)));
        }
        // La pointe (119,4 V sous LTspice) tombe avant le premier calcul, fait quelques µs plus tard.
        assertEquals(-119.41, peakV, 119.41 * 0.05);
        assertEquals(-66.3145813, relay.bench.result.solution().voltage(relay.coil), 66.3 * 0.01);
        assertEquals(0.00690785485, relay.relay().currentA(), 0.0069 * 0.01);
        relay.bench.runTo(10.3e-3);
        assertEquals(0.00213017410, relay.relay().currentA(), 0.0125 * 0.01);
        assertEquals(10.878604742e-3 - 10.0e-3, relay.timeOf(Relay.Contact.NC, 14.0e-3) - 10.0e-3,
                0.879e-3 * 0.01);
    }

    /** Ronfleur : la bobine est alimentée par son propre contact NC. */
    private static Bench buzzer(double capacitorF) {
        Bench bench = new Bench();
        Circuit circuit = bench.circuit;
        Node supply = circuit.addNode();
        Node coil = circuit.addNode();
        Node unused = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, COIL_V));
        circuit.add(new Relay(coil, Node.GROUND, supply, coil, unused, COIL_V));
        circuit.add(new Resistor(coil, Node.GROUND, 1.0e9));
        circuit.add(new Resistor(unused, Node.GROUND, 1.0e9));
        if (capacitorF > 0.0) {
            circuit.add(new Capacitor(coil, Node.GROUND, capacitorF, 0.0, 10.0));
        }
        return bench;
    }

    /** @return les instants des {@code count} premiers collages */
    private static List<Double> pulls(Bench bench, int count) {
        List<Double> instants = new ArrayList<>();
        boolean pulled = false;
        for (int step = 0; instants.size() < count; step++) {
            assertTrue(step < 200_000, "le relais ne bat plus");
            bench.step(TICK_S);
            assertTrue(bench.solver.lastChange() > 1.0e-6, "un vibreur ne dort jamais");
            boolean now = bench.relay(1).pulled();
            if (now && !pulled) {
                // Le collage a eu lieu en cours de pas : la position dit depuis combien de temps.
                instants.add(bench.solver.timeS() - bench.relay(1).position() * FLIGHT_S);
            }
            pulled = now;
        }
        return instants;
    }

    @Test
    @DisplayName("LTspice tr5 : période du ronfleur à contact rebondissant (à 1 %)")
    void buzzerMatchesLtspice() {
        Bench bench = buzzer(0.0);
        bench.start();
        List<Double> instants = pulls(bench, 15);
        assertEquals(1.80952272e-3, instants.getFirst(), 1.81e-3 * 0.01);
        assertEquals(2.35214361e-3, (instants.get(14) - instants.get(4)) / 10.0, 2.352e-3 * 0.01);

        double lowA = Double.POSITIVE_INFINITY;
        double highA = 0.0;
        double end = bench.solver.timeS() + 3 * 2.352e-3;
        while (bench.solver.timeS() < end) {
            bench.step(TICK_S);
            lowA = Math.min(lowA, bench.relay(1).currentA());
            highA = Math.max(highA, bench.relay(1).currentA());
        }
        assertEquals(0.00828828, highA, 0.00828828 * 0.01);
        assertEquals(0.00079516, lowA, 0.00828828 * 0.01);
    }

    @Test
    @DisplayName("Oscillateur retardé par un condensateur : période régulière et plus longue")
    void slowOscillator() {
        Bench bench = buzzer(100.0e-6);
        bench.start();
        List<Double> instants = pulls(bench, 8);
        double periodS = instants.get(6) - instants.get(5);
        assertTrue(periodS > 5.0e-3, "période " + periodS);
        assertEquals(periodS, instants.get(7) - instants.get(6), periodS * 0.01);
    }

    @Test
    @DisplayName("Au repos, collé ou relâché : 1 pas, 2 résolutions par tick, et plus rien ne change")
    void sleepsAtRest() {
        Switched relay = new Switched(COIL_V);
        relay.bench.start();
        relay.bench.runTo(TICK_S);
        assertEquals(Relay.Contact.NO, relay.relay().contact());
        assertQuiet(relay.bench);
        relay.open();
        relay.bench.runTo(relay.bench.solver.timeS() + TICK_S);
        assertEquals(Relay.Contact.NC, relay.relay().contact());
        assertEquals(0.0, relay.relay().position());
        assertQuiet(relay.bench);
    }

    private static void assertQuiet(Bench bench) {
        bench.runTo(bench.solver.timeS() + TICK_S);
        long before = bench.result.attempts();
        assertEquals(TICK_S, bench.step(TICK_S), 1.0e-12);
        assertEquals(2, bench.result.attempts() - before);
        assertTrue(bench.solver.lastChange() < 1.0e-6, "change " + bench.solver.lastChange());
    }

    @Test
    @DisplayName("Alimentation coupée pendant le vol : NO ne se ferme pas, l'armature revient")
    void cutInFlight() {
        Switched relay = new Switched(COIL_V);
        relay.bench.start();
        relay.bench.runTo(2.2e-3);
        assertTrue(relay.relay().position() > 0.3 && relay.relay().position() < 0.7);
        assertEquals(Relay.Contact.NONE, relay.relay().contact());
        assertEquals(Double.POSITIVE_INFINITY, relay.bench.solver.lastChange());
        relay.open();
        while (relay.bench.solver.timeS() < 10.0e-3) {
            relay.bench.step(10.0e-3 - relay.bench.solver.timeS());
            assertFalse(relay.relay().contact() == Relay.Contact.NO);
        }
        assertEquals(0.0, relay.relay().position());
        assertEquals(Relay.Contact.NC, relay.relay().contact());
    }

    @Test
    @DisplayName("Autour du seuil de 62 % : en dessous rien, au-dessus il colle, au seuil pas de boucle")
    void atThreshold() {
        for (double ratio : new double[] {0.615, 0.62, 0.625}) {
            Switched relay = new Switched(COIL_V * ratio * (1.0 + SWITCH_ON_OHM / 960.0));
            relay.bench.start();
            for (int tick = 0; tick < 4; tick++) {
                relay.bench.runTo((tick + 1) * TICK_S);
            }
            assertTrue(relay.bench.result.attempts() < 1_000, ratio + " : " + relay.bench.result.attempts());
            if (ratio < 0.62) {
                assertEquals(0.0, relay.relay().position());
            } else if (ratio > 0.62) {
                assertEquals(1.0, relay.relay().position());
            }
            assertQuiet(relay.bench);
        }
    }

    @Test
    @DisplayName("Pas maximal de 10 s : aucun contact n'est sauté, la fermeture reste à 2,5 ms")
    void hugeTimeStep() {
        Switched relay = new Switched(COIL_V);
        relay.bench.start(10.0);
        List<Relay.Contact> seen = new ArrayList<>(List.of(Relay.Contact.NC));
        double closedS = Double.NaN;
        while (relay.bench.solver.timeS() < 100.0) {
            relay.bench.step(100.0 - relay.bench.solver.timeS());
            Relay.Contact contact = Relay.contactAt(relay.relay().position(), relay.relay().pulled());
            if (contact != seen.getLast()) {
                seen.add(contact);
            }
            if (contact == Relay.Contact.NO && Double.isNaN(closedS)) {
                closedS = relay.bench.solver.timeS();
            }
        }
        // NC s'ouvre, NO se ferme, rebondit, puis se ferme pour de bon.
        assertEquals(List.of(Relay.Contact.NC, Relay.Contact.NONE, Relay.Contact.NO, Relay.Contact.NONE,
                Relay.Contact.NO), seen);
        assertEquals(2.484e-3, closedS, 2.484e-3 * 0.02);
        assertTrue(relay.bench.result.attempts() < 600, relay.bench.result.attempts() + " résolutions");
    }

    /** Deux relais : chaque bobine passe par le contact NC de l'autre. */
    private static final class Latch {
        final Bench bench = new Bench();
        final Resistor[] switches = new Resistor[2];
        final int[] relays = new int[2];

        Latch() {
            Circuit circuit = bench.circuit;
            Node supply = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, COIL_V));
            Node[] input = {circuit.addNode(), circuit.addNode()};
            Node[] coil = {circuit.addNode(), circuit.addNode()};
            for (int i = 0; i < 2; i++) {
                switches[i] = circuit.add(new Resistor(supply, input[i], SWITCH_OFF_OHM));
            }
            for (int i = 0; i < 2; i++) {
                // Le relais i ouvre l'arrivée de l'autre bobine.
                Node open = circuit.addNode();
                Relay relay = circuit.add(new Relay(coil[i], Node.GROUND, input[1 - i], coil[1 - i], open,
                        COIL_V));
                circuit.add(new Resistor(open, Node.GROUND, 1.0e9));
                circuit.add(new Resistor(coil[i], Node.GROUND, 1.0e9));
                relays[i] = bench.index(relay);
            }
            bench.start();
        }

        void press(int side) {
            bench.solver.replace(bench.index(switches[side]),
                    new Resistor(switches[side].a(), switches[side].b(), SWITCH_ON_OHM));
        }
    }

    @Test
    @DisplayName("Bascule à deux relais : le premier alimenté garde la place, puis le circuit dort")
    void twoRelayLatch() {
        Latch latch = new Latch();
        latch.press(0);
        latch.bench.runTo(TICK_S);
        latch.press(1);
        latch.bench.runTo(2 * TICK_S);
        assertTrue(latch.bench.relay(latch.relays[0]).pulled());
        assertFalse(latch.bench.relay(latch.relays[1]).pulled());
        assertQuiet(latch.bench);
    }

    @Test
    @DisplayName("Les deux alimentés ensemble : course sans fin, calculée pas à pas, jamais endormie")
    void twoRelayRace() {
        Latch latch = new Latch();
        latch.press(0);
        latch.press(1);
        for (int tick = 0; tick < 4; tick++) {
            latch.bench.runTo((tick + 1) * TICK_S);
            assertTrue(latch.bench.solver.lastChange() > 1.0e-6);
        }
        assertTrue(latch.bench.result.attempts() < 40_000, latch.bench.result.attempts() + " résolutions");
    }

    @Test
    @DisplayName("Reprise en plein vol (état et mémoire seuls) : même suite que sans interruption")
    void resumesInFlight() {
        Switched relay = new Switched(COIL_V);
        relay.bench.start();
        relay.bench.runTo(2.2e-3);

        List<Component> saved = new ArrayList<>(relay.bench.circuit.components());
        Relay running = relay.relay();
        saved.set(relay.relayIndex, ((Relay) saved.get(relay.relayIndex)).withState(running.currentA())
                .withMemory(running.memory()));
        Switched reloaded = new Switched(COIL_V);
        reloaded.bench.solver = new AdaptiveSolver(reloaded.bench.circuit.nodeCount(), saved, TICK_S);

        for (int i = 1; i <= 20; i++) {
            double atS = i * 0.1e-3;
            relay.bench.runTo(2.2e-3 + atS);
            reloaded.bench.runTo(atS);
            assertEquals(relay.relay().position(), reloaded.relay().position(), 0.01, "à " + atS);
            assertEquals(relay.relay().currentA(), reloaded.relay().currentA(), 1.0e-4, "à " + atS);
            assertEquals(relay.relay().contact(), reloaded.relay().contact(), "à " + atS);
        }
        assertEquals(1.0, reloaded.relay().position());
    }

    @Test
    @DisplayName("Composant à état thermique lent, sans évènement : la tension de filament lui parvient")
    void heaterVoltageReachesTheTubes() {
        Circuit circuit = new Circuit();
        Node anode = circuit.addNode();
        circuit.add(new VoltageSource(anode, Node.GROUND, 10.0));
        circuit.add(new VacuumDiode(anode, Node.GROUND, 1.0));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        solver.setHeaterVoltage(3.0);
        assertEquals(3.0, ((VacuumDiode) solver.components().get(1)).heaterV());
    }
}
