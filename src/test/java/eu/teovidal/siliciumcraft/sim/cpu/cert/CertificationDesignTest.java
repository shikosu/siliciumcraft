package eu.teovidal.siliciumcraft.sim.cpu.cert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/** Le chemin complet depuis un plan dessiné : vérifications, compilation au tier demandé, simulation. */
class CertificationDesignTest {

    /**
     * Un « processeur » qui a les bons ports et ne fait rien : ses sorties sont des constantes, et
     * {@code debug_retire} sort d'une bascule qui recopie 0.
     */
    private static LogicDesign idle(String name, String missing) {
        SheetDrawing drawing = new SheetDrawing();
        Map<String, LogicPart> ports = new HashMap<>();
        for (BoardPort port : CpuPorts.REQUIRED) {
            if (!port.name().equals(missing)) {
                ports.put(port.name(), drawing.add(port.name(), port.input()
                        ? new LogicElement.Input(port.width()) : new LogicElement.Output(port.width())));
            }
        }
        int constants = 0;
        for (BoardPort port : CpuPorts.REQUIRED) {
            if (port.input() || !ports.containsKey(port.name()) || port.name().equals("debug_retire")) {
                continue;
            }
            drawing.connect(drawing.add("K" + constants++, new LogicElement.Constant(port.width(), 0)), 0,
                    ports.get(port.name()), 0);
        }
        LogicPart zero = drawing.add("Z", new LogicElement.Constant(1, 0));
        LogicPart flipFlop = drawing.gate("Q", SheetDrawing.FLIP_FLOP);
        drawing.connect(zero, 0, flipFlop, 0).connect(ports.get("clk"), 0, flipFlop, 1)
                .connect(flipFlop, -1, ports.get("debug_retire"), 0);
        return drawing.design(name);
    }

    private static CertificationReport certify(LogicDesign design) {
        return new CertificationRun(design, Lithography.T1, 3, Checkpoint.START).advance(Integer.MAX_VALUE)
                .orElseThrow();
    }

    private static ErcIssue refusal(LogicDesign design) {
        return assertInstanceOf(CertificationReport.Refused.class, certify(design)).issue();
    }

    @Test
    @DisplayName("Un port manquant ou en trop est nommé")
    void namesWrongPorts() {
        assertTrue(CpuPorts.check(idle("cpu", null)).isEmpty());
        ErcIssue issue = refusal(idle("cpu", "dmem_be"));
        assertEquals(ErcIssue.Code.CPU_PORTS, issue.code());
        assertEquals("dmem_be", issue.detail());
        assertEquals("clk, reset, imem_data, dmem_rdata, imem_addr, dmem_addr, dmem_wdata, dmem_we, dmem_be, "
                        + "debug_retire, debug_rd, debug_data, debug_halt",
                CpuPorts.check(LogicDesign.EMPTY).orElseThrow().detail());
    }

    @Test
    @DisplayName("Un plan sans nom n'est pas intégrable")
    void refusesAnUnnamedPlan() {
        assertEquals(ErcIssue.Code.BAD_NAME, refusal(idle("", null)).code());
    }

    @Test
    @DisplayName("Un plan complet est compilé et essayé : sans instruction terminée, il est bloqué")
    void runsADrawnDesign() {
        CertificationReport.Failed failed =
                assertInstanceOf(CertificationReport.Failed.class, certify(idle("cpu", null)));
        assertEquals("simple", failed.test());
        assertEquals(0, failed.index());
        assertEquals(Field.STUCK, failed.field());
    }
}
