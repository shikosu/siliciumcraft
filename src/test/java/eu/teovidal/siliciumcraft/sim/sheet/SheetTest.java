package eu.teovidal.siliciumcraft.sim.sheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests de la géométrie d'une feuille : orientations, fils, connexions, historique. */
class SheetTest {

    private static GridPoint at(int x, int y) {
        return new GridPoint(x, y);
    }

    @Test
    @DisplayName("Orientation : 8 cas distincts, atteints par rotation et miroir")
    void orientationsFormAClosedGroup() {
        GridPoint point = at(1, 2);
        assertEquals(at(-2, 1), Orientation.R90.apply(point), "quart de tour horaire, y vers le bas");
        assertEquals(at(-1, 2), Orientation.R0.flipped().apply(point), "miroir gauche-droite");

        Set<GridPoint> images = new HashSet<>();
        for (Orientation orientation : Orientation.values()) {
            images.add(orientation.apply(point));
            GridPoint image = orientation.apply(point);
            assertEquals(at(-image.y(), image.x()), orientation.rotated().apply(point),
                    orientation + " puis rotation, à l'écran");
            assertEquals(at(-image.x(), image.y()), orientation.flipped().apply(point),
                    orientation + " puis miroir, à l'écran");
        }
        assertEquals(8, images.size());
    }

    @Test
    @DisplayName("Fil : oblique ou nul refusé, sens de tracé sans importance")
    void wireSegments() {
        assertThrows(IllegalArgumentException.class, () -> new WireSegment(0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new WireSegment(3, 3, 3, 3));
        assertEquals(new WireSegment(0, 0, 5, 0), new WireSegment(5, 0, 0, 0));
        assertTrue(new WireSegment(0, 0, 5, 0).contains(at(3, 0)));
        assertFalse(new WireSegment(0, 0, 5, 0).contains(at(3, 1)));
    }

    @Test
    @DisplayName("Croisement : séparé. T, bout à bout et broche au milieu d'un fil : reliés")
    void connectionRules() {
        WireSegment horizontal = new WireSegment(0, 0, 10, 0);
        NetMap crossing = NetMap.of(List.of(), List.of(horizontal, new WireSegment(5, -5, 5, 5)),
                List.of());
        assertNotEquals(crossing.netOfWire(0), crossing.netOfWire(1), "croisement");

        NetMap tee = NetMap.of(List.of(), List.of(horizontal, new WireSegment(5, 0, 5, 5)), List.of());
        assertEquals(tee.netOfWire(0), tee.netOfWire(1), "T");

        NetMap corner = NetMap.of(List.of(), List.of(horizontal, new WireSegment(10, 0, 10, 5)),
                List.of());
        assertEquals(corner.netOfWire(0), corner.netOfWire(1), "bout à bout");

        NetMap pin = NetMap.of(List.of(at(3, 0), at(3, 1)), List.of(horizontal), List.of());
        assertEquals(pin.netOfWire(0), pin.netAt(at(3, 0)).orElseThrow(), "broche sur le fil");
        assertNotEquals(pin.netOfWire(0), pin.netAt(at(3, 1)).orElseThrow(), "broche à côté");
        assertEquals(2, pin.netCount());
        assertTrue(pin.netAt(at(50, 50)).isEmpty());
    }

    @Test
    @DisplayName("Broches de même nom : reliées sans fil")
    void labelsJoinDistantPins() {
        NetMap nets = NetMap.of(List.of(at(0, 0), at(9, 9), at(4, 4)), List.of(),
                List.of(List.of(at(0, 0), at(9, 9))));

        assertEquals(nets.netAt(at(0, 0)), nets.netAt(at(9, 9)));
        assertNotEquals(nets.netAt(at(0, 0)), nets.netAt(at(4, 4)));
    }

    @Test
    @DisplayName("Historique : annuler, refaire, et plafond d'étapes")
    void history() {
        History<Integer> history = new History<>(0);
        for (int i = 1; i <= History.MAX_UNDO + 5; i++) {
            history.push(i);
        }
        history.undo();
        assertEquals(History.MAX_UNDO + 4, history.present());
        history.redo();
        assertEquals(History.MAX_UNDO + 5, history.present());

        while (history.canUndo()) {
            history.undo();
        }
        assertEquals(5, history.present(), "les étapes les plus anciennes sont oubliées");
        history.push(42);
        assertFalse(history.canRedo(), "une modification efface les états annulés");
    }
}
