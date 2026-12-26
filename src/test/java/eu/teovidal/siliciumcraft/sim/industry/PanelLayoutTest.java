package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PanelLayoutTest {

    @ParameterizedTest(name = "{0} pièces : {1} cartes")
    @CsvSource({"0, 8", "32, 8", "33, 4", "128, 4", "129, 2", "512, 2", "513, 1", "100000, 1"})
    void biggerBoardsShareAPanelWithFewerOthers(int parts, int boards) {
        assertEquals(boards, PanelLayout.boards(parts));
    }
}
