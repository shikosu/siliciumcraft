package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Un petit modèle de la boucle : des lots au hasard, un mouvement à la fois, jusqu'au bout ou jusqu'au blocage. */
class LotLoopTest {

    private static final int LAYERS = 7;
    private static final int LOTS = 40;

    /** @param photo la cellule de lithographie qui a ses masques */
    private record Lot(int photo, int passesLeft) {
    }

    /** Une machine : son entrée et sa sortie, vides ou non. */
    private static final class Machine {
        private Lot in;
        private Lot out;
    }

    /** @return vrai si tous les lots finissent */
    private static boolean finishes(int photoCells, int processCells, int limit, Random random) {
        List<Machine> photos = machines(photoCells);
        List<Machine> processes = machines(processCells);
        int waiting = LOTS;
        int inLoop = 0;
        while (waiting > 0 || inLoop > 0) {
            List<Runnable> moves = new ArrayList<>();
            int[] change = {0, 0};
            for (Machine machine : photos) {
                work(machine, moves);
                for (Machine target : processes) {
                    move(machine, target, moves);
                }
            }
            for (Machine machine : processes) {
                work(machine, moves);
                if (machine.out != null && machine.out.passesLeft == 0) {
                    moves.add(() -> {
                        machine.out = null;
                        change[0] = -1;
                    });
                } else if (machine.out != null) {
                    move(machine, photos.get(machine.out.photo), moves);
                }
            }
            int photo = random.nextInt(photoCells);
            if (waiting > 0 && inLoop < limit && photos.get(photo).in == null) {
                moves.add(() -> {
                    photos.get(photo).in = new Lot(photo, 2 * LAYERS);
                    change[0] = 1;
                    change[1] = 1;
                });
            }
            if (moves.isEmpty()) {
                if (inLoop < limit && waiting > 0) {
                    continue; // un autre tirage peut trouver une cellule libre
                }
                return false;
            }
            moves.get(random.nextInt(moves.size())).run();
            inLoop += change[0];
            waiting -= change[1];
        }
        return true;
    }

    private static List<Machine> machines(int count) {
        List<Machine> machines = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            machines.add(new Machine());
        }
        return machines;
    }

    private static void work(Machine machine, List<Runnable> moves) {
        if (machine.in != null && machine.out == null) {
            moves.add(() -> {
                machine.out = new Lot(machine.in.photo, machine.in.passesLeft - 1);
                machine.in = null;
            });
        }
    }

    private static void move(Machine from, Machine to, List<Runnable> moves) {
        if (from.out != null && to.in == null) {
            moves.add(() -> {
                to.in = from.out;
                from.out = null;
            });
        }
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "1, 2", "2, 1", "2, 2", "3, 1", "3, 2"})
    void neverBlocksAtTheLimit(int photoCells, int processCells) {
        for (int seed = 0; seed < 300; seed++) {
            assertTrue(finishes(photoCells, processCells, LotLoop.maxLots(processCells), new Random(seed)),
                    "bloqué, graine " + seed);
        }
    }

    /** La limite n'est pas trop prudente : un lot de plus finit par tout bloquer. */
    @Test
    void oneMoreLotCanBlock() {
        boolean blocked = false;
        for (int seed = 0; seed < 300 && !blocked; seed++) {
            blocked = !finishes(1, 1, LotLoop.maxLots(1) + 1, new Random(seed));
        }
        assertTrue(blocked);
    }

    /** Une lithographie seule sous le rail n'est pas une boucle : ses lots repartent ailleurs, sans limite. */
    @Test
    void noProcessCellMeansNoLoop() {
        assertEquals(0, LotLoop.maxLots(0));
        assertFalse(LotLoop.isFull(0, 0));
        assertFalse(LotLoop.isFull(10, 0));
    }

    @Test
    void fullAtTheLimit() {
        assertEquals(3, LotLoop.maxLots(1));
        assertFalse(LotLoop.isFull(2, 1));
        assertTrue(LotLoop.isFull(3, 1));
    }
}
