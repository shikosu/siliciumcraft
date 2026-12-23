package eu.teovidal.siliciumcraft.design;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * État d'une carte dans la sauvegarde. Une suite de signaux est écrite comme un texte (« 01X0Z ») :
 * lisible avec {@code /data}, et bien compressée avec le chunk.
 */
public final class BoardStateTag {

    /** Tensions des condensateurs et courants des bobines d'une carte analogique. */
    private static final String ANALOG = "analog";
    private static final String SOURCES = "sources";
    private static final String TARGETS = "targets";
    private static final String CLOCKS = "clocks";
    private static final String DELAYS_PS = "change_delays_ps";
    private static final String CHANGED = "change_sources";
    private static final String VALUES = "change_values";

    private BoardStateTag() {
        // Classe utilitaire : pas d'instance.
    }

    public static CompoundTag write(BoardState state) {
        return switch (state) {
            case BoardState.Logic logic -> writeSimulator(logic.simulator());
            case BoardState.Analog analog -> writeValues(analog.values());
        };
    }

    private static CompoundTag writeValues(List<Double> values) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        values.forEach(value -> list.add(DoubleTag.valueOf(value)));
        tag.put(ANALOG, list);
        return tag;
    }

    private static BoardState readValues(ListTag list) {
        List<Double> values = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            values.add(list.getDouble(i));
        }
        return new BoardState.Analog(values);
    }

    private static CompoundTag writeSimulator(SimulatorState state) {
        CompoundTag tag = new CompoundTag();
        tag.putString(SOURCES, text(state.sources()));
        tag.putString(TARGETS, text(state.targets()));
        tag.putString(CLOCKS, text(state.previousClocks()));
        List<SimulatorState.Change> changes = state.changes();
        tag.putLongArray(DELAYS_PS, changes.stream().mapToLong(SimulatorState.Change::delayPs).toArray());
        tag.putIntArray(CHANGED, changes.stream().mapToInt(SimulatorState.Change::source).toArray());
        tag.putString(VALUES, text(changes.stream().map(SimulatorState.Change::value).toList()));
        return tag;
    }

    /** @throws IllegalArgumentException si l'état est abîmé */
    public static BoardState read(CompoundTag tag) {
        if (tag.contains(ANALOG)) {
            return readValues(tag.getList(ANALOG, Tag.TAG_DOUBLE));
        }
        long[] delaysPs = tag.getLongArray(DELAYS_PS);
        int[] sources = tag.getIntArray(CHANGED);
        List<Signal> values = signals(tag.getString(VALUES));
        if (sources.length != delaysPs.length || values.size() != delaysPs.length) {
            throw new IllegalArgumentException("Listes de changements de tailles différentes");
        }
        List<SimulatorState.Change> changes = new ArrayList<>();
        for (int i = 0; i < delaysPs.length; i++) {
            changes.add(new SimulatorState.Change(delaysPs[i], sources[i], values.get(i)));
        }
        return new BoardState.Logic(new SimulatorState(signals(tag.getString(SOURCES)),
                signals(tag.getString(TARGETS)), signals(tag.getString(CLOCKS)), changes));
    }

    private static String text(List<Signal> signals) {
        StringBuilder text = new StringBuilder(signals.size());
        signals.forEach(text::append);
        return text.toString();
    }

    private static List<Signal> signals(String text) {
        List<Signal> signals = new ArrayList<>(text.length());
        for (int i = 0; i < text.length(); i++) {
            signals.add(switch (text.charAt(i)) {
                case '0' -> Signal.LOW;
                case '1' -> Signal.HIGH;
                case 'X' -> Signal.X;
                case 'Z' -> Signal.Z;
                default -> throw new IllegalArgumentException("Signal inconnu : " + text.charAt(i));
            });
        }
        return signals;
    }
}
