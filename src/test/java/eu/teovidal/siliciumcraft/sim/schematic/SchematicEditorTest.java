package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

class SchematicEditorTest {

    private static SchematicEditor empty() {
        return new SchematicEditor(SchematicDesign.EMPTY);
    }

    private static GridPoint at(int x, int y) {
        return new GridPoint(x, y);
    }

    private static List<String> refs(SchematicEditor editor) {
        return editor.design().parts().stream().map(Part::ref).toList();
    }

    private static boolean connected(SchematicEditor editor, GridPoint a, GridPoint b) {
        NetMap nets = CircuitExtractor.netsOf(editor.design());
        return nets.netAt(a).equals(nets.netAt(b));
    }

    @Test
    @DisplayName("Repères automatiques : R1, R2 ; entrées A à D ; sortie Y")
    void givesReferences() {
        SchematicEditor editor = empty();
        for (String kind : List.of("resistor", "resistor", "input", "input", "output", "ground")) {
            assertTrue(editor.place(kind, at(refs(editor).size() * 6, 0), Orientation.R0));
        }
        assertEquals(List.of("R1", "R2", "A", "B", "Y", "GND"), refs(editor));
        assertTrue(editor.place("input", at(0, 6), Orientation.R0));
        assertTrue(editor.place("input", at(6, 6), Orientation.R0));
        assertFalse(editor.place("input", at(12, 6), Orientation.R0)); // pas de cinquième entrée
    }

    @Test
    @DisplayName("Un repère libéré est redonné ; annuler et refaire")
    void deletesUndoesRedoes() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(0, 0), Orientation.R0);
        editor.place("resistor", at(6, 0), Orientation.R0);
        editor.selectPart(0);
        assertTrue(editor.delete());
        assertEquals(List.of("R2"), refs(editor));
        editor.place("resistor", at(0, 4), Orientation.R0);
        assertEquals(List.of("R2", "R1"), refs(editor));
        editor.undo();
        editor.undo();
        assertEquals(List.of("R1", "R2"), refs(editor));
        editor.redo();
        assertEquals(List.of("R2"), refs(editor));
    }

    @Test
    @DisplayName("Remplacer tout le plan oublie la sélection et s'annule d'un coup")
    void replacesTheWholeDesign() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(0, 0), Orientation.R0);
        SchematicDesign before = editor.design();
        SchematicDesign example = ModuleExample.ADSR.design().withName("ADSR");
        assertTrue(editor.replace(example));
        assertEquals(example, editor.design());
        assertTrue(editor.singlePart().isEmpty());
        editor.undo();
        assertEquals(before, editor.design());
    }

    @Test
    @DisplayName("Fil en L : deux segments, et les segments alignés sont réunis")
    void routesAndMerges() {
        SchematicEditor editor = empty();
        editor.addWire(at(0, 0), at(4, 3), true);
        assertEquals(List.of(new WireSegment(0, 0, 4, 0), new WireSegment(4, 0, 4, 3)),
                editor.design().wires());
        editor.addWire(at(4, 3), at(4, 7), true);
        assertEquals(List.of(new WireSegment(0, 0, 4, 0), new WireSegment(4, 0, 4, 7)),
                editor.design().wires());
        assertFalse(editor.addWire(at(1, 1), at(1, 1), true));
    }

    @Test
    @DisplayName("Pas de fusion au point qu'un troisième fil touche : la connexion resterait perdue")
    void neverMergesWhereAThirdWireTouches() {
        SchematicEditor editor = empty();
        editor.addWire(at(0, 0), at(4, 0), true);
        editor.addWire(at(4, -3), at(4, 0), true); // té : un fil finit en (4, 0)
        editor.addWire(at(4, 0), at(8, 0), true);
        assertEquals(3, editor.design().wires().size());

        // Le troisième fil traverse (2, 5) sans y finir : réunir ferait un simple croisement.
        SchematicEditor crossing = empty();
        crossing.addWire(at(2, 2), at(2, 8), true);
        crossing.addWire(at(0, 5), at(2, 5), true);
        crossing.addWire(at(2, 5), at(6, 5), true);
        assertEquals(3, crossing.design().wires().size());
        assertTrue(connected(crossing, at(0, 5), at(2, 8)));
    }

    @Test
    @DisplayName("Pas de fusion sur une broche")
    void neverMergesOnAPin() {
        SchematicEditor editor = empty();
        editor.place("ground", at(4, 0), Orientation.R0);
        editor.addWire(at(0, 0), at(4, 0), true);
        editor.addWire(at(4, 0), at(8, 0), true);
        assertEquals(2, editor.design().wires().size());
    }

    @Test
    @DisplayName("Déplacer, tourner, retourner la sélection ; les sondes suivent")
    void transformsTheSelection() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(5, 5), Orientation.R0);
        assertTrue(editor.toggleProbe(at(7, 5)));
        editor.selectPart(0);
        editor.move(1, 2);
        assertEquals(at(8, 7), editor.design().probes().getFirst());
        editor.rotate();
        assertEquals(Orientation.R90, editor.design().parts().getFirst().orientation());
        assertEquals(at(6, 9), editor.design().probes().getFirst());
        editor.flip();
        assertEquals(at(6, 9), editor.design().probes().getFirst()); // sur l'axe du miroir
        editor.delete();
        assertTrue(editor.design().probes().isEmpty());
    }

    @Test
    @DisplayName("Quatre quarts de tour d'un groupe le remettent en place")
    void fourRotationsRestoreAGroup() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(0, 0), Orientation.R0);
        editor.addWire(at(2, 0), at(7, 3), true);
        SchematicDesign before = editor.design();
        editor.selectRect(-10, -10, 20, 20);
        for (int i = 0; i < 4; i++) {
            editor.rotate();
        }
        assertEquals(before.parts(), editor.design().parts());
        assertEquals(before.wires(), editor.design().wires());
    }

    @Test
    @DisplayName("Dupliquer donne un nouveau repère et sélectionne la copie")
    void duplicates() {
        SchematicEditor editor = empty();
        editor.place("capacitor", at(0, 0), Orientation.R0);
        assertTrue(editor.duplicate());
        assertEquals(List.of("C1", "C2"), refs(editor));
        assertEquals(1, editor.singlePart().orElseThrow());
        assertEquals(2, editor.design().parts().get(1).x());
    }

    @Test
    @DisplayName("Sondes : quatre au plus, seulement sur le dessin")
    void limitsProbes() {
        SchematicEditor editor = empty();
        editor.addWire(at(0, 0), at(10, 0), true);
        assertFalse(editor.toggleProbe(at(0, 1)));
        for (int i = 0; i < 4; i++) {
            assertTrue(editor.toggleProbe(at(i, 0)));
        }
        assertFalse(editor.toggleProbe(at(4, 0)));
        assertTrue(editor.toggleProbe(at(0, 0))); // retire
        assertEquals(3, editor.design().probes().size());
    }

    @Test
    @DisplayName("Valeurs hors bornes ou incohérentes refusées ; interrupteur et entrée basculent")
    void setsValues() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(0, 0), Orientation.R0);
        ComponentKind resistor = ComponentCatalog.find("resistor").orElseThrow();
        assertFalse(editor.setValue(0, resistor.params().getFirst(), -1));
        assertTrue(editor.setValue(0, resistor.params().getFirst(), 4700));
        assertEquals(Map.of("ohms", 4700.0), editor.design().parts().getFirst().values());

        editor.place("switch", at(0, 4), Orientation.R0);
        assertTrue(editor.toggle(1));
        assertEquals(1.0, editor.design().parts().get(1).value(ComponentCatalog.CLOSED));
        assertFalse(editor.toggle(0)); // une résistance ne bascule pas

        editor.place("pulse_source", at(0, 10), Orientation.R0);
        ParamSpec width = ComponentCatalog.find("pulse_source").orElseThrow().params().stream()
                .filter(p -> p.key().equals("width")).findFirst().orElseThrow();
        assertFalse(editor.setValue(2, width, 50.0)); // plus large que la période
    }

    @Test
    @DisplayName("Convertisseur : pas de double-clic, et décoché il ne laisse rien dans le plan")
    void adcLeavesNoTrace() {
        SchematicEditor editor = empty();
        editor.place("output", at(0, 0), Orientation.R0);
        String before = Fingerprint.of(editor.design(), Pinout.EMPTY);
        assertFalse(editor.toggle(0));
        assertEquals(before, Fingerprint.of(editor.design(), Pinout.EMPTY));
        assertTrue(editor.cycle(0, ComponentCatalog.ADC));
        assertFalse(before.equals(Fingerprint.of(editor.design(), Pinout.EMPTY)));
        assertTrue(editor.cycle(0, ComponentCatalog.ADC));
        assertEquals(Map.of(), editor.design().parts().getFirst().values());
        assertEquals(before, Fingerprint.of(editor.design(), Pinout.EMPTY));
    }

    @Test
    @DisplayName("Visée, rectangle et points de jonction")
    void hitsAndJunctions() {
        SchematicEditor editor = empty();
        editor.place("resistor", at(0, 0), Orientation.R0);
        editor.addWire(at(2, 0), at(8, 0), true);
        editor.addWire(at(5, 0), at(5, 4), true);
        assertEquals(0, editor.partAt(0.3, 0.2).orElseThrow());
        assertTrue(editor.partAt(0, 3).isEmpty());
        assertEquals(1, editor.wireAt(5.2, 3).orElseThrow());
        editor.selectRect(-3, -1, 3, 1);
        assertEquals(1, editor.selectedParts().size());
        assertTrue(editor.selectedWires().isEmpty());
        Map<GridPoint, Integer> branches = SchematicEditor.branches(editor.design());
        assertEquals(3, branches.get(at(5, 0))); // té
        assertEquals(2, branches.get(at(2, 0))); // broche + fil
        assertEquals(1, branches.get(at(-2, 0))); // broche libre
    }

    @Test
    @DisplayName("Composant grillé : retrouvé même si sa valeur a changé entre-temps")
    void burntPartIsFoundAfterATurn() {
        SchematicEditor editor = new SchematicEditor(SchematicDesign.EMPTY);
        editor.place("potentiometer", new GridPoint(0, 0), Orientation.R0);
        Part before = editor.design().parts().getFirst();
        editor.setValue(0, ComponentCatalog.POSITION, 0.55);

        assertTrue(editor.burn(before));
        assertEquals(java.util.List.of(), editor.design().parts());
    }

    @Test
    @DisplayName("Composant grillé : retiré seul, sélection conservée, annulable")
    void burntPartIsRemoved() {
        SchematicEditor editor = new SchematicEditor(SchematicDesign.EMPTY);
        editor.place("resistor", new GridPoint(0, 0), Orientation.R0);
        editor.place("diode", new GridPoint(10, 0), Orientation.R0);
        editor.place("capacitor", new GridPoint(20, 0), Orientation.R0);
        SchematicDesign before = editor.design();
        Part resistor = before.parts().get(0);
        editor.selectPart(2);

        assertTrue(editor.burn(resistor));
        assertEquals(before.parts().subList(1, 3), editor.design().parts());
        assertEquals("capacitor", editor.design().parts().get(editor.singlePart().getAsInt()).kind());
        assertFalse(editor.burn(resistor), "déjà parti");
        editor.undo();
        assertEquals(before, editor.design());
    }

    @Test
    @DisplayName("La limite de composants est respectée")
    void respectsLimits() {
        SchematicEditor editor = empty();
        for (int i = 0; i < SchematicLimits.MAX_PARTS; i++) {
            assertTrue(editor.place("ground", at(i, 0), Orientation.R0));
        }
        assertFalse(editor.place("ground", at(0, 5), Orientation.R0));
        assertFalse(empty().place("ground", at(SchematicLimits.MAX_COORDINATE + 1, 0),
                Orientation.R0));
    }

    private static ParamSpec param(SchematicEditor editor, String key) {
        return ComponentCatalog.find(editor.design().parts().getFirst().kind()).orElseThrow().params().stream()
                .filter(p -> p.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Condensateur non polarisé : 10 µF au plus à la saisie ; le polarisé accepte 22 µF")
    void unpolarizedCapacitorLimit() {
        for (String kind : List.of("capacitor", "capacitor_hv")) {
            SchematicEditor editor = empty();
            editor.place(kind, at(0, 0), Orientation.R0);
            ParamSpec farads = param(editor, "farads");
            assertFalse(editor.setValue(0, farads, 2.2e-5), kind);
            assertTrue(editor.setValue(0, farads, 4.7e-6), kind);
            assertTrue(editor.setValue(0, farads, 1.0e-5), kind);
            assertEquals(1.0e-5, editor.design().parts().getFirst().value(farads), kind);
        }
        SchematicEditor editor = empty();
        editor.place("capacitor_polarized", at(0, 0), Orientation.R0);
        assertTrue(editor.setValue(0, param(editor, "farads"), 2.2e-5));
    }

    @Test
    @DisplayName("Un plan existant avec 1 mF reste valide et se modifie encore")
    void oldLargeCapacitorStaysValid() {
        Part old = new Part("capacitor", 0, 0, Orientation.R0, "C1", Map.of("farads", 1.0e-3));
        SchematicDesign design = new SchematicDesign("", "CMOS", List.of(old), List.of(), List.of());
        assertTrue(DesignValidator.validate(design).isEmpty());
        SchematicEditor editor = new SchematicEditor(design);
        assertFalse(editor.setValue(0, param(editor, "farads"), 2.2e-5));
        assertEquals(1.0e-3, editor.design().parts().getFirst().value(param(editor, "farads")));
        assertTrue(editor.place("resistor", at(12, 0), Orientation.R0));
        assertTrue(DesignValidator.validate(editor.design()).isEmpty());
    }

    @Test
    @DisplayName("Basculer un jack change son sens ; une résistance ne bascule pas")
    void togglesJack() {
        SchematicEditor editor = empty();
        editor.place("jack", at(0, 0), Orientation.R0);
        editor.place("resistor", at(12, 0), Orientation.R0);
        assertFalse(AudioParts.isInput(editor.design().parts().getFirst()));
        assertTrue(editor.toggle(0));
        assertTrue(AudioParts.isInput(editor.design().parts().getFirst()));
        assertTrue(editor.toggle(0));
        assertFalse(AudioParts.isInput(editor.design().parts().getFirst()));
        assertFalse(editor.toggle(1));
    }

    @Test
    @DisplayName("Le signal d'un jack part de l'audio, passe par ses quatre valeurs, puis recommence")
    void cyclesJackSignal() {
        SchematicEditor editor = empty();
        editor.place("jack", at(0, 0), Orientation.R0);
        for (JackSignal signal : JackSignal.values()) {
            assertEquals(signal, AudioParts.signalOf(editor.design().parts().getFirst()));
            assertTrue(editor.cycle(0, AudioParts.JACK_SIGNAL));
        }
        assertEquals(JackSignal.AUDIO, AudioParts.signalOf(editor.design().parts().getFirst()));
        assertFalse(editor.cycle(0, AudioParts.FREQUENCY)); // une fréquence se saisit
    }
}
