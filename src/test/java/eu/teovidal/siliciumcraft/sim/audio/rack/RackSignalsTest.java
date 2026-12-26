package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Les portes du panneau, lues sur le bus. */
class RackSignalsTest {

    private static final int RANK_A = 3;
    private static final int RANK_B = 17;

    /** Un cordon de cette porte à l'ampli ; la porte A lit le conducteur 3, la B le 17. */
    private static RackSettings patched(RackSource gate) {
        return RackSamples.after(RackSamples.modules(), new RackEdit.TapGate(0, RANK_A),
                new RackEdit.TapGate(1, RANK_B),
                new RackEdit.Plug(gate.origin(), RackSamples.VCA, JackSignal.CONTROL)).settings();
    }

    private static RackSignals high(int rank) {
        return RackSignals.NONE.with(new BusWord(~(1 << rank), 1 << rank, 0));
    }

    @Test
    @DisplayName("Chaque porte lit son propre conducteur")
    void eachGateReadsItsOwnConductor() {
        assertTrue(high(RANK_A).opensPatchedGate(patched(RackSource.GATE_A)));
        assertFalse(high(RANK_B).opensPatchedGate(patched(RackSource.GATE_A)));
        assertTrue(high(RANK_B).opensPatchedGate(patched(RackSource.GATE_B)));
        assertFalse(high(RANK_A).opensPatchedGate(patched(RackSource.GATE_B)));
    }

    @Test
    @DisplayName("Sans cordon, avec une prise du clavier ou sur un conducteur indéterminé, aucune porte ne s'ouvre")
    void nothingElseOpensAGate() {
        assertFalse(high(RANK_A).opensPatchedGate(RackSamples.after(RackSamples.modules(),
                new RackEdit.TapGate(0, RANK_A)).settings()));
        assertFalse(high(RANK_A).opensPatchedGate(patched(RackSource.KEYBOARD_GATE)));
        assertFalse(RackSignals.NONE.with(new BusWord(0, 1 << RANK_A, 1 << RANK_A))
                .opensPatchedGate(patched(RackSource.GATE_A)));
    }
}
