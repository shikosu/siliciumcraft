package eu.teovidal.siliciumcraft.sim.silicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner.Cell;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner.Pos;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Détection des salles et évolution de la concentration. */
class CleanRoomTest {

    /** Caisse dont l'intérieur va de 1 à {@code size} sur chaque axe ; hors des parois, c'est dehors. */
    private static final class Box implements RoomScanner.Probe {
        private final int size;
        private final Map<Pos, Cell> changes = new HashMap<>();
        private int reads;

        Box(int size) {
            this.size = size;
        }

        @Override
        public Cell cell(Pos pos) {
            reads++;
            Cell changed = changes.get(pos);
            if (changed != null) {
                return changed;
            }
            return isWall(pos.x()) || isWall(pos.y()) || isWall(pos.z()) ? Cell.WALL : Cell.AIR;
        }

        private boolean isWall(int coordinate) {
            return coordinate == 0 || coordinate == size + 1;
        }

        @Override
        public boolean outside(Pos pos) {
            return pos.x() < 0 || pos.x() > size + 1 || pos.y() < 0 || pos.y() > size + 1
                    || pos.z() < 0 || pos.z() > size + 1;
        }
    }

    private static final Pos START = new Pos(1, 1, 1);
    private static final int BUDGET = 7;

    /** Balaie par petites tranches, en vérifiant le budget à chaque appel. */
    private static RoomScanner scan(Box box) {
        RoomScanner scanner = new RoomScanner(START);
        for (int call = 0; call < 100_000 && scanner.result() == Result.SCANNING; call++) {
            int before = box.reads;
            int read = scanner.advance(box, BUDGET);
            assertTrue(read <= BUDGET && box.reads - before == read, "lues : " + read);
        }
        return scanner;
    }

    @Test
    @DisplayName("Pièce fermée de 5×5×5 : 125 cases")
    void enclosed() {
        RoomScanner scanner = scan(new Box(5));
        assertEquals(Result.ENCLOSED, scanner.result());
        assertEquals(125, scanner.volume().size());
        assertEquals(0, scanner.leaks());
    }

    @Test
    @DisplayName("Pièce trouée : ouverte ; câble dans la paroi : fermée mais fuyante")
    void pierced() {
        Box hole = new Box(3);
        hole.changes.put(new Pos(4, 2, 2), Cell.AIR);
        assertEquals(Result.OPEN, scan(hole).result());

        Box cable = new Box(3);
        cable.changes.put(new Pos(4, 2, 2), Cell.POROUS);
        RoomScanner scanner = scan(cable);
        assertEquals(Result.ENCLOSED, scanner.result());
        assertEquals(1, scanner.leaks());
    }

    /** Caisse de 3×3×3 où ces cases sont des câbles entourés de blocs. */
    private static Box cables(Pos... cables) {
        Box box = new Box(3);
        for (Pos cable : cables) {
            box.changes.put(cable, Cell.POROUS);
        }
        return box;
    }

    @Test
    @DisplayName("Un câble entouré de blocs ne fuit que s'il débouche hors de la salle")
    void onlyCablesLeadingOutLeak() {
        // Au sol, sous une machine : toutes ses voisines libres sont dans la salle.
        RoomScanner floor = scan(cables(new Pos(2, 1, 2)));
        assertEquals(Result.ENCLOSED, floor.result());
        assertEquals(0, floor.leaks());
        // Deux cases à l'intérieur, une dans la paroi : une seule sortie.
        assertEquals(1, scan(cables(new Pos(2, 2, 2), new Pos(3, 2, 2), new Pos(4, 2, 2))).leaks());
        // Deux câbles côte à côte dans la paroi : deux sorties.
        assertEquals(2, scan(cables(new Pos(4, 2, 2), new Pos(4, 2, 3))).leaks());
        // Un faisceau continue dehors, encore entouré de câbles : c'est toujours la même sortie.
        assertEquals(1, scan(cables(new Pos(4, 2, 2), new Pos(5, 2, 2), new Pos(6, 2, 2))).leaks());
        // Un seul trou dans la paroi, puis une ligne enterrée qui ressort à deux endroits : l'air passe par un trou.
        Box branched = cables(new Pos(4, 2, 2), new Pos(5, 2, 1), new Pos(5, 2, 2), new Pos(5, 2, 3));
        branched.changes.put(new Pos(6, 2, 2), Cell.WALL);
        for (int y : new int[] {1, 3}) {
            for (int z = 1; z <= 3; z++) {
                branched.changes.put(new Pos(5, y, z), Cell.WALL);
            }
        }
        assertEquals(1, scan(branched).leaks());
        // Il bute sur un bloc plein derrière la paroi : rien ne passe.
        Box plugged = cables(new Pos(4, 2, 2));
        plugged.changes.put(new Pos(5, 2, 2), Cell.WALL);
        assertEquals(0, scan(plugged).leaks());
        // Derrière, on ne sait pas : on compte la fuite, sans refuser la salle.
        Box unknown = cables(new Pos(4, 2, 2));
        unknown.changes.put(new Pos(5, 2, 2), Cell.UNLOADED);
        assertEquals(Result.ENCLOSED, scan(unknown).result());
        assertEquals(1, scan(unknown).leaks());
    }

    @Test
    @DisplayName("Un câble ou une nappe enterrés sans fin : le suivi s'arrête et compte une fuite")
    void endlessBuriedCable() {
        for (boolean sheet : new boolean[] {false, true}) {
            assertEquals(1, buriedLeaks(sheet), sheet ? "nappe" : "câble");
        }
    }

    /** @return les fuites d'une salle percée une seule fois, vers un câble ou une nappe de câbles sans fin */
    private static int buriedLeaks(boolean sheet) {
        int[] reads = {0};
        RoomScanner.Probe buried = new RoomScanner.Probe() {
            @Override
            public Cell cell(Pos pos) {
                reads[0]++;
                boolean inside = Math.min(pos.x(), Math.min(pos.y(), pos.z())) >= 1
                        && Math.max(pos.x(), Math.max(pos.y(), pos.z())) <= 3;
                boolean cable = pos.y() == 2 && (pos.x() > 3 && pos.z() == 2 || sheet && pos.x() > 4);
                return inside ? Cell.AIR : cable ? Cell.POROUS : Cell.WALL;
            }

            @Override
            public boolean outside(Pos pos) {
                return false;
            }
        };
        RoomScanner scanner = new RoomScanner(START);
        while (scanner.result() == Result.SCANNING) {
            scanner.advance(buried, BUDGET);
            assertTrue(reads[0] < 8 * RoomScanner.MAX_CELLS, "le suivi ne finit pas");
        }
        assertEquals(Result.ENCLOSED, scanner.result());
        return scanner.leaks();
    }

    @Test
    @DisplayName("Trop grande, non chargée, sortie bouchée")
    void failures() {
        RoomScanner huge = scan(new Box(17)); // 4913 cases
        assertEquals(Result.TOO_LARGE, huge.result());
        assertEquals(RoomScanner.MAX_CELLS, huge.volume().size());
        assertEquals(Result.ENCLOSED, scan(new Box(16)).result()); // 4096 cases : la limite

        Box unloaded = new Box(3);
        unloaded.changes.put(new Pos(3, 3, 3), Cell.UNLOADED);
        assertEquals(Result.UNLOADED, scan(unloaded).result());

        Box blocked = new Box(3);
        blocked.changes.put(START, Cell.WALL);
        assertEquals(Result.BLOCKED, scan(blocked).result());
    }

    @Test
    @DisplayName("Porte : elle borne la pièce et mène de l'autre côté")
    void door() {
        for (Cell state : List.of(Cell.DOOR, Cell.OPEN_DOOR)) {
            Box box = new Box(3);
            box.changes.put(new Pos(4, 1, 2), state);
            box.changes.put(new Pos(5, 1, 2), Cell.AIR);
            RoomScanner scanner = scan(box);
            assertEquals(Result.ENCLOSED, scanner.result());
            assertEquals(27, scanner.volume().size());
            assertEquals(List.of(new RoomScanner.Doorway(new Pos(4, 1, 2), new Pos(5, 1, 2))), scanner.doorways());
        }
    }

    @Test
    @DisplayName("Budget commun : partagé à tour de rôle, jamais dépassé")
    void sharedBudget() {
        ScanScheduler<Integer> scheduler = new ScanScheduler<>();
        List<Box> boxes = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Box box = new Box(10);
            boxes.add(box);
            scheduler.add(i, START, box);
        }
        List<Integer> done = new ArrayList<>();
        int total = 0;
        for (int tick = 0; tick < 1_000 && scheduler.size() > 0; tick++) {
            int read = scheduler.tick(512, (owner, scanner) -> done.add(owner));
            int sum = boxes.stream().mapToInt(box -> box.reads).sum();
            assertTrue(read <= 512 && sum - total == read, "lues : " + read);
            total = sum;
            if (tick == 2) {
                assertTrue(boxes.stream().allMatch(box -> box.reads > 0), "une pièce n'a jamais eu son tour");
            }
        }
        assertEquals(20, done.size());
    }

    @Test
    @DisplayName("Concentration : solution exacte, régime permanent S/Q, grand pas stable")
    void concentration() {
        // Sans source : C0·exp(−Q·t/V).
        assertEquals(1000 * Math.exp(-3.0 * 10 / 75), CleanAir.evolve(1000, 75, 0, 3, 10), 1.0e-9);
        // Deux pas valent un pas double.
        double half = CleanAir.evolve(CleanAir.evolve(5.0e6, 75, 2.0e4, 3, 5), 75, 2.0e4, 3, 5);
        assertEquals(CleanAir.evolve(5.0e6, 75, 2.0e4, 3, 10), half, 1.0e-6);
        // Régime permanent S/Q, atteint sans dépassement même avec un pas énorme.
        assertEquals(2.0e4 / 3, CleanAir.evolve(CleanAir.OPEN_AIR_PER_M3, 75, 2.0e4, 3, 1.0e9), 1.0e-6);
        // Sans débit : accumulation linéaire.
        assertEquals(100 + 750.0 / 75 * 4, CleanAir.evolve(100, 75, 750, 0, 4), 1.0e-9);
    }

    @Test
    @DisplayName("Réglages : 75 m³ à ISO 7 en 2 min avec un filtre ; la combinaison gagne une classe")
    void balance() {
        double volumeM3 = 75;
        double room = volumeM3 * CleanAir.ROOM_PARTICLES_PER_M3_S;
        double after = CleanAir.evolve(CleanAir.OPEN_AIR_PER_M3, volumeM3, room, CleanAir.FILTER_FLOW_M3_PER_S, 120);
        assertEquals(7, CleanAir.isoClass(after));

        double dressed = room + CleanAir.PERSON_PARTICLES_PER_S;
        double suited = room + CleanAir.PERSON_PARTICLES_PER_S * CleanAir.SUIT_PASS_FRACTION;
        assertEquals(7, steadyClass(volumeM3, dressed, 1), "en tenue de ville");
        assertEquals(6, steadyClass(volumeM3, suited, 1), "en combinaison");
        assertEquals(5, steadyClass(volumeM3, suited, 5), "cinq filtres");
        assertEquals(5, steadyClass(volumeM3, room, 1), "personne dedans");
    }

    private static int steadyClass(double volumeM3, double sourcePerS, int filters) {
        return CleanAir.isoClass(CleanAir.evolve(CleanAir.OPEN_AIR_PER_M3, volumeM3, sourcePerS,
                filters * CleanAir.FILTER_FLOW_M3_PER_S, 3600));
    }

    @Test
    @DisplayName("Concentration affichée : trois chiffres significatifs, par tranches de trois")
    void readableConcentration() {
        assertEquals("20 500 000", CleanAir.readable(20_549_599));
        assertEquals("352", CleanAir.readable(352.4));
        assertEquals("0", CleanAir.readable(0));
    }
}
