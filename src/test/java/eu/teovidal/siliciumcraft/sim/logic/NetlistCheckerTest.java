package eu.teovidal.siliciumcraft.sim.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Boucles combinatoires et sortance. */
class NetlistCheckerTest {

    /** Noms des portes de chaque boucle, en commençant par la plus petite dans l'ordre alphabétique. */
    private static List<List<String>> loopNames(Netlist netlist) {
        return NetlistChecker.check(netlist).stream()
                .filter(warning -> warning instanceof DesignWarning.CombinationalLoop)
                .map(warning -> ((DesignWarning.CombinationalLoop) warning).gates().stream()
                        .map(Gate::name).toList())
                .map(NetlistCheckerTest::rotate)
                .toList();
    }

    /** Une boucle n'a pas de début : on la fait commencer par son plus petit nom. */
    private static List<String> rotate(List<String> names) {
        int start = names.indexOf(names.stream().sorted().findFirst().orElseThrow());
        List<String> rotated = new ArrayList<>(names.subList(start, names.size()));
        rotated.addAll(names.subList(0, start));
        return rotated;
    }

    @Test
    @DisplayName("Deux boucles indépendantes trouvées dans le sens du signal, sans les portes en aval")
    void findsLoops() {
        LogicCircuit c = new LogicCircuit("loops");
        Wire a = c.addInput("a");
        Wire x1 = c.addWire("x1");
        Wire x2 = c.addWire("x2");
        Wire x3 = c.addWire("x3");
        Wire self = c.addWire("self");
        Wire y = c.addWire("y");
        // Boucle 1 : g1 → g2 → g3 → g1. La porte « aval » en dépend sans en faire partie.
        c.addGate(new Gate("aval", GateType.NAND, LogicTestCircuits.NAND, y, x2, self));
        c.addGate(new Gate("g1", GateType.NAND, LogicTestCircuits.NAND, x1, a, x3));
        c.addGate(new Gate("g2", GateType.NOT, LogicTestCircuits.NOT, x2, x1));
        c.addGate(new Gate("g3", GateType.NOT, LogicTestCircuits.NOT, x3, x2));
        // Boucle 2 : une porte reliée à elle-même.
        c.addGate(new Gate("h", GateType.NAND, LogicTestCircuits.NAND, self, a, self));
        c.addOutput("y", y);
        Netlist netlist = NetlistCompiler.compile(c);

        assertEquals(List.of(List.of("g1", "g2", "g3"), List.of("h")),
                loopNames(netlist).stream().sorted((l, r) -> l.get(0).compareTo(r.get(0))).toList());
        assertThrows(CombinationalLoopException.class, () -> TimingAnalyzer.analyze(netlist));
    }

    @Test
    @DisplayName("Une bascule déclarée coupe la boucle : diviseur par 2 sans avertissement")
    void flipFlopBreaksLoop() {
        LogicCircuit c = new LogicCircuit("divider");
        Wire clk = c.addInput("clk");
        Wire q = c.addWire("q");
        Wire d = c.addWire("d");
        c.addGate(new Gate("ff", GateType.D_FLIP_FLOP, LogicTestCircuits.FLIP_FLOP, q, d, clk));
        c.addGate(new Gate("inv", GateType.NOT, LogicTestCircuits.NOT, d, q));
        c.addOutput("q", q);
        assertEquals(List.of(), NetlistChecker.check(NetlistCompiler.compile(c)));
    }

    @Test
    @DisplayName("Sortance : chaque entrée compte, y compris deux entrées d'une même porte")
    void fanOut() {
        GateSpecs weak = GateSpecs.combinational(LogicTestCircuits.T_PD_NOT_PS, 0, 0, 2);
        LogicCircuit c = new LogicCircuit("fan_out");
        Wire a = c.addInput("a");
        Wire ok = c.addWire("ok");
        Wire overloaded = c.addWire("overloaded");
        c.addGate(new Gate("drv_ok", GateType.NOT, weak, ok, a));
        c.addGate(new Gate("drv_ko", GateType.NOT, weak, overloaded, a));
        // ok : 2 entrées, pile la limite. overloaded : 2 + 1 = 3 entrées pour une sortance de 2.
        c.addGate(new Gate("r1", GateType.NAND, LogicTestCircuits.NAND, c.addWire("y1"), ok, ok));
        c.addGate(new Gate("r2", GateType.NAND, LogicTestCircuits.NAND, c.addWire("y2"), overloaded, overloaded));
        c.addGate(new Gate("r3", GateType.NOT, LogicTestCircuits.NOT, c.addWire("y3"), overloaded));
        Netlist netlist = NetlistCompiler.compile(c);

        assertEquals(List.of(new DesignWarning.FanOutExceeded(netlist.gate("drv_ko"), 3)),
                NetlistChecker.check(netlist));
    }
}
