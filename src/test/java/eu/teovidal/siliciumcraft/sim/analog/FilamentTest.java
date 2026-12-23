package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Filament des tubes : chauffe, refroidissement, repos, et tube froid. */
class FilamentTest {

    private static final Triode COLD = new Triode(new Node(1), new Node(2), Node.GROUND, 0.0);

    @Test
    @DisplayName("Chauffe : x = 1 − e^(−t/10 s), quel que soit le découpage en pas")
    void heatingIsExactWhateverTheStep() {
        double expected = 1.0 - Math.exp(-3.0 / 10.0);
        assertEquals(expected, COLD.drift(3.0).heat(), 1.0e-12);
        Triode tube = COLD;
        for (int i = 0; i < 60_000; i++) {
            tube = tube.drift(3.0 / 60_000);
        }
        assertEquals(expected, tube.heat(), 1.0e-9);
        assertEquals(1.0, COLD.drift(1.0e9).heat()); // un pas énorme ne dépasse pas
    }

    @Test
    @DisplayName("Courant d'anode : 12 % à 2 s, 54 % à 3 s, 96 % à 5 s ; rien à froid, ni anode ni grille")
    void currentFollowsTheTemperature() {
        double hotA = COLD.drift(1.0e3).anodeAt(250.0, -2.0).currentA();
        assertEquals(0.12, COLD.drift(2.0).anodeAt(250.0, -2.0).currentA() / hotA, 0.02);
        assertEquals(0.54, COLD.drift(3.0).anodeAt(250.0, -2.0).currentA() / hotA, 0.02);
        assertEquals(0.96, COLD.drift(5.0).anodeAt(250.0, -2.0).currentA() / hotA, 0.02);
        assertEquals(0.0, COLD.anodeAt(250.0, 0.0).currentA());
        assertEquals(0.0, new VacuumDiode(new Node(1), Node.GROUND, 0.0).anodeAt(250.0).currentA());

        // Grille positive sur un tube froid : la cathode n'émet rien, le courant de grille est nul.
        Circuit circuit = new Circuit();
        Node grid = circuit.addNode();
        circuit.add(new CurrentSource(Node.GROUND, grid, 1.0e-9));
        circuit.add(new Triode(Node.GROUND, grid, Node.GROUND, 0.0));
        assertEquals(1.0, MnaSolver.solveDc(circuit).voltage(grid), 1.0e-6); // seul G_min conduit
    }

    @Test
    @DisplayName("Sous-alimenté : x∞ = (U/6,3)² ; coupé, il refroidit")
    void targetFollowsTheHeaterVoltage() {
        Triode low = COLD.powered(3.15).drift(1.0e3);
        assertEquals(0.25, low.heat());
        assertEquals(Math.exp(-1.0), ((Triode) COLD.drift(1.0e3).powered(0.0)).drift(10.0).heat(), 1.0e-12);
        VacuumDiode off = new VacuumDiode(new Node(1), Node.GROUND, 1.0).powered(0.0);
        assertEquals(0.0, off.drift(1.0e3).heat());
    }

    @Test
    @DisplayName("Repos : change signale le chemin restant, puis 0 (85 s après l'allumage)")
    void settlesAndLetsTheBoardSleep() {
        Triode tube = COLD;
        double timeS = 0.0;
        double change;
        do {
            Triode next = tube.drift(0.05);
            change = next.change(tube);
            tube = next;
            timeS += 0.05;
        } while (change > 1.0e-6 && timeS < 200.0);
        assertEquals(85.2, timeS, 0.2);
        assertEquals(1.0, tube.heat());
        assertEquals(0.0, tube.drift(0.05).change(tube));
        // Un pas minuscule en pleine chauffe ne passe pas pour le repos.
        Triode warming = COLD.drift(2.0);
        assertTrue(warming.drift(1.0e-9).change(warming) > 0.5);
    }
}
