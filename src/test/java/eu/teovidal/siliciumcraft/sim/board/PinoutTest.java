package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.Signal;

/** Tests du brochage d'une carte et des mots de bus. */
class PinoutTest {

    private static BoardPort in(String name, int width) {
        return new BoardPort(name, width, true);
    }

    private static BoardPort out(String name, int width) {
        return new BoardPort(name, width, false);
    }

    private static Pinout auto(List<BoardPort> ports) {
        Pinout pinout = Pinout.EMPTY.complete(ports).orElseThrow();
        assertTrue(pinout.fits(ports));
        return pinout;
    }

    @Test
    @DisplayName("Placement automatique : une face par port tant qu'il en reste")
    void spreadsPortsOverFaces() {
        assertEquals(Map.of("A", new PinSlot(BoardFace.LEFT, 0), "B", new PinSlot(BoardFace.FRONT, 0),
                "Y", new PinSlot(BoardFace.RIGHT, 0)),
                auto(List.of(in("A", 1), in("B", 1), out("Y", 1))).slots());

        // 5 entrées : la sortie garde une face entière, la 5e entrée partage celle de A.
        List<BoardPort> ports = new ArrayList<>();
        for (String name : List.of("A", "B", "C", "D", "E")) {
            ports.add(in(name, 1));
        }
        ports.add(out("Y", 1));
        Pinout pinout = auto(ports);
        assertEquals(new PinSlot(BoardFace.RIGHT, 0), pinout.slots().get("Y"));
        assertEquals(new PinSlot(BoardFace.LEFT, 1), pinout.slots().get("E"));
    }

    @Test
    @DisplayName("Sortie élargie à 8 bits : elle se replace, sa voisine placée à la main ne bouge pas")
    void widenedPortMovesNotItsNeighbours() {
        Pinout chosen = new Pinout(Map.of("B", new PinSlot(BoardFace.RIGHT, 1), "Y", new PinSlot(BoardFace.RIGHT, 0)));
        for (List<BoardPort> ports : List.of(List.of(out("Y", 8), out("B", 1)), List.of(out("B", 1), out("Y", 8)))) {
            Pinout adapted = chosen.complete(ports).orElseThrow();
            assertTrue(adapted.fits(ports));
            assertEquals(new PinSlot(BoardFace.RIGHT, 1), adapted.slots().get("B"));
            assertEquals(new PinSlot(BoardFace.RIGHT, 2), adapted.slots().get("Y"));
            assertEquals(List.of(), chosen.changedFaces(adapted));
        }
    }

    @Test
    @DisplayName("Sans place sur sa face, la sortie élargie change de face, et on le sait")
    void widenedPortReportsItsNewFace() {
        Pinout chosen = new Pinout(Map.of("B", new PinSlot(BoardFace.RIGHT, 1), "Y", new PinSlot(BoardFace.RIGHT, 0)));
        for (List<BoardPort> ports : List.of(List.of(out("Y", 32), out("B", 1)), List.of(out("B", 1), out("Y", 32)))) {
            Pinout adapted = chosen.complete(ports).orElseThrow();
            assertEquals(new PinSlot(BoardFace.RIGHT, 1), adapted.slots().get("B"));
            assertEquals(List.of("Y"), chosen.changedFaces(adapted));
        }
    }

    @Test
    @DisplayName("Bus : 5 faces de 32 conducteurs, pas un de plus")
    void facesHaveLimitedRoom() {
        List<BoardPort> ports = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ports.add(in("D" + i, 32));
        }
        auto(ports);
        ports.add(in("E", 1));
        assertEquals(Optional.empty(), Pinout.EMPTY.complete(ports));
    }

    @Test
    @DisplayName("Un plan modifié garde le brochage choisi quand il convient encore")
    void keepsValidSlots() {
        Pinout chosen = new Pinout(Map.of("A", new PinSlot(BoardFace.TOP, 4),
                "D", new PinSlot(BoardFace.LEFT, 0), "OLD", new PinSlot(BoardFace.LEFT, 0)));
        List<BoardPort> ports = List.of(in("A", 1), in("D", 8), in("B", 1), out("Y", 1));
        Pinout adapted = chosen.complete(ports).orElseThrow();
        assertTrue(adapted.fits(ports));
        assertEquals(new PinSlot(BoardFace.TOP, 4), adapted.slots().get("A"));
        assertEquals(new PinSlot(BoardFace.LEFT, 0), adapted.slots().get("D"));
        assertFalse(adapted.slots().containsKey("OLD"));

        // D passe à 32 bits et A est posé sur son chemin : A, premier dans le dessin, reste.
        Pinout wide = new Pinout(Map.of("A", new PinSlot(BoardFace.LEFT, 4), "D", new PinSlot(BoardFace.LEFT, 0)))
                .complete(List.of(in("A", 1), in("D", 32))).orElseThrow();
        assertEquals(new PinSlot(BoardFace.LEFT, 4), wide.slots().get("A"));
        assertEquals(new PinSlot(BoardFace.FRONT, 0), wide.slots().get("D"));
    }

    @Test
    @DisplayName("Refus : deux entrées sur un conducteur, port qui dépasse, port oublié")
    void rejectsBadPinouts() {
        List<BoardPort> ports = List.of(in("A", 8), in("B", 1));
        PinSlot zero = new PinSlot(BoardFace.LEFT, 0);
        assertFalse(new Pinout(Map.of("A", zero, "B", new PinSlot(BoardFace.LEFT, 7))).fits(ports));
        assertTrue(new Pinout(Map.of("A", zero, "B", new PinSlot(BoardFace.LEFT, 8))).fits(ports));
        assertFalse(new Pinout(Map.of("A", new PinSlot(BoardFace.LEFT, 25), "B", zero)).fits(ports));
        assertFalse(new Pinout(Map.of("A", zero)).fits(ports));
        assertFalse(new Pinout(Map.of("A", zero, "C", new PinSlot(BoardFace.TOP, 0))).fits(ports));
    }

    @Test
    @DisplayName("Mot de bus : même résolution que des sorties reliées sur un fil")
    void busWordResolvesLikeAWire() {
        for (Signal a : Signal.values()) {
            for (Signal b : Signal.values()) {
                BusWord wordA = BusWord.NONE.drive(31, a);
                BusWord wordB = BusWord.NONE.drive(31, b);
                assertEquals(a.resolve(b), wordA.merge(wordB).signal(31), a + " et " + b);
                assertEquals(wordA.merge(wordB), wordB.merge(wordA));
                assertEquals(a.isDefined() && b == a.not(), wordA.merge(wordB).conflicts() != 0);
            }
        }
    }
}
