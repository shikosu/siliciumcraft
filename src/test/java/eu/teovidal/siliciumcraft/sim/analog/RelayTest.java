package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Relais immobile : bobine, contacts et état sauvegardé. */
class RelayTest {

    private static Relay idle(double coilV) {
        return new Relay(new Node(1), Node.GROUND, new Node(2), new Node(3), new Node(4), coilV);
    }

    @Test
    @DisplayName("Valeurs tirées de U_n : 960 Ω et 1,632 H sous 12 V")
    void valuesFollowTheNominalVoltage() {
        assertEquals(960.0, idle(12.0).coilOhm(), 1.0e-9);
        assertEquals(1.632, idle(12.0).coilH(), 1.0e-9);
        assertEquals(9_600.0, idle(12.0).lossOhm(), 1.0e-9);
        assertThrows(IllegalArgumentException.class, () -> idle(2.0));
        assertThrows(IllegalArgumentException.class, () -> idle(Double.NaN));
    }

    @Test
    @DisplayName("Bobine : montée du courant de constante de temps L/(r ∥ Rp), 0,15 W établis ; NC fermé")
    void coilAndContacts() {
        Circuit circuit = new Circuit();
        Node coil = circuit.addNode();
        Node common = circuit.addNode();
        Node nc = circuit.addNode();
        Node no = circuit.addNode();
        circuit.add(new VoltageSource(coil, Node.GROUND, 12.0));
        circuit.add(new Relay(coil, Node.GROUND, common, nc, no, 12.0));
        circuit.add(new VoltageSource(common, Node.GROUND, 5.0));
        circuit.add(new Resistor(nc, Node.GROUND, 1.0e3));
        circuit.add(new Resistor(no, Node.GROUND, 1.0e3));
        Relay start = (Relay) circuit.components().get(1);
        double tauS = start.coilH() * (start.coilOhm() + start.lossOhm()) / (start.coilOhm() * start.lossOhm());
        TransientSolver solver = new TransientSolver(circuit, tauS / 2_000);
        Solution solution = null;
        for (int step = 0; step < 2_000; step++) {
            solution = solver.step();
        }
        double finalA = 12.0 / start.coilOhm();
        Relay after = (Relay) solver.components().get(1);
        assertEquals(finalA * (1.0 - Math.exp(-1.0)), after.state(), finalA * 1.0e-3);
        assertEquals(5.0, solution.voltage(nc), 1.0e-2);
        assertEquals(0.0, solution.voltage(no), 1.0e-2);

        for (int step = 0; step < 20_000; step++) {
            solution = solver.step();
        }
        Stress stress = solver.components().get(1).stress(solution);
        assertEquals(0.15, stress.powerW(), 1.0e-3);
        assertEquals(5.0e-3, stress.currentA(), 1.0e-5);
        assertEquals(12.0, stress.voltageV(), 1.0e-9);
    }

    @Test
    @DisplayName("Contacts selon la position et le sens, avec un rebond à l'arrivée")
    void contacts() {
        double[] positions = {0.0, 0.10, 0.24, 0.5, 0.76, 0.85, 0.94, 1.0};
        Relay.Contact[] rising = {Relay.Contact.NC, Relay.Contact.NC, Relay.Contact.NC, Relay.Contact.NONE,
                Relay.Contact.NO, Relay.Contact.NONE, Relay.Contact.NO, Relay.Contact.NO};
        Relay.Contact[] falling = {Relay.Contact.NC, Relay.Contact.NONE, Relay.Contact.NC, Relay.Contact.NONE,
                Relay.Contact.NO, Relay.Contact.NO, Relay.Contact.NO, Relay.Contact.NO};
        for (int i = 0; i < positions.length; i++) {
            assertEquals(rising[i], Relay.contactAt(positions[i], true), "montée " + positions[i]);
            assertEquals(falling[i], Relay.contactAt(positions[i], false), "descente " + positions[i]);
        }
    }

    @Test
    @DisplayName("État : {position, attiré} relu avec le contact qui va avec")
    void memory() {
        assertEquals(List.of(0.0, 0.0), idle(12.0).memory());
        Relay closed = idle(12.0).withMemory(List.of(1.0, 1.0));
        assertEquals(Relay.Contact.NO, closed.contact());
        assertEquals(List.of(1.0, 1.0), closed.memory());
        assertThrows(IllegalArgumentException.class, () -> idle(12.0).withMemory(List.of(2.0, 1.0)));
        assertThrows(IllegalArgumentException.class, () -> idle(12.0).withMemory(List.of(1.0, 0.5)));
        assertThrows(IllegalArgumentException.class, () -> idle(12.0).withMemory(List.of(1.0)));
    }
}
