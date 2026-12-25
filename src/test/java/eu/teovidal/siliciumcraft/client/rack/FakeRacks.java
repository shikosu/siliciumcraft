package eu.teovidal.siliciumcraft.client.rack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.core.BlockPos;

/** Faux rack, sans bloc : un module de chaque sorte, et autant de potentiomètres qu'on veut. */
public final class FakeRacks implements AudioRackView {

    /** Rangs dans {@link AudioSamples#modules}. */
    public static final int VCO = 0;
    public static final int VCF = 1;
    public static final int VCA = 2;
    public static final int ADSR = 3;
    public static final int DAC = 4;
    public static final int KICK = 5;

    private RackState state;

    public FakeRacks(RackState state) {
        this.state = state;
    }

    public static RackModule module(int kind, String name, int pots) {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < pots; i++) {
            Part part = new Part("potentiometer", 8 * i, 0, Orientation.R0, "RV" + (i + 1), Map.of());
            parts.add(part.withValue(ComponentCatalog.POSITION, 0.25 * (i + 1)));
        }
        return new RackModule(AudioSamples.modules().get(kind),
                new SchematicDesign(name, SchematicDesign.EMPTY.family(), parts, List.of(), List.of()));
    }

    /** @return un rack avec ces modules dans les premiers emplacements */
    public static RackState rack(RackModule... modules) {
        RackState rack = RackState.empty();
        for (int slot = 0; slot < modules.length; slot++) {
            rack = rack.withModule(slot, Optional.of(modules[slot]));
        }
        return rack;
    }

    @Override
    public RackState state() {
        return state;
    }

    @Override
    public boolean isPlaying() {
        return !state.isOverloaded();
    }

    @Override
    public List<BlockPos> speakers() {
        return List.of(BlockPos.ZERO);
    }

    private RackSignals signals = RackSignals.NONE;

    @Override
    public RackSignals signals() {
        return signals;
    }

    @Override
    public void receive(RackSignals received) {
        signals = received;
    }

    @Override
    public Optional<BlockPos> keyboard() {
        return Optional.empty();
    }

    @Override
    public void apply(RackEdit edit) {
        state.edit(edit).ifPresent(next -> state = next);
    }
}
