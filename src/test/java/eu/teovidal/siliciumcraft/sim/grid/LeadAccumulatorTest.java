package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** L'accumulateur, résolu avec le vrai solveur du réseau sur un seul nœud. */
class LeadAccumulatorTest {

    private static final double TICK_S = 0.05;
    /** Tolérance absolue du bilan, en joules (l'énergie d'un accumulateur vaut environ 1,2 MJ). */
    private static final double TOLERANCE_J = 1.0e-9;

    /** Un accumulateur et ce que le montage lui a pris et donné, en joules. */
    private static final class Cell {
        final LeadAccumulator battery = new LeadAccumulator();
        double voltageV;
        double currentA;
        double absorbedJ;
        double deliveredJ;
        int changes;

        Cell(double soc) {
            battery.restore(soc * LeadAccumulator.CAPACITY_C, 1, LeadAccumulator.Mode.IDLE, 1.0);
        }
    }

    /** Résout le montage, puis fait avancer chaque accumulateur d'un tick, comme le jeu. */
    private static void tick(List<Cell> cells, double emfV, double internalOhm, double loadOhm) {
        GridNetlist netlist = new GridNetlist();
        int node = netlist.addNode();
        if (emfV > 0) {
            netlist.addSource(node, emfV, internalOhm);
        }
        if (loadOhm > 0) {
            netlist.addLoad(node, loadOhm);
        }
        int[] source = new int[cells.size()];
        int[] load = new int[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            LeadAccumulator battery = cells.get(i).battery;
            source[i] = load[i] = -1;
            if (battery.mode() == LeadAccumulator.Mode.DISCHARGING) {
                source[i] = netlist.addSource(node, battery.outputEmfV(), battery.internalOhm());
            } else if (battery.mode() == LeadAccumulator.Mode.CHARGING) {
                load[i] = netlist.addLoad(node, battery.chargeLoadOhm());
            }
        }
        GridSolution solution = GridSolver.solve(netlist);
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            cell.voltageV = solution.voltageV(node);
            cell.currentA = source[i] >= 0 ? solution.sourceCurrentA(source[i])
                    : load[i] >= 0 ? solution.loadCurrentA(load[i]) : 0.0;
            // Comptes du montage, avec le mode qui a servi au calcul. En décharge, on compte E·I : la
            // puissance à la prise est plus petite encore, de ce que dissipe la résistance interne.
            if (cell.battery.mode() == LeadAccumulator.Mode.CHARGING) {
                cell.absorbedJ += cell.voltageV * cell.currentA * TICK_S;
            } else if (cell.battery.mode() == LeadAccumulator.Mode.DISCHARGING) {
                cell.deliveredJ += cell.battery.outputEmfV() * Math.max(0.0, cell.currentA) * TICK_S;
            }
            if (cell.battery.step(cell.voltageV, cell.currentA, TICK_S)) {
                cell.changes++;
            }
        }
    }

    @Test
    @DisplayName("Sur 10 000 ticks de sources et de charges au hasard, aucune énergie n'est créée")
    void energyIsNeverCreated() {
        for (double startSoc : new double[] {0.015, 0.5, 0.91, 0.999}) {
            Random random = new Random(Double.hashCode(startSoc));
            Cell cell = new Cell(startSoc);
            double startJ = LeadAccumulator.energyJ(cell.battery.chargeC());
            double emfV = 0;
            double internalOhm = 1;
            double loadOhm = 0;
            for (int i = 0; i < 10_000; i++) {
                if (i % 100 == 0) {
                    emfV = random.nextBoolean() ? 0 : new double[] {6, 12, 14, 24}[random.nextInt(4)];
                    internalOhm = random.nextBoolean() ? 0.01 : 1.0;
                    loadOhm = random.nextBoolean() ? 0 : 0.1 + 20 * random.nextDouble();
                }
                tick(List.of(cell), emfV, internalOhm, loadOhm);
                double balanceJ = startJ + cell.absorbedJ - cell.deliveredJ
                        - LeadAccumulator.energyJ(cell.battery.chargeC());
                assertTrue(balanceJ >= -TOLERANCE_J, "tick " + i + " : " + balanceJ + " J créés");
            }
            assertTrue(cell.absorbedJ > 0 || cell.deliveredJ > 0, "le montage n'a rien fait");
        }
    }

    @Test
    @DisplayName("Chargeur nominal : environ 119 W pris au réseau, 1,75 A par batterie à 14,5 V")
    void chargesAtRatedPower() {
        Cell cell = new Cell(0.5);
        for (int i = 0; i < 100; i++) {
            tick(List.of(cell), 12, 0.001, 0);
        }
        assertEquals(LeadAccumulator.Mode.CHARGING, cell.battery.mode());
        assertEquals(119.4, cell.voltageV * cell.currentA, 0.5);
        double before = cell.battery.chargeC();
        tick(List.of(cell), 12, 0.001, 0);
        assertEquals(4 * 1.75 * TICK_S, cell.battery.chargeC() - before, 0.001);
    }

    @Test
    @DisplayName("Deux accumulateurs sans source : ils se partagent la charge, aucun ne recharge l'autre")
    void twoBatteriesNeverChargeEachOther() {
        for (double loadOhm : new double[] {0, 14.4, 0.3}) {
            Cell full = new Cell(1.0);
            Cell low = new Cell(0.05);
            double startJ = LeadAccumulator.energyJ(full.battery.chargeC())
                    + LeadAccumulator.energyJ(low.battery.chargeC());
            for (int i = 0; i < 2_000; i++) {
                tick(List.of(full, low), 0, 1, loadOhm);
                assertTrue(full.battery.mode() != LeadAccumulator.Mode.CHARGING
                        && low.battery.mode() != LeadAccumulator.Mode.CHARGING, "charge au tick " + i);
            }
            int changes = full.changes + low.changes;
            for (int i = 0; i < 2_000; i++) {
                tick(List.of(full, low), 0, 1, loadOhm);
            }
            assertEquals(changes, full.changes + low.changes, "le réseau oscille, charge " + loadOhm);
            assertTrue(LeadAccumulator.energyJ(full.battery.chargeC())
                    + LeadAccumulator.energyJ(low.battery.chargeC()) <= startJ);
        }
    }

    @Test
    @DisplayName("Aucun couplage ne peut se recharger sur la sortie d'un autre")
    void noSettingChargesFromAnother() {
        for (int supplier : new int[] {1, 2, 4}) {
            for (int receiver : new int[] {1, 2, 4}) {
                Cell from = new Cell(1.0);
                Cell to = new Cell(0.5);
                from.battery.setSeries(supplier);
                to.battery.setSeries(receiver);
                for (int i = 0; i < 500; i++) {
                    tick(List.of(from, to), 0, 1, 0);
                    assertTrue(to.battery.mode() != LeadAccumulator.Mode.CHARGING
                            && from.battery.mode() != LeadAccumulator.Mode.CHARGING, supplier + " → " + receiver);
                }
            }
        }
    }

    @Test
    @DisplayName("Source faible (dynamo, 1 Ω) : la puissance de charge baisse au lieu de battre")
    void weakSourceReducesChargePower() {
        Cell cell = new Cell(0.5);
        for (int i = 0; i < 100; i++) {
            tick(List.of(cell), 12, 1.0, 0);
        }
        assertEquals(LeadAccumulator.Mode.CHARGING, cell.battery.mode());
        assertEquals(1.0 / 32.0, cell.battery.chargeShare());
        int changes = cell.changes;
        for (int i = 0; i < 5_000; i++) {
            tick(List.of(cell), 12, 1.0, 0);
        }
        assertEquals(changes, cell.changes, "le réseau est recalculé sans fin");
    }

    @Test
    @DisplayName("Deux accumulateurs sur une seule dynamo : les essais s'espacent jusqu'à une minute")
    void twoBatteriesOnAWeakSourceBackOff() {
        Cell first = new Cell(0.5);
        Cell second = new Cell(0.5);
        for (int i = 0; i < 5_000; i++) {
            tick(List.of(first, second), 12, 1.0, 0);
        }
        int before = first.changes;
        for (int i = 0; i < 12_000; i++) {
            tick(List.of(first, second), 12, 1.0, 0);
        }
        // Dix minutes : au plus une dizaine d'essais de sept changements chacun.
        assertTrue(first.changes - before <= 75, "changements : " + (first.changes - before));
    }

    @Test
    @DisplayName("Source disparue en pleine charge : arrêt, sans passer par la décharge dans le même tick")
    void lostSourceStopsCharging() {
        Cell cell = new Cell(0.5);
        for (int i = 0; i < 40; i++) {
            tick(List.of(cell), 12, 0.01, 0);
        }
        tick(List.of(cell), 0, 1, 14.4);
        assertEquals(LeadAccumulator.Mode.IDLE, cell.battery.mode());
        for (int i = 0; i < LeadAccumulator.HOLD_TICKS; i++) {
            tick(List.of(cell), 0, 1, 14.4);
        }
        assertEquals(LeadAccumulator.Mode.DISCHARGING, cell.battery.mode());
    }

    @Test
    @DisplayName("Vide : il reste débranché ; en décharge, il s'arrête à la réserve de 1 %")
    void emptyBatteryStaysIdle() {
        Cell empty = new Cell(0.0);
        for (int i = 0; i < 1_000; i++) {
            tick(List.of(empty), 0, 1, 14.4);
        }
        assertEquals(0, empty.changes);
        Cell almost = new Cell(0.021);
        for (int i = 0; i < 20_000; i++) {
            tick(List.of(almost), 0, 1, 0.5);
        }
        assertEquals(LeadAccumulator.Mode.IDLE, almost.battery.mode());
        assertEquals(LeadAccumulator.CUTOFF_SOC, almost.battery.soc(), 0.0001);
    }

    @Test
    @DisplayName("Source plus forte : la décharge s'arrête puis la charge commence")
    void strongerSourceTakesOver() {
        Cell cell = new Cell(0.5);
        for (int i = 0; i < 40; i++) {
            tick(List.of(cell), 0, 1, 14.4);
        }
        assertEquals(LeadAccumulator.Mode.DISCHARGING, cell.battery.mode());
        for (int i = 0; i < 40; i++) {
            tick(List.of(cell), 12, 0.01, 14.4);
        }
        assertEquals(LeadAccumulator.Mode.CHARGING, cell.battery.mode());
    }

    @Test
    @DisplayName("En surcharge, la source se limite à 500 W")
    void outputPowerIsLimited() {
        Cell cell = new Cell(1.0);
        for (int i = 0; i < 200; i++) {
            tick(List.of(cell), 0, 1, 0.05);
        }
        assertEquals(LeadAccumulator.MAX_OUTPUT_W, cell.battery.outputEmfV() * cell.currentA, 15.0);
    }

    @Test
    @DisplayName("Énergie d'un accumulateur plein : environ 1,2 MJ")
    void storedEnergy() {
        assertEquals(1.25e6, LeadAccumulator.energyJ(LeadAccumulator.CAPACITY_C), 0.05e6);
    }
}
