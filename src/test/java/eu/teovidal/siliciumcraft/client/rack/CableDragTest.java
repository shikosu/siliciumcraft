package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.Test;

class CableDragTest {

    private final Control out0 = new Control.Output(0);
    private final Control out1 = new Control.Output(1);
    private final Control audio2 = new Control.Input(2, JackSignal.AUDIO);
    private final Control gate3 = new Control.Input(3, JackSignal.GATE);
    private final Control speaker = new Control.Speaker();
    private final RackSettings plugged = new RackSettings(
            List.of(new RackSettings.Cable(0, 2, JackSignal.AUDIO)), List.of(), List.of(), BusTaps.INITIAL, 1, 0.5);

    private List<RackEdit> drag(Control from, Control to, RackSettings settings) {
        return CableDrag.grab(from, settings).orElseThrow().drop(Optional.ofNullable(to));
    }

    @Test
    void fromOutputOrFromInput() {
        RackSettings none = RackSettings.EMPTY;
        List<RackEdit> plug = List.of(new RackEdit.Plug(0, 2, JackSignal.AUDIO));
        assertEquals(plug, drag(out0, audio2, none));
        assertEquals(plug, drag(audio2, out0, none));
        assertEquals(List.of(new RackEdit.PlugOutput(0)), drag(out0, speaker, none));
        assertEquals(List.of(new RackEdit.PlugOutput(0)), drag(speaker, out0, none));
        assertEquals(List.of(), drag(out0, out1, none));
        assertEquals(List.of(), drag(audio2, gate3, none));
        assertEquals(List.of(), drag(out0, null, none));
        assertEquals(List.of(), drag(audio2, speaker, none));
    }

    @Test
    void pullingACordFromAnInput() {
        RackEdit unplug = new RackEdit.Unplug(2, JackSignal.AUDIO);
        assertEquals(List.of(), drag(audio2, audio2, plugged));
        assertEquals(List.of(unplug), drag(audio2, null, plugged));
        assertEquals(List.of(unplug, new RackEdit.Plug(0, 3, JackSignal.GATE)), drag(audio2, gate3, plugged));
        assertEquals(List.of(unplug, new RackEdit.PlugOutput(0)), drag(audio2, speaker, plugged));
        assertEquals(List.of(new RackEdit.Plug(1, 2, JackSignal.AUDIO)), drag(audio2, out1, plugged));
        assertEquals(List.of(new RackEdit.PlugOutput(RackSettings.NO_OUTPUT)), drag(speaker, null, plugged));
        assertEquals(List.of(new RackEdit.PlugOutput(RackSettings.NO_OUTPUT), new RackEdit.Plug(1, 3, JackSignal.GATE)),
                drag(speaker, gate3, plugged));
    }

    @Test
    void panelJacksFeedInputsButNeverTheRackOutput() {
        int pitch = RackSource.KEYBOARD_PITCH.origin();
        Control panel = new Control.Output(pitch);
        RackSettings none = RackSettings.EMPTY;
        List<RackEdit> plug = List.of(new RackEdit.Plug(pitch, 2, JackSignal.AUDIO));
        assertEquals(plug, drag(panel, audio2, none));
        assertEquals(plug, drag(audio2, panel, none));
        assertEquals(List.of(), drag(panel, speaker, none));
        assertEquals(List.of(), drag(speaker, panel, none));
        assertFalse(CableDrag.grab(panel, none).orElseThrow().accepts(speaker));
        assertFalse(CableDrag.grab(speaker, none).orElseThrow().accepts(panel));
        // Arraché de la prise du rack puis lâché sur le panneau : le cordon reste.
        assertFalse(CableDrag.grab(speaker, plugged).orElseThrow().accepts(panel));
        assertEquals(List.of(), drag(speaker, panel, plugged));
        RackSettings fed = new RackSettings(List.of(new RackSettings.Cable(pitch, 2, JackSignal.AUDIO)), List.of(),
                List.of(), BusTaps.INITIAL, RackSettings.NO_OUTPUT, 0.5);
        RackEdit unplug = new RackEdit.Unplug(2, JackSignal.AUDIO);
        assertEquals(List.of(), drag(audio2, speaker, fed));
        assertEquals(List.of(unplug), drag(audio2, null, fed));
        assertEquals(List.of(unplug, new RackEdit.Plug(pitch, 3, JackSignal.GATE)), drag(audio2, gate3, fed));
    }

    @Test
    void onlyJacksHoldCords() {
        assertEquals(Optional.empty(), CableDrag.grab(new Control.Volume(), plugged));
    }
}
