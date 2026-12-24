package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.engine.VoiceFactory;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import org.junit.jupiter.api.Test;

class RackStateTest {

    private static final int VCO = 0;
    private static final int VCF = 1;
    private static final int VCA = 2;
    private static final int ADSR = 3;
    private static final int DAC = 4;
    private static final int FREE = 5;

    private static Part pot(String ref, double position) {
        return new Part("potentiometer", 0, 0, Orientation.R0, ref, Map.of("position", position));
    }

    /** Un module de chaque sorte dans les cinq premiers emplacements ; chacun a cinq potentiomètres. */
    private static RackState rack() {
        SchematicDesign design = SchematicDesign.EMPTY.withParts(List.of(pot("RV10", 0.9), pot("RV2", 0.2),
                pot("RV1", 0.1), pot("RV3", 0.3), pot("RV4", 0.4)));
        RackState state = RackState.empty();
        List<AudioModule> modules = AudioSamples.modules();
        for (int slot = 0; slot < modules.size(); slot++) {
            state = state.withModule(slot, Optional.of(new RackModule(modules.get(slot), design)));
        }
        return state;
    }

    private static RackState after(RackState state, RackEdit... edits) {
        for (RackEdit edit : edits) {
            state = state.edit(edit).orElseThrow(() -> new AssertionError("refusé : " + edit));
        }
        return state;
    }

    @Test
    void aModuleHasTheInputsOfItsVoice() {
        for (AudioModule module : AudioSamples.modules()) {
            assertEquals(VoiceFactory.create(module).inputs(), new RackModule(module, SchematicDesign.EMPTY).inputs(),
                    module.getClass().getSimpleName());
        }
    }

    @Test
    void aCableReplacesTheOneInTheInput() {
        RackState state = after(rack(), new RackEdit.Plug(VCO, VCF, JackSignal.AUDIO),
                new RackEdit.Plug(VCA, VCF, JackSignal.AUDIO), new RackEdit.Plug(VCO, VCA, JackSignal.AUDIO));
        assertEquals(OptionalInt.of(VCA), state.settings().source(VCF, JackSignal.AUDIO));
        assertEquals(OptionalInt.of(VCO), state.settings().source(VCA, JackSignal.AUDIO));
        assertEquals(2, state.settings().cables().size());
        assertTrue(after(state, new RackEdit.Unplug(VCF, JackSignal.AUDIO)).settings()
                .source(VCF, JackSignal.AUDIO).isEmpty());
    }

    @Test
    void aCabledInputHasNoKnob() {
        RackEdit turn = new RackEdit.SetLevel(VCA, JackSignal.CONTROL, 3.0);
        RackState turned = after(rack(), turn);
        assertEquals(3.0, turned.settings().levelV(VCA, JackSignal.CONTROL));
        RackState cabled = after(turned, new RackEdit.Plug(ADSR, VCA, JackSignal.CONTROL));
        assertEquals(0.0, cabled.settings().levelV(VCA, JackSignal.CONTROL));
        assertTrue(cabled.edit(turn).isEmpty());
    }

    @Test
    void refusesWhatDoesNotExist() {
        RackState state = rack();
        for (RackEdit edit : List.of(
                new RackEdit.Plug(FREE, VCF, JackSignal.AUDIO), new RackEdit.Plug(VCO, FREE, JackSignal.AUDIO),
                new RackEdit.Plug(VCO, VCF, JackSignal.GATE), new RackEdit.Plug(-1, VCF, JackSignal.AUDIO),
                new RackEdit.Plug(VCO, 8, JackSignal.AUDIO), new RackEdit.Plug(VCO, DAC, JackSignal.PITCH),
                new RackEdit.PlugOutput(FREE), new RackEdit.PlugOutput(-2), new RackEdit.PlugOutput(100),
                new RackEdit.SetLevel(VCF, JackSignal.AUDIO, 1.0), new RackEdit.SetLevel(VCO, JackSignal.PITCH, 5.1),
                new RackEdit.SetLevel(VCO, JackSignal.PITCH, Double.NaN),
                new RackEdit.SetLevel(VCA, JackSignal.CONTROL, -0.1),
                new RackEdit.SetLevel(ADSR, JackSignal.GATE, 2.0), new RackEdit.TurnPot(VCO, 4, 0.5),
                new RackEdit.TurnPot(VCO, -1, 0.5), new RackEdit.TurnPot(VCO, 0, Double.NaN),
                new RackEdit.TurnPot(FREE, 0, 0.5), new RackEdit.SetVolume(1.1),
                new RackEdit.SetVolume(Double.NaN))) {
            assertTrue(state.edit(edit).isEmpty(), () -> "accepté : " + edit);
        }
    }

    @Test
    void removingAModuleRemovesWhatWasOnIt() {
        RackState state = after(rack(), new RackEdit.Plug(VCO, VCF, JackSignal.AUDIO),
                new RackEdit.Plug(VCF, VCA, JackSignal.AUDIO), new RackEdit.Plug(ADSR, VCA, JackSignal.CONTROL),
                new RackEdit.SetLevel(VCF, JackSignal.CONTROL, 2.0), new RackEdit.TurnPot(VCF, 1, 0.7),
                new RackEdit.PlugOutput(VCF), new RackEdit.SetVolume(0.8));
        RackState without = state.withModule(VCF, Optional.empty());
        assertEquals(new RackSettings(List.of(new RackSettings.Cable(ADSR, VCA, JackSignal.CONTROL)), List.of(),
                List.of(), RackSettings.NO_OUTPUT, 0.8), without.settings());
    }

    @Test
    void ignoresSavedSettingsOfMissingModules() {
        RackSettings saved = after(rack(), new RackEdit.Plug(VCO, VCF, JackSignal.AUDIO),
                new RackEdit.PlugOutput(VCF), new RackEdit.SetVolume(0.3)).settings();
        RackState loaded = new RackState(RackState.empty().modules(), saved);
        assertEquals(List.of(), loaded.settings().cables());
        assertEquals(RackSettings.NO_OUTPUT, loaded.settings().outputSlot());
        assertEquals(0.3, loaded.settings().volume());
    }

    @Test
    void potentiometersAreSortedByReferenceAndLimited() {
        RackState state = after(rack(), new RackEdit.TurnPot(VCO, 1, 0.75), new RackEdit.TurnPot(VCO, 1, 0.8));
        assertEquals(List.of(0.1, 0.8, 0.3, 0.4), state.positions(VCO));
        SchematicDesign turned = state.modules().get(VCO).orElseThrow().turned(state.positions(VCO));
        List<Double> drawn = new ArrayList<>();
        turned.parts().forEach(part -> drawn.add(part.value(ComponentCatalog.POSITION)));
        assertEquals(List.of(0.9, 0.8, 0.1, 0.3, 0.4), drawn, "l'ordre des composants ne change pas");
    }

    @Test
    void aRackCanBeOverloaded() {
        assertEquals(0.05 + 0.02 + 0.1 + 0.001 + 0.01, rack().powerW(), 1.0e-12);
        assertFalse(rack().isOverloaded());
        AudioModule.Oscillator sample = (AudioModule.Oscillator) AudioSamples.modules().getFirst();
        RackModule hungry = new RackModule(new AudioModule.Oscillator(sample.notes(), sample.wave(), 12.5),
                SchematicDesign.EMPTY);
        assertTrue(rack().withModule(FREE, Optional.of(hungry)).isOverloaded());
    }

    @Test
    void settingsRefuseTwoSourcesForOneInput() {
        RackSettings.Cable cable = new RackSettings.Cable(VCO, VCF, JackSignal.CONTROL);
        assertThrows(IllegalArgumentException.class, () -> new RackSettings(
                List.of(cable, new RackSettings.Cable(VCA, VCF, JackSignal.CONTROL)), List.of(), List.of(), 0, 0.5));
        assertThrows(IllegalArgumentException.class, () -> new RackSettings(List.of(cable),
                List.of(new RackSettings.Level(VCF, JackSignal.CONTROL, 1.0)), List.of(), 0, 0.5));
    }

    /** −0,0 et 0,0 sont égaux pour le calcul, mais pas pour un record : alterner compterait comme un changement. */
    @Test
    void minusZeroChangesNothing() {
        RackState closed = after(rack(), new RackEdit.SetLevel(ADSR, JackSignal.GATE, 0.0));
        assertEquals(closed.settings(), after(closed, new RackEdit.SetLevel(ADSR, JackSignal.GATE, -0.0)).settings());
    }
}
