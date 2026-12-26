package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;

/** Tests d'une carte logique en service : broches, alimentation, sauvegarde, partage du budget. */
class LogicBoardTest {

    private static final int BUDGET = 10_000;
    private static final double VCC_V = 5.0;

    private static final LogicDesign COUNTER = SheetDrawing.counter().design("counter");
    private static final CompiledLogicBoard COMPILED = CompiledLogicBoard.compile(COUNTER);
    /** RST à gauche, CLK à l'avant, Q[3..0] à droite. */
    private static final Pinout PINOUT = Pinout.EMPTY.complete(COMPILED.ports()).orElseThrow();

    private static LogicBoard counter() {
        LogicBoard board = new LogicBoard(COMPILED, PINOUT);
        board.setVcc(VCC_V);
        return board;
    }

    /** Un front montant de CLK, à la redstone : un tick à 0, un tick à 15. */
    private static void clock(LogicBoard board) {
        board.setRedstone(BoardFace.FRONT, 0);
        board.tick(BUDGET);
        board.setRedstone(BoardFace.FRONT, 15);
        board.tick(BUDGET);
    }

    private static void reset(LogicBoard board) {
        board.setRedstone(BoardFace.LEFT, 15);
        clock(board);
        board.setRedstone(BoardFace.LEFT, 0);
    }

    /** @return la valeur de Q, ou −1 si un bit n'est ni 0 ni 1 */
    private static int q(Board board) {
        BusWord word = board.bus(BoardFace.RIGHT);
        return (word.low() | word.high()) == 0xF && word.unknown() == 0 ? word.high() : -1;
    }

    @Test
    @DisplayName("Compteur 4 bits sur une carte, piloté par la redstone")
    void counterCountsOnABoard() {
        assertEquals(Map.of("RST", new PinSlot(BoardFace.LEFT, 0), "CLK", new PinSlot(BoardFace.FRONT, 0),
                "Q", new PinSlot(BoardFace.RIGHT, 0)), PINOUT.slots());
        LogicBoard board = counter();
        clock(board);
        assertEquals(-1, q(board), "indéterminé avant la remise à zéro");
        reset(board);
        assertEquals(0, q(board));
        for (int count = 1; count <= 40; count++) {
            clock(board);
            assertEquals(count % 16, q(board));
            assertEquals(count % 2 == 1 ? 15 : 0, board.redstone(BoardFace.RIGHT), "bit 0");
        }
    }

    /**
     * Le compteur que décrivent les quêtes : D0 = /Q0, D1 = Q1 ⊕ Q0, D2 = Q2 ⊕ Q0·Q1, D3 = Q3 ⊕ Q0·Q1·Q2, chacun
     * passé par un ET avec RUN.
     */
    private static LogicDesign questCounter() {
        SheetDrawing d = new SheetDrawing();
        LogicPart run = d.add("RUN", new LogicElement.Input(1));
        LogicPart clock = d.add("CLK", new LogicElement.Clock(500_000));
        LogicPart join = d.add("SQ", new LogicElement.Splitter(4), Orientation.M0);
        LogicPart q = d.add("Q", new LogicElement.Output(4));
        d.connect(join, 0, q, 0);
        LogicPart lowerBits = null; // sortie à 1 quand tous les bits plus faibles sont à 1
        for (int bit = 0; bit < 4; bit++) {
            LogicPart flipFlop = d.gate("Q" + bit, SheetDrawing.FLIP_FLOP);
            LogicPart cleared = d.gate("A" + bit, SheetDrawing.AND);
            LogicPart next = d.gate("X" + bit, lowerBits == null ? SheetDrawing.NOT : SheetDrawing.XOR);
            d.connect(flipFlop, -1, next, 0).connect(next, -1, cleared, 0).connect(run, 0, cleared, 1);
            d.connect(cleared, -1, flipFlop, 0).connect(clock, 0, flipFlop, 1).connect(flipFlop, -1, join, 1 + bit);
            if (lowerBits == null) {
                lowerBits = flipFlop;
            } else {
                d.connect(lowerBits, -1, next, 1);
                LogicPart carry = d.gate("C" + bit, SheetDrawing.AND);
                d.connect(lowerBits, -1, carry, 0).connect(flipFlop, -1, carry, 1);
                lowerBits = carry;
            }
        }
        return d.design("quest counter");
    }

    @Test
    @DisplayName("Le compteur des quêtes : X à la mise sous tension, 0 avec RUN à 0, puis il compte jusqu'à 15 et repart")
    void theCounterOfTheQuestsCounts() {
        CompiledLogicBoard compiled = CompiledLogicBoard.compile(questCounter());
        LogicBoard board = new LogicBoard(compiled, Pinout.EMPTY.complete(compiled.ports()).orElseThrow());
        board.setVcc(VCC_V);
        board.setRedstone(BoardFace.LEFT, 15);
        clock(board);
        assertEquals(-1, q(board), "sans remise à zéro, il reste à X");
        board.setRedstone(BoardFace.LEFT, 0);
        clock(board);
        assertEquals(0, q(board));
        board.setRedstone(BoardFace.LEFT, 15);
        for (int i = 1; i <= 20; i++) {
            clock(board);
            assertEquals(i % 16, q(board), "après " + i + " fronts");
        }
        assertTrue(PartsList.of(questCounter()).discrete().counts().values().stream().mapToInt(n -> n).sum() > 100,
                "« plus de cent transistors »");
    }

    @Test
    @DisplayName("Un compteur sauvegardé puis rechargé continue où il en était")
    void counterSurvivesReload() {
        LogicBoard board = counter();
        reset(board);
        for (int i = 0; i < 7; i++) {
            clock(board);
        }
        LogicBoard reloaded = COMPILED.resume(PINOUT, board.save());
        assertEquals(7, q(reloaded), "sorties présentes dès le chargement");
        // La tension du réseau n'est connue qu'au bout de quelques ticks.
        for (int i = 0; i < 10; i++) {
            reloaded.tick(BUDGET);
        }
        reloaded.setVcc(VCC_V);
        reloaded.setRedstone(BoardFace.FRONT, 15); // l'horloge n'a pas bougé
        reloaded.tick(BUDGET);
        assertEquals(7, q(reloaded));
        clock(reloaded);
        assertEquals(8, q(reloaded));
    }

    @Test
    @DisplayName("Alimentation : erratique sous 4,5 V, arrêt sous 3 V, contenu perdu après 1 s")
    void supplyMatters() {
        LogicBoard board = counter();
        reset(board);
        clock(board);
        board.setVcc(0.0);
        for (int i = 0; i < LogicBoard.HOLD_TICKS - 1; i++) {
            board.tick(BUDGET);
        }
        assertEquals(BusWord.NONE, board.bus(BoardFace.RIGHT), "une carte éteinte ne pilote rien");
        assertEquals(0.0, board.takePowerW());
        board.setVcc(VCC_V);
        board.tick(BUDGET);
        assertEquals(1, q(board), "microcoupure sans effet");

        board.setVcc(4.0);
        board.tick(BUDGET);
        clock(board);
        assertEquals(1, q(board), "horloge illisible : le front est manqué");

        board.setVcc(VCC_V);
        reset(board);
        assertEquals(0, q(board));
        board.setVcc(0.0);
        for (int i = 0; i < LogicBoard.HOLD_TICKS; i++) {
            board.tick(BUDGET);
        }
        board.setVcc(VCC_V);
        board.tick(BUDGET);
        assertEquals(-1, q(board), "contenu perdu");
    }

    @Test
    @DisplayName("Régulateur : 5 V de 6 à 24 V, chute sous 5,5 V, coupure au-delà de 26 V")
    void regulatorLimits() {
        assertEquals(5.0, BoardSupply.LOGIC_5V.outputV(6.0));
        assertEquals(5.0, BoardSupply.LOGIC_5V.outputV(24.0));
        assertEquals(4.0, BoardSupply.LOGIC_5V.outputV(4.5), 1.0e-12);
        assertEquals(0.0, BoardSupply.LOGIC_5V.outputV(0.2));
        assertEquals(0.0, BoardSupply.LOGIC_5V.outputV(48.0));
        // 0,5 W sous 5 V : 100 mA, plus 5 mA de repos ; le même courant est pris au réseau.
        assertEquals(0.105, 12.0 / BoardSupply.LOGIC_5V.inputOhm(12.0, 0.5), 1.0e-9);
        assertEquals(0.105, 24.0 / BoardSupply.LOGIC_5V.inputOhm(24.0, 0.5), 1.0e-9);
    }

    @Test
    @DisplayName("Plus de 24 h simulées : le compteur garde sa valeur")
    void clockNeverOverflows() {
        LogicBoard board = counter();
        reset(board);
        clock(board);
        clock(board);
        for (long ticks = 0; ticks <= LogicBoard.REBASE_PS / Board.TICK_PS + 10; ticks++) {
            board.tick(BUDGET);
        }
        assertTrue(board.save().simulator().changes().isEmpty());
        assertEquals(2, q(board));
        clock(board);
        assertEquals(3, q(board));
    }

    // ---- Oscillateur, budget et puissance -----------------------------------------

    /** Y = /(EN·Y) : une ET et un inverseur rebouclés, période 4 × 10 ns quand EN vaut 1. */
    private static CompiledLogicBoard ring() {
        SheetDrawing d = new SheetDrawing();
        LogicPart enable = d.add("EN", new LogicElement.Input(1));
        LogicPart y = d.add("Y", new LogicElement.Output(1));
        LogicPart and = d.gate("U1", SheetDrawing.AND);
        LogicPart not = d.gate("U2", SheetDrawing.NOT);
        d.connect(enable, 0, and, 0).connect(not, -1, and, 1).connect(and, -1, not, 0);
        d.connect(not, -1, y, 0);
        return CompiledLogicBoard.compile(d.design("ring"));
    }

    private static LogicBoard running(CompiledLogicBoard ring) {
        LogicBoard board = new LogicBoard(ring, Pinout.EMPTY.complete(ring.ports()).orElseThrow());
        board.setVcc(VCC_V);
        board.tick(BUDGET); // EN = 0 : la boucle prend une valeur connue
        board.setRedstone(BoardFace.LEFT, 15);
        return board;
    }

    /*
     * Chaque porte bascule toutes les 20 ns et dépense 1 pJ : 2 × 1 pJ / 20 ns = 100 µW, plus
     * 2 × 0,1 µW au repos.
     */
    @Test
    @DisplayName("Puissance d'un oscillateur : la même au ralenti ou quand la carte rame")
    void powerDoesNotDependOnSpeed() {
        for (long slowdown : new long[] {1, 10_000, 1_000_000}) {
            LogicBoard board = running(ring());
            board.takePowerW();
            board.setSlowdown(slowdown);
            BoardStep step = null;
            for (int i = 0; i < 20; i++) {
                step = board.tick(2_000);
            }
            assertEquals(slowdown == 1 || slowdown == 10_000 && step.late(), step.late());
            assertEquals(100.2e-6, board.takePowerW(), 1.0e-6, "ralenti " + slowdown);
        }
    }

    @Test
    @DisplayName("100 oscillateurs et un compteur : budget total respecté, personne n'est affamé")
    void budgetIsShared() {
        CompiledLogicBoard ring = ring();
        List<Board> boards = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            boards.add(running(ring));
        }
        LogicBoard counter = counter();
        reset(counter);
        boards.add(counter);
        BoardScheduler scheduler = new BoardScheduler();

        long events = 0;
        long startNs = System.nanoTime();
        for (int tick = 0; tick < 200; tick++) {
            counter.setRedstone(BoardFace.FRONT, tick % 2 == 0 ? 0 : 15);
            int spent = 0;
            for (BoardStep step : scheduler.tick(boards, BUDGET)) {
                spent += step.spent();
                assertTrue(!step.late() || step.spent() >= BUDGET / 101, step.toString());
            }
            assertTrue(spent <= BUDGET, spent + " événements");
            events += spent;
        }
        System.out.printf("Coût d'un événement : %.0f ns%n", (System.nanoTime() - startNs) / (double) events);
        assertEquals(100 % 16, q(counter), "le compteur n'a manqué aucun front");
        assertEquals(0, scheduler.tick(List.of(), BUDGET).length);
    }

    // ---- Plan → carte -------------------------------------------------------------------

    @Test
    @DisplayName("Nomenclature d'un plan : multipliée à travers les puces")
    void bomFollowsHierarchy() {
        // Additionneur complet : 2 XOR (4), 2 ET (3), 1 OU (3) = 17 paires ; 4 fois = 68.
        // Compteur : 68 + 1 inverseur (1) + 4 ET (3) + 4 bascules (10) = 121 paires.
        assertEquals(new Bom(Map.of("nmos", 121, "pmos", 121)), PartsList.of(COUNTER).discrete());
    }

    @Test
    @DisplayName("Sortance dépassée : la carte est refusée")
    void fanOutIsChecked() {
        SheetDrawing d = new SheetDrawing();
        LogicPart not = d.gate("N0", SheetDrawing.NOT);
        d.connect(d.add("A", new LogicElement.Input(1)), 0, not, 0);
        for (int i = 0; i <= SheetDrawing.NOT.specs().fanOut(); i++) {
            d.connect(not, -1, d.gate("L" + i, SheetDrawing.NOT), 0);
        }
        ErcException refused = assertThrows(ErcException.class, () -> CompiledLogicBoard.compile(d.design("f")));
        assertEquals(Code.FAN_OUT, refused.issue().code());
        assertEquals("N0 : 51 > 50", refused.issue().detail());
    }

    @Test
    @DisplayName("Empreinte : fixe d'un lancement à l'autre, sensible au dessin et au brochage")
    void fingerprintIsStable() {
        String print = Fingerprint.of(COUNTER, PINOUT);
        assertEquals("ef372a8bcc9d0958845c10a3fa3da6b93c441d7d8f6d4e7b28c6026e72524bd5", print);
        assertEquals(print, Fingerprint.of(SheetDrawing.counter().design("autre nom"), PINOUT));
        assertNotEquals(print, Fingerprint.of(COUNTER, PINOUT.with("RST", new PinSlot(BoardFace.TOP, 0))));
        SheetDrawing changed = SheetDrawing.counter();
        changed.add("Z9", new LogicElement.Constant(1, 0));
        assertNotEquals(print, Fingerprint.of(changed.design("counter"), PINOUT));
    }

    @Test
    @DisplayName("Broche bidirectionnelle : la carte relit ce que le bus transporte vraiment")
    void bidirectionalPinReadsTheBus() {
        SheetDrawing d = new SheetDrawing();
        LogicPart not = d.gate("N1", SheetDrawing.NOT);
        d.connect(d.add("DI", new LogicElement.Input(1)), 0, not, 0);
        d.connect(not, -1, d.add("Y", new LogicElement.Output(1)), 0);
        CompiledLogicBoard compiled = CompiledLogicBoard.compile(d.design("b"));
        PinSlot wire = new PinSlot(BoardFace.TOP, 5);
        LogicBoard board = new LogicBoard(compiled,
                new Pinout(Map.of("DI", wire, "Y", new PinSlot(BoardFace.RIGHT, 0))));
        board.setVcc(VCC_V);
        board.tick(BUDGET);
        assertEquals(Signal.X, board.bus(BoardFace.RIGHT).signal(0), "fil en l'air");
        board.setBus(BoardFace.TOP, BusWord.NONE.drive(5, Signal.HIGH));
        board.tick(BUDGET);
        assertEquals(Signal.LOW, board.bus(BoardFace.RIGHT).signal(0));
        board.setVcc(4.0);
        board.tick(BUDGET);
        assertEquals(Signal.X, board.bus(BoardFace.RIGHT).signal(0), "entrée illisible sous 4,5 V");
        // Y sur le même conducteur que DI : un inverseur rebouclé sur lui-même, à travers le bus.
        assertTrue(new Pinout(Map.of("DI", wire, "Y", wire)).fits(compiled.ports()));
    }

    // ---- Quartz -----------------------------------------------------------------------

    /** Le compteur, dont l'horloge est un quartz de cette demi-période. */
    private static LogicDesign quartzCounter(long halfPeriodPs) {
        LogicSheet sheet = COUNTER.sheet();
        return COUNTER.withSheet(sheet.withParts(sheet.parts().stream()
                .map(part -> part.element() instanceof LogicElement.Clock
                        ? new LogicPart(new LogicElement.Clock(halfPeriodPs, true), part.x(), part.y(),
                                part.orientation(), part.ref()) : part).toList()));
    }

    private static LogicBoard start(CompiledLogicBoard compiled) {
        LogicBoard board = new LogicBoard(compiled, Pinout.EMPTY.complete(compiled.ports()).orElseThrow());
        board.setVcc(VCC_V);
        return board;
    }

    /** Remise à zéro assez longue pour voir un front. */
    private static void resetFor(LogicBoard board, int ticks) {
        board.setRedstone(BoardFace.LEFT, 15);
        for (int i = 0; i < ticks; i++) {
            board.tick(BUDGET);
        }
        board.setRedstone(BoardFace.LEFT, 0);
    }

    @Test
    @DisplayName("Un quartz de 5 Hz fait avancer le compteur tous les 4 ticks, sans broche ni dérive")
    void quartzDrivesTheCounter() {
        CompiledLogicBoard compiled = CompiledLogicBoard.compile(quartzCounter(2 * Board.TICK_PS));
        assertEquals(List.of("RST", "Q"), compiled.ports().stream().map(BoardPort::name).toList());
        assertEquals(1, PartsList.of(quartzCounter(1)).discrete().counts().get(PartsList.QUARTZ_KIND));
        LogicBoard board = start(compiled);
        resetFor(board, 4); // fronts montants aux ticks 2, 6, 10…
        assertEquals(0, q(board));
        for (int tick = 5; tick <= 4 * 40; tick++) {
            if (tick % 7 == 0) { // le chunk est déchargé puis rechargé : la phase est conservée
                board = compiled.resume(Pinout.EMPTY.complete(compiled.ports()).orElseThrow(), board.save());
                board.setVcc(VCC_V);
            }
            board.tick(BUDGET);
            // Le front tombe pile à la fin d'un tick : la bascule le montre au tick suivant.
            assertEquals((tick - 3) / 4 % 16, q(board), "tick " + tick);
        }
    }

    @Test
    @DisplayName("Quartz trop rapide : la carte rame, mais le budget est tenu")
    void tooFastQuartzStaysInBudget() {
        LogicBoard board = start(CompiledLogicBoard.compile(quartzCounter(LogicElement.Clock.MIN_QUARTZ_HALF_PERIOD_PS)));
        for (int i = 0; i < 20; i++) {
            BoardStep step = board.tick(500);
            assertTrue(step.late());
            assertTrue(step.spent() <= 500, "budget dépassé : " + step.spent());
            assertTrue(step.simulatedPs() > 0 && step.simulatedPs() < Board.TICK_PS);
        }
    }

    @Test
    @DisplayName("Coupure de plus d'une seconde : le quartz repart de zéro ; sa puissance est comptée")
    void quartzRestartsAfterPowerLoss() {
        long half = 3 * Board.TICK_PS;
        LogicBoard board = start(CompiledLogicBoard.compile(quartzCounter(half)));
        board.tick(BUDGET);
        assertTrue(board.takePowerW() >= LogicBoard.QUARTZ_POWER_W);
        board.setVcc(0.0);
        for (int i = 0; i < LogicBoard.HOLD_TICKS; i++) {
            board.tick(BUDGET);
        }
        assertEquals(List.of(new BoardState.Phase(false, half)), board.save().quartz());
    }

    @Test
    @DisplayName("État d'une carte sans quartz ou à la phase impossible : refusé")
    void rejectsForeignQuartzState() {
        CompiledLogicBoard compiled = CompiledLogicBoard.compile(quartzCounter(1_000_000));
        BoardState.Logic state = start(compiled).save();
        Pinout pinout = Pinout.EMPTY.complete(compiled.ports()).orElseThrow();
        for (List<BoardState.Phase> phases : List.of(List.<BoardState.Phase>of(),
                List.of(new BoardState.Phase(true, 1_000_001)), List.of(new BoardState.Phase(true, -1)))) {
            BoardState.Logic damaged = new BoardState.Logic(state.simulator(), phases);
            assertThrows(IllegalArgumentException.class, () -> compiled.resume(pinout, damaged));
        }
    }

    @Test
    @DisplayName("L'empreinte dépend du quartz et de sa fréquence ; celle d'une puce n'en dépend pas")
    void quartzChangesTheFingerprint() {
        assertNotEquals(fingerprint(COUNTER), fingerprint(quartzCounter(1_000_000)));
        assertNotEquals(fingerprint(quartzCounter(1_000_000)), fingerprint(quartzCounter(2_000_000)));
        assertEquals(Fingerprint.silicon(COUNTER), Fingerprint.silicon(quartzCounter(1_000_000)));
        assertEquals(DieReport.of(COUNTER), DieReport.of(quartzCounter(1_000_000)));
    }

    private static String fingerprint(LogicDesign design) {
        return Fingerprint.of(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    @Test
    @DisplayName("Trop de quartz sur une carte : refusé")
    void tooManyQuartz() {
        List<LogicPart> parts = new ArrayList<>(COUNTER.sheet().parts());
        for (int i = 0; i <= CompiledLogicBoard.MAX_QUARTZ; i++) {
            parts.add(new LogicPart(new LogicElement.Clock(1_000_000, true), 200, 10 * i, Orientation.R0, "X" + i));
        }
        LogicDesign crowded = COUNTER.withSheet(COUNTER.sheet().withParts(parts));
        assertEquals(Code.TOO_LARGE, assertThrows(ErcException.class,
                () -> CompiledLogicBoard.compile(crowded)).issue().code());
    }
}
