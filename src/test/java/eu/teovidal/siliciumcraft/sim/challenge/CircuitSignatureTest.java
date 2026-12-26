package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen.Net;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicReferences;
import eu.teovidal.siliciumcraft.sim.challenge.reference.ReferenceGates;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Recopier un plan en le maquillant ne le rend pas nouveau. */
class CircuitSignatureTest {

    private static String signature(String challenge, LogicDesign design) {
        return assertInstanceOf(ChallengeVerdict.Passed.class,
                ChallengeBench.run(ChallengeCatalog.find(challenge).orElseThrow(), design, 1)).signature();
    }

    /** Un additionneur complet, câblé dans un autre ordre et avec des portes en plus au choix. */
    private static LogicDesign fullAdder(boolean swapped, boolean deadGate, boolean twin) {
        LogicPen d = new LogicPen();
        Net carry = d.in("CIN");
        Net b = d.in("B");
        Net a = d.in("A");
        if (deadGate) {
            d.not(d.xor(a, carry));
        }
        Net and = swapped ? d.and(b, a) : d.and(a, b);
        Net half = swapped ? d.xor(b, a) : d.xor(a, b);
        Net other = twin ? d.xor(a, b) : half;
        d.out("COUT", swapped ? d.or(d.and(carry, half), and) : d.or(and, d.and(half, carry)));
        d.out("S", d.xor(other, carry));
        return d.design("MINE");
    }

    @Test
    @DisplayName("Ordre du dessin, broches permutées, porte inutile : même circuit")
    void disguisesAreSeenThrough() {
        String original = signature("full_adder", LogicReferences.fullAdder());
        assertEquals(original, signature("full_adder", fullAdder(false, false, false)));
        assertEquals(original, signature("full_adder", fullAdder(true, false, false)));
        assertEquals(original, signature("full_adder", fullAdder(true, true, false)));
    }

    @Test
    @DisplayName("Pièces déplacées et renommées, portes à un autre identifiant : même circuit")
    void renamingIsSeenThrough() {
        LogicDesign adder = LogicReferences.fullAdder();
        List<GateModel> models = new ArrayList<>();
        for (GateModel model : adder.gateModels()) {
            models.add(new GateModel(new UUID(77, model.id().getLeastSignificantBits()), "autre " + model.name(),
                    model.type(), model.inputCount(), model.specs(), model.bom()));
        }
        List<LogicPart> parts = new ArrayList<>();
        for (LogicPart part : adder.sheet().parts()) {
            boolean gate = part.element() instanceof LogicElement.Gate;
            LogicElement element = part.element() instanceof LogicElement.Gate(UUID id, Repeat repeat)
                    ? new LogicElement.Gate(new UUID(77, id.getLeastSignificantBits()), repeat) : part.element();
            parts.add(new LogicPart(element, part.x() + 3, part.y() + 5, Orientation.R0,
                    gate ? "Z" + part.ref() : part.ref()));
        }
        LogicDesign moved = adder.withGateModels(models).withSheet(new LogicSheet("COPIE", parts, List.of()));
        assertEquals(signature("full_adder", adder), signature("full_adder", moved));
    }

    @Test
    @DisplayName("Rangé dans un sous-circuit ou à plat : même circuit")
    void hierarchyDoesNotCount() {
        LogicPen flat = new LogicPen();
        Net[] a = flat.in("A", 8);
        Net[] b = flat.in("B", 8);
        Net carry = flat.in("CIN");
        Net[] sum = new Net[8];
        for (int i = 0; i < 8; i++) {
            Net half = flat.xor(a[i], b[i]);
            sum[i] = flat.xor(half, carry);
            carry = flat.or(flat.and(a[i], b[i]), flat.and(half, carry));
        }
        flat.out("S", sum);
        flat.out("COUT", carry);
        assertEquals(signature("adder", LogicReferences.adder()), signature("adder", flat.design("FLAT")));
    }

    @Test
    @DisplayName("Une porte dédoublée, ou une porte plus rapide : un autre circuit")
    void realChangesCount() {
        String original = signature("full_adder", LogicReferences.fullAdder());
        assertNotEquals(original, signature("full_adder", fullAdder(false, false, true)));

        LogicDesign adder = LogicReferences.fullAdder();
        List<GateModel> faster = new ArrayList<>(adder.gateModels());
        faster.replaceAll(model -> model.id().equals(ReferenceGates.XOR.id())
                ? new GateModel(model.id(), model.name(), model.type(), 2, ReferenceGates.NAND.specs(), model.bom())
                : model);
        assertNotEquals(original, signature("full_adder", adder.withGateModels(faster)));
    }

    // ---- Schémas électroniques -------------------------------------------------------------

    private static AnalogPen divider(double ohms, boolean flipped) {
        AnalogPen pen = new AnalogPen(Technology.CMOS);
        return flipped ? pen.resistor("R9", 820.0, "GND", "OUT").resistor("R1", ohms, "OUT", "VCC")
                : pen.resistor("R1", ohms, "VCC", "OUT").resistor("R2", 820.0, "OUT", "GND");
    }

    @Test
    @DisplayName("Schéma : résistance retournée, bras mort, valeur au millième près : même circuit")
    void analogDisguises() {
        String original = CircuitSignature.of(divider(750.0, false).design());
        assertEquals(original, CircuitSignature.of(divider(750.0, true).design()));
        assertEquals(original, CircuitSignature.of(divider(750.4, true).design()));
        assertEquals(original, CircuitSignature.of(divider(750.0, false)
                .resistor("R3", 100.0, "OUT", "NOWHERE").design()));
        assertEquals(original, CircuitSignature.of(divider(750.0, false)
                .resistor("R3", 1.0e6, "VCC", "GND").design()));

        SchematicDesign design = divider(750.0, false).design();
        List<Part> parts = new ArrayList<>(design.parts());
        parts.add(new Part("ground", 100, 100, Orientation.R0, "GND", Map.of()));
        assertEquals(original, CircuitSignature.of(new SchematicDesign("autre nom", design.family(), parts,
                design.wires(), design.probes())));
    }

    @Test
    @DisplayName("Schéma : une autre valeur, ou une diode retournée : un autre circuit")
    void analogChanges() {
        String original = CircuitSignature.of(divider(750.0, false).design());
        assertNotEquals(original, CircuitSignature.of(divider(760.0, false).design()));
        assertNotEquals(original, CircuitSignature.of(divider(820.0, false).design()));

        AnalogPen forward = new AnalogPen(Technology.CMOS).resistor("R1", 1.0e3, "VCC", "OUT")
                .zener("D1", 2.4, "GND", "OUT");
        AnalogPen reversed = new AnalogPen(Technology.CMOS).resistor("R1", 1.0e3, "VCC", "OUT")
                .zener("D1", 2.4, "OUT", "GND");
        assertNotEquals(CircuitSignature.of(forward.design()), CircuitSignature.of(reversed.design()));
    }
}
