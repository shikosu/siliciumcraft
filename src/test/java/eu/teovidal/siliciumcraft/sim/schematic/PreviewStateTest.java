package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;

/** Ce qu'un composant garde quand un réglage le remplace en cours de simulation. */
class PreviewStateTest {

    private static final Node A = new Node(1);
    private static final Node B = new Node(2);
    private static final Node C = new Node(3);
    private static final Node D = new Node(4);

    @Test
    @DisplayName("Bobine : le courant est conservé quand l'inductance change")
    void inductorKeepsItsCurrent() {
        Inductor old = new Inductor(A, Node.GROUND, 1.0e-3, 0.25);
        Inductor next = assertInstanceOf(Inductor.class,
                PreviewSession.carried(old, new Inductor(A, Node.GROUND, 2.0e-3, 0.0), 1.0));
        assertEquals(2.0e-3, next.henrys());
        assertEquals(0.25, next.currentA());
    }

    @Test
    @DisplayName("Relais : armature, contact et courant de bobine sont conservés")
    void relayKeepsItsArmature() {
        Relay old = new Relay(A, Node.GROUND, B, C, D, 12.0).withMemory(List.of(1.0, 1.0)).withState(0.03);
        Relay next = assertInstanceOf(Relay.class,
                PreviewSession.carried(old, new Relay(A, Node.GROUND, B, C, D, 5.0), 1.0));
        assertEquals(5.0, next.coilV());
        assertEquals(old.memory(), next.memory());
        assertEquals(0.03, next.currentA());
    }

    @Test
    @DisplayName("Tube : le filament reste chaud")
    void tubeStaysHot() {
        Triode old = (Triode) new Triode(A, B, C, 0.0).withMemory(List.of(0.8));
        Triode next = assertInstanceOf(Triode.class, PreviewSession.carried(old, new Triode(A, B, C, 0.0), 1.0));
        assertEquals(0.8, next.heat());
    }

    @Test
    @DisplayName("Sinus : changer la fréquence ne fait pas de saut de phase")
    void sineKeepsItsAngle() {
        double timeS = 12.345e-3;
        VoltageSource old = new VoltageSource(A, Node.GROUND, new Waveform.Sine(1.0, 5.0, 1.0e3));
        VoltageSource next = (VoltageSource) PreviewSession.carried(old,
                new VoltageSource(A, Node.GROUND, new Waveform.Sine(1.0, 5.0, 2.7e3)), timeS);
        assertEquals(old.waveform().voltsAt(timeS), next.waveform().voltsAt(timeS), 1.0e-9);
        // Puis un changement d'amplitude : la phase reportée est gardée.
        VoltageSource louder = (VoltageSource) PreviewSession.carried(next,
                new VoltageSource(A, Node.GROUND, new Waveform.Sine(1.0, 10.0, 2.7e3)), 2 * timeS);
        assertEquals(1.0 + 2.0 * (next.waveform().voltsAt(2 * timeS) - 1.0),
                louder.waveform().voltsAt(2 * timeS), 1.0e-9);
    }
}
