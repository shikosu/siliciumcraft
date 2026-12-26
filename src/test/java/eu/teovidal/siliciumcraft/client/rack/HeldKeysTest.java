package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import org.junit.jupiter.api.Test;

class HeldKeysTest {

    private final HeldKeys held = new HeldKeys();

    private void expect(int semitone, boolean open) {
        assertEquals(new RackSignals.Key(semitone, open), held.key());
    }

    @Test
    void lastPressedWinsAndThePreviousOneComesBack() {
        held.press(1, 0);
        held.press(2, 4);
        held.press(3, 7);
        expect(7, true);
        held.release(2); // pas la dernière : rien ne change
        expect(7, true);
        held.release(3);
        expect(0, true);
        held.release(1);
        expect(0, false); // la hauteur reste
    }

    @Test
    void autoRepeatDoesNotReorder() {
        held.press(1, 0);
        held.press(2, 4);
        held.press(1, 0);
        expect(4, true);
    }

    @Test
    void theSameNoteHeldTwiceClosesOnlyWhenBothAreReleased() {
        held.press(1, 12);
        held.press(2, 12);
        held.release(1);
        expect(12, true);
        held.release(2);
        expect(12, false);
    }

    @Test
    void slidingChangesTheNoteWithoutClosing() {
        held.press(1, 0);
        held.press(9, 2);
        held.slide(9, 5);
        expect(5, true);
        held.release(9);
        expect(0, true);
    }

    @Test
    void slidingFromADeadKeyOpensTheGate() {
        held.slide(9, 5); // la souris est partie d'une touche muette
        expect(5, true);
        held.release(9);
        expect(5, false);
    }

    @Test
    void releaseAllKeepsThePitch() {
        held.press(1, -3);
        held.press(2, 9);
        held.releaseAll();
        expect(9, false);
        held.release(1);
        expect(9, false);
    }
}
