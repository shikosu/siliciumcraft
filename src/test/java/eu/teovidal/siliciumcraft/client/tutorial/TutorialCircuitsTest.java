package eu.teovidal.siliciumcraft.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.HalfAdder;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.Inverter;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSession;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.LightSensor;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcChecker;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Les circuits montrés dans les tutoriels passent dans les vrais moteurs : le joueur peut les recopier. */
class TutorialCircuitsTest {

    private static final long SETTLE_PS = 100_000;
    private static final int BUDGET = 10_000;

    @Test
    @DisplayName("Le banc reconnaît l'inverseur CMOS du tutoriel")
    void inverterIsAccepted() throws ErcException {
        InventionReport report = InventionBench.test(CircuitExtractor.forBench(Inverter.design()),
                LogicFamily.CMOS_5V);

        assertEquals(GateType.NOT, assertInstanceOf(InventionReport.Accepted.class, report).type());
    }

    @Test
    @DisplayName("Le demi-additionneur du tutoriel additionne deux bits")
    void halfAdderAdds() {
        LogicDesign design = HalfAdder.design();
        assertEquals(List.of(), LogicValidator.verify(design));
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);

        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                session.setInput("A", 1, a);
                session.setInput("B", 1, b);
                assertTrue(session.advance(SETTLE_PS, BUDGET));
                assertEquals(a + b, read(session, logic, design, "S") + 2 * read(session, logic, design, "C"),
                        a + " + " + b);
            }
        }
    }

    @Test
    @DisplayName("Le capteur de lumière du tutoriel est un montage sans défaut, sur 8 bits")
    void lightSensorIsSound() {
        SchematicDesign design = LightSensor.design();

        assertEquals(List.of(), DesignValidator.validate(design));
        assertEquals(List.of(), ErcChecker.check(design));
        assertEquals(List.of(new BoardPort("Y", 8, false)), BoardPort.of(design));
    }

    private static long read(LogicSession session, CompiledLogic logic, LogicDesign design, String ref) {
        LogicPart part = design.sheet().parts().stream().filter(p -> p.ref().equals(ref)).findFirst().orElseThrow();
        return session.value(logic.wiresAt(part.origin()));
    }
}
