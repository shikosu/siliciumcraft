package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins.Command;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import org.junit.jupiter.api.Test;

class ControlPinsTest {

    @Test
    void readsRunAndSelect() {
        assertEquals(new Command(true, 5), ControlPins.read(new BusWord(0b0100, 0b1011, 0)));
        assertEquals(new Command(false, 7), ControlPins.read(new BusWord(1, 0b1110, 0)));
    }

    /** Un fil en l'air, indéterminé ou en court-circuit ne lance jamais une machine. */
    @Test
    void anUnsureWireNeverStarts() {
        assertEquals(Command.NONE, ControlPins.read(BusWord.NONE));
        assertFalse(ControlPins.read(new BusWord(0, 0, 1)).run(), "X");
        assertFalse(ControlPins.read(new BusWord(1, 1, 0)).run(), "conflit");
    }

    /** Les états ne touchent pas aux conducteurs de commande : le circuit du joueur les pilote. */
    @Test
    void statusLeavesTheCommandsAlone() {
        BusWord word = ControlPins.status(true, false, true, false);
        assertEquals(Signal.Z, word.signal(ControlPins.RUN));
        assertEquals(Signal.HIGH, word.signal(ControlPins.READY));
        assertEquals(Signal.LOW, word.signal(ControlPins.BUSY));
        assertEquals(Signal.HIGH, word.signal(ControlPins.DONE));
        assertEquals(0, word.conflicts());
    }
}
