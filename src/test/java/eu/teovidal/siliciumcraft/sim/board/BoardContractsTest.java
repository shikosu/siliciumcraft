package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/** Alimentations, technologies et mémoire d'une carte à relais et à tubes. */
class BoardContractsTest {

    @Test
    @DisplayName("Les anciennes familles gardent leur nom, leur alimentation 5 V et leurs portes")
    void technologies() {
        for (LogicFamily family : LogicFamily.ALL) {
            Technology technology = Technology.byName(family.name()).orElseThrow();
            assertEquals(BoardSupply.LOGIC_5V, technology.supply());
            assertEquals(Optional.of(family), technology.gates());
        }
        assertEquals(BoardSupply.RELAY_12V, Technology.byName("RELAY").orElseThrow().supply());
        assertEquals(Optional.empty(), Technology.TUBE.gates());
        assertEquals(Optional.empty(), Technology.byName("cmos"));
    }

    @Test
    @DisplayName("12 V direct et 250 V du vibreur ; coupure au-delà de 26 V")
    void supplies() {
        assertEquals(12.0, BoardSupply.RELAY_12V.outputV(12.0));
        assertEquals(250.0, BoardSupply.TUBE_250V.outputV(12.0));
        assertEquals(125.0, BoardSupply.TUBE_250V.outputV(5.25));
        for (BoardSupply supply : BoardSupply.values()) {
            assertEquals(0.0, supply.outputV(27.0));
            assertEquals(0.0, supply.outputV(0.0));
            assertEquals(true, Double.isFinite(supply.inputOhm(0.0, 0.0)) && supply.inputOhm(0.0, 0.0) > 0.0);
        }
        // Deux tubes : 4,3 W sous 250 V coûtent 6,1 W au réseau, soit 0,51 A sous 12 V.
        assertEquals(0.512, 12.0 / BoardSupply.TUBE_250V.inputOhm(12.0, 4.3), 0.001);
        assertEquals(0.5 / 12.0 + 5.0e-3, 12.0 / BoardSupply.RELAY_12V.inputOhm(12.0, 0.5), 1.0e-12);
        assertEquals(6.3, BoardSupply.TUBE_250V.heaterV(250.0), 1.0e-12);
        assertEquals(5.0, BoardSupply.TUBE_250V.signalV(250.0));
        assertEquals(0.0, BoardSupply.TUBE_250V.signalV(0.0));
        assertEquals(12.0, BoardSupply.RELAY_12V.signalV(12.0));
        assertEquals(4.0, BoardSupply.LOGIC_5V.signalV(4.0));
    }

    /** Une carte avec un condensateur, un relais et une triode. */
    private static BoardCircuit circuit() {
        Circuit circuit = new Circuit();
        Node node = circuit.addNode();
        circuit.add(new Resistor(node, Node.GROUND, 1.0e3));
        circuit.add(new Capacitor(node, Node.GROUND, 1.0e-6));
        circuit.add(new Relay(node, Node.GROUND, node, Node.GROUND, Node.GROUND, 12.0));
        circuit.add(new Triode(node, node, Node.GROUND, 0.0));
        return new BoardCircuit(circuit, List.of(), List.of(), OptionalInt.empty(), Map.of(), Map.of());
    }

    private static AnalogBoard resume(BoardState.Analog state) {
        return new AnalogBoard(circuit(), List.of(), Pinout.EMPTY, System::nanoTime, state);
    }

    @Test
    @DisplayName("Mémoire : relue dans l'ordre du circuit ; absente, l'état initial ; fausse, refusée")
    void memory() {
        List<Double> values = List.of(1.0, 0.0);
        BoardState.Analog saved = new BoardState.Analog(values, List.of(), List.of(1.0, 1.0, 0.75));
        assertEquals(saved, resume(saved).save());
        assertEquals(List.of(0.0, 0.0, 0.0), resume(new BoardState.Analog(values, List.of())).save().memory());
        for (List<Double> wrong : List.of(List.of(1.0), List.of(1.0, 1.0), List.of(1.0, 1.0, 0.5, 0.5))) {
            assertThrows(IllegalArgumentException.class,
                    () -> resume(new BoardState.Analog(values, List.of(), wrong)), wrong.toString());
        }
    }
}
