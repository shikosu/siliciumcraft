package eu.teovidal.siliciumcraft.sim.board;

import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T0;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T1;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T2;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.addi;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.beq;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.computer;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.lui;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.lw;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.sw;
import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.teovidal.siliciumcraft.sim.cpu.ComputerSpec;
import eu.teovidal.siliciumcraft.sim.cpu.MemoryMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ComputerBoardTest {

    private static final int PLENTY = 10_000_000;

    /** Port 0 (droite) en sortie ; il recopie l'entrée du port 1 (gauche), broches et niveau de redstone. */
    private static final ComputerSpec MIRROR = computer(lui(T0, MemoryMap.DEVICES), addi(T1, 0, -1),
            sw(T1, 8, T0), lw(T1, 0x44, T0), sw(T1, 0, T0), lw(T2, 0x4C, T0), sw(T2, 12, T0), beq(0, 0, -4));

    private static ComputerBoard powered(ComputerSpec spec) {
        ComputerBoard board = new ComputerBoard(spec);
        board.setVcc(5.0);
        return board;
    }

    @Test
    @DisplayName("Broches : bus, broche en l'air, conflit et redstone")
    void pins() {
        ComputerBoard board = powered(MIRROR);
        board.setBus(BoardFace.LEFT, new BusWord(0x0F, 0xF0, 0x100));
        board.setRedstone(BoardFace.LEFT, Board.NO_REDSTONE);
        board.tick(PLENTY);
        assertEquals(new BusWord(~0xF0, 0xF0, 0), board.bus(BoardFace.RIGHT));
        assertEquals(BusWord.NONE, board.bus(BoardFace.LEFT));
        assertEquals(0, board.redstone(BoardFace.RIGHT));

        board.setBus(BoardFace.LEFT, BusWord.NONE);
        board.setRedstone(BoardFace.LEFT, 9);
        board.tick(PLENTY);
        assertEquals(1, board.bus(BoardFace.RIGHT).high());
        assertEquals(9, board.redstone(BoardFace.RIGHT));
    }

    @Test
    @DisplayName("Coupure : sorties relâchées tout de suite, programme redémarré après une seconde")
    void powerLoss() {
        ComputerBoard board = powered(MIRROR);
        board.setRedstone(BoardFace.LEFT, 15);
        board.tick(PLENTY);
        board.setVcc(4.0);
        assertEquals(0, board.tick(PLENTY).spent());
        assertEquals(15, board.redstone(BoardFace.RIGHT), "tension basse : figé");
        board.setVcc(0.0);
        board.tick(PLENTY);
        assertEquals(0, board.redstone(BoardFace.RIGHT));
        assertEquals(BusWord.NONE, board.bus(BoardFace.RIGHT));
        assertEquals(0.0, board.takePowerW());
        for (int tick = 1; tick < LogicBoard.HOLD_TICKS; tick++) {
            assertEquals(tick == LogicBoard.HOLD_TICKS - 1, board.tick(PLENTY).changed());
        }
        assertEquals(0, board.computer().pc());
    }

    @Test
    @DisplayName("Puissance : 0,1 W au repos + 1 nJ par cycle à 10 MHz, même au ralenti")
    void power() {
        ComputerBoard board = powered(MIRROR);
        board.tick(PLENTY);
        assertEquals(0.1 + 1.0e-9 * 10.0e6, board.takePowerW(), 1.0e-5);
        board.setSlowdown(1000);
        board.tick(PLENTY);
        assertEquals(0.1 + 1.0e-9 * 10.0e6, board.takePowerW(), 1.0e-4);
    }

    @Test
    @DisplayName("Reprise : les sorties sont là dès le chargement")
    void resumes() {
        ComputerBoard board = powered(MIRROR);
        board.setRedstone(BoardFace.LEFT, 15);
        board.tick(PLENTY);
        ComputerBoard resumed = new ComputerBoard(MIRROR, board.save());
        for (BoardFace face : BoardFace.values()) {
            assertEquals(board.bus(face), resumed.bus(face));
            assertEquals(board.redstone(face), resumed.redstone(face));
        }
    }
}
