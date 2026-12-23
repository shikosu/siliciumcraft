package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Valeurs, contacts et état sauvegardé d'un relais ; son mouvement est dans {@link RelayDynamicsTest}. */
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
    @DisplayName("TransientSolver refuse un relais")
    void refusedByTheFixedStepSolver() {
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
        assertThrows(IllegalArgumentException.class, () -> new TransientSolver(circuit, 1.0e-5));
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
