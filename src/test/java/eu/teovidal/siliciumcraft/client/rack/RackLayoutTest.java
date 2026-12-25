package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.Test;

class RackLayoutTest {

    private static final int[][] SIZES = {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {960, 540}};
    private static final List<List<JackSignal>> INPUTS = List.of(List.of(), List.of(JackSignal.PITCH),
            List.of(JackSignal.GATE), List.of(JackSignal.AUDIO, JackSignal.CONTROL),
            List.of(JackSignal.GATE, JackSignal.PITCH, JackSignal.CONTROL));

    private static final int SMALLEST_JACK = 10;
    /** « porte » dans la police du jeu, en pixels. */
    private static final int WIDEST_NAME = 28;

    @Test
    void nothingOverlapsAndEverythingFits() {
        for (int[] size : SIZES) {
            for (List<JackSignal> inputs : INPUTS) {
                for (int pots = 0; pots <= 4; pots++) {
                    check(size[0], size[1], new RackLayout.Shape(inputs, pots, false));
                }
            }
        }
        for (int[] size : SIZES) {
            for (int pots = 0; pots <= 4; pots++) {
                check(size[0], size[1], new RackLayout.Shape(List.of(), pots, true));
            }
        }
    }

    private static void check(int width, int height, RackLayout.Shape shape) {
        RackLayout layout = RackLayout.of(width, height, Collections.nCopies(RackSettings.SLOTS, Optional.of(shape)));
        String at = width + "×" + height + " " + shape;
        Box screen = new Box(0, 0, width, height);
        List<Box> blocks = new ArrayList<>(List.of(layout.title(), layout.status(), layout.panel().frame(),
                layout.output().frame()));
        layout.modules().forEach(module -> blocks.add(module.frame()));
        disjoint(screen, blocks, at);
        for (RackLayout.ModuleBoxes module : layout.modules()) {
            List<Box> boxes = new ArrayList<>(List.of(module.name(), module.kind(), module.outJack().orElseThrow(),
                    module.outLabel().orElseThrow()));
            boxes.addAll(module.pots());
            boxes.addAll(module.potLabels());
            assertEquals(shape.bus(), module.tap().isPresent(), at);
            module.tap().ifPresent(boxes::add);
            module.tapValue().ifPresent(boxes::add);
            assertTrue(module.outJack().orElseThrow().width() >= SMALLEST_JACK, at);
            module.inputs().forEach(input -> {
                assertTrue(input.jack().width() >= SMALLEST_JACK, at);
                assertTrue(input.label().width() >= WIDEST_NAME, at + " : " + input.label());
                boxes.add(input.jack());
                boxes.add(input.label());
                input.knob().ifPresent(boxes::add);
            });
            assertEquals(shape.pots(), module.pots().size(), at);
            disjoint(module.frame(), boxes, at);
        }
        RackLayout.PanelBoxes panel = layout.panel();
        List<Box> sources = new ArrayList<>(List.of(panel.title(), panel.keys(), panel.note(), panel.bus()));
        sources.addAll(panel.jacks());
        sources.addAll(panel.jackNames());
        sources.addAll(panel.lamps());
        sources.addAll(panel.gateTaps());
        disjoint(panel.frame(), sources, at);
        panel.jacks().forEach(jack -> assertTrue(jack.width() >= SMALLEST_JACK, at));
        panel.jackNames().forEach(name -> assertTrue(name.width() >= WIDEST_NAME, at + " : " + name));
        RackLayout.OutputBoxes out = layout.output();
        disjoint(out.frame(), List.of(out.title(), out.jack(), out.jackLabel(), out.volume(), out.volumeLabel(),
                out.meter()), at);
        assertTrue(out.meter().height() > 20, at);
    }

    private static void disjoint(Box outer, List<Box> boxes, String at) {
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            assertTrue(outer.contains(box) && box.width() > 0 && box.height() > 0, at + " : " + box + " dépasse de "
                    + outer);
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(box.intersects(boxes.get(j)), at + " : " + box + " chevauche " + boxes.get(j));
            }
        }
    }

    @Test
    void twoSizes() {
        List<Optional<RackLayout.Shape>> empty = Collections.nCopies(RackSettings.SLOTS, Optional.empty());
        assertFalse(RackLayout.of(320, 240, empty).large());
        assertFalse(RackLayout.of(427, 240, empty).large());
        assertTrue(RackLayout.of(640, 360, empty).large());
    }

    /** La souris au centre d'une cible la trouve, aux deux tailles ; une entrée branchée n'a plus de bouton. */
    @Test
    void eachControlIsUnderItsCenter() {
        RackState state = FakeRacks.rack(FakeRacks.module(FakeRacks.VCF, "F", 4),
                FakeRacks.module(FakeRacks.VCA, "A", 0), FakeRacks.module(FakeRacks.ADSR, "E", 2),
                FakeRacks.module(FakeRacks.DAC, "D", 0), FakeRacks.module(FakeRacks.KICK, "K", 4))
                .edit(new RackEdit.Plug(0, 1, JackSignal.AUDIO)).orElseThrow()
                .edit(new RackEdit.Plug(2, 1, JackSignal.CONTROL)).orElseThrow();
        for (int[] size : SIZES) {
            RackLayout layout = RackLayout.of(size[0], size[1],
                    state.modules().stream().map(module -> module.map(RackLayout.Shape::of)).toList());
            Map<Control, Box> controls = layout.controls(state);
            controls.forEach((control, box) -> assertEquals(Optional.of(control),
                    RackLayout.hit(controls, box.centerX(), box.centerY())));
            assertTrue(controls.containsKey(new Control.Level(0, JackSignal.CONTROL)));
            assertFalse(controls.containsKey(new Control.Level(0, JackSignal.AUDIO)));
            assertFalse(controls.containsKey(new Control.Level(1, JackSignal.CONTROL)));
            assertTrue(controls.containsKey(new Control.Level(2, JackSignal.GATE)));
            assertFalse(controls.containsKey(new Control.Output(5)));
            assertTrue(controls.containsKey(new Control.Output(RackSource.GATE_B.origin())));
            assertTrue(controls.containsKey(new Control.GateTap(1)));
            assertTrue(controls.containsKey(new Control.ConverterTap(3)));
            assertFalse(controls.containsKey(new Control.ConverterTap(0)));
            assertEquals(Optional.empty(), RackLayout.hit(controls, 0, size[1] - 1));
        }
    }
}
