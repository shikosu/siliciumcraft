package eu.teovidal.siliciumcraft.sim.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.ListenedSignal.Tap;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/** Ce qu'on écoute : haut-parleurs, sinon jack de sortie, sinon la sonde choisie. */
class ListenedSignalTest {

    private static final Map<String, Double> INPUT = Map.of("jack_input", 1.0);

    /** Un jack d'entrée alimente « IN » ; l'ampèremètre A1 mesure le courant de R1. */
    private static AudioSheet source() {
        return new AudioSheet().add("jack", "J1", INPUT, "IN", "0")
                .add("ammeter", "A1", Map.of(), "IN", "X").resistor("R1", 1.0e3, "X", "0");
    }

    @Test
    @DisplayName("Les haut-parleurs d'abord, tous ensemble, même s'il y a un jack de sortie et une sonde")
    void speakersFirst() {
        AudioSheet sheet = source().add("jack", "J2", Map.of(), "IN", "0")
                .add("speaker", "LS1", Map.of(), "IN", "0").add("speaker", "LS2", Map.of(), "0", "X");
        ExtractedCircuit circuit = sheet.circuit();
        ListenedSignal signal = ListenedSignal.choose(circuit, Optional.of(sheet.at("A1"))).orElseThrow();
        assertEquals(2, signal.taps().size());
        assertEquals(ListenedSignal.SPEAKER_FULL_SCALE_V, signal.fullScale());
        // LS2 est branché à l'envers : son signe compte.
        assertEquals(circuit.nodeAt(new GridPoint(sheet.at("R1").x() - 2, 0)).orElseThrow(),
                assertInstanceOf(Tap.Voltage.class, signal.taps().get(1)).minus());
    }

    @Test
    @DisplayName("Sans haut-parleur : le premier jack de sortie, jamais un jack d'entrée")
    void thenFirstOutputJack() {
        AudioSheet sheet = source().add("jack", "J2", Map.of(), "X", "0").add("jack", "J3", Map.of(), "IN", "0");
        ExtractedCircuit circuit = sheet.circuit();
        ListenedSignal signal = ListenedSignal.choose(circuit, Optional.of(sheet.at("A1"))).orElseThrow();
        assertEquals(1, signal.taps().size());
        assertEquals(ListenedSignal.LINE_FULL_SCALE_V, signal.fullScale());
        GridPoint tip = new GridPoint(sheet.at("J2").x() - 2, -1);
        assertEquals(circuit.nodeAt(tip).orElseThrow(),
                assertInstanceOf(Tap.Voltage.class, signal.taps().getFirst()).plus());
    }

    @Test
    @DisplayName("Sans sortie : la sonde, en volts sur un fil ou en ampères sur un ampèremètre")
    void thenProbe() {
        AudioSheet sheet = source();
        ExtractedCircuit circuit = sheet.circuit();
        ListenedSignal current = ListenedSignal.choose(circuit, Optional.of(sheet.at("A1"))).orElseThrow();
        assertInstanceOf(Tap.Current.class, current.taps().getFirst());
        assertEquals("A", current.unit());
        assertEquals(ListenedSignal.CURRENT_FULL_SCALE_A, current.fullScale());

        GridPoint wire = new GridPoint(sheet.at("R1").x() - 2, 0);
        ListenedSignal voltage = ListenedSignal.choose(circuit, Optional.of(wire)).orElseThrow();
        assertInstanceOf(Tap.Voltage.class, voltage.taps().getFirst());
        assertEquals("V", voltage.unit());

        assertEquals(Optional.empty(), ListenedSignal.choose(circuit, Optional.empty()));
        assertEquals(Optional.empty(), ListenedSignal.choose(circuit, Optional.of(new GridPoint(-50, -50))));
    }
}
