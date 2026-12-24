package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import org.junit.jupiter.api.Test;

class EditThrottleTest {

    private final List<RackEdit> sent = new ArrayList<>();
    private final EditThrottle throttle = new EditThrottle(sent::add);

    @Test
    void oneSendPerKnobAndPerTickAlwaysTheLast() {
        for (int i = 0; i <= 10; i++) {
            throttle.later(new RackEdit.TurnPot(0, 0, i / 10.0));
            throttle.later(new RackEdit.SetVolume(i / 20.0));
        }
        assertEquals(List.of(), sent);
        throttle.flush();
        assertEquals(List.of(new RackEdit.TurnPot(0, 0, 1.0), new RackEdit.SetVolume(0.5)), sent);
        throttle.flush();
        assertEquals(2, sent.size());
    }

    @Test
    void oneSendPerSelectorAndPerTickAlwaysTheLast() {
        for (int rank = 0; rank < 4; rank++) {
            throttle.later(new RackEdit.TapGate(0, rank));
            throttle.later(new RackEdit.TapConverter(2, 8 * rank));
        }
        throttle.flush();
        assertEquals(List.of(new RackEdit.TapGate(0, 3), new RackEdit.TapConverter(2, 24)), sent);
    }

    @Test
    void otherEditsLeaveAtOnceAfterThePendingOnes() {
        throttle.later(new RackEdit.SetVolume(0.2));
        throttle.now(new RackEdit.PlugOutput(0));
        assertEquals(List.of(new RackEdit.SetVolume(0.2), new RackEdit.PlugOutput(0)), sent);
    }
}
