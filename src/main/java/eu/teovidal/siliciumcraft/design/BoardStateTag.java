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
    /** Échauffement de ses composants. */
    private static final String HEATS = "heats";
    /** États mécaniques et thermiques (relais, tubes) ; absent s'il n'y en a pas. */
    private static final String MEMORY = "memory";
    private static final String SOURCES = "sources";
    private static final String TARGETS = "targets";
    private static final String CLOCKS = "clocks";
    private static final String DELAYS_PS = "change_delays_ps";
    private static final String CHANGED = "change_sources";
    private static final String VALUES = "change_values";
    private static final String QUARTZ_DELAYS_PS = "quartz_delays_ps";
    private static final String QUARTZ_LEVELS = "quartz_levels";

    private BoardStateTag() {
        // Classe utilitaire : pas d'instance.
    }

    public static CompoundTag write(BoardState state) {
        return switch (state) {
            case BoardState.Logic logic -> {
                CompoundTag tag = writeSimulator(logic.simulator());
                if (!logic.quartz().isEmpty()) {
                    tag.putLongArray(QUARTZ_DELAYS_PS,
                            logic.quartz().stream().mapToLong(BoardState.Phase::delayPs).toArray());
                    tag.putString(QUARTZ_LEVELS,
                            text(logic.quartz().stream().map(phase -> Signal.of(phase.high())).toList()));
                }
                yield tag;
            }
            case BoardState.Computer computer -> ComputerStateTag.write(computer.computer());
            case BoardState.Analog analog -> {
                CompoundTag tag = new CompoundTag();
                tag.put(ANALOG, doubles(analog.values()));
                tag.put(HEATS, doubles(analog.heats()));
                if (!analog.memory().isEmpty()) {
                    tag.put(MEMORY, doubles(analog.memory()));
                }
                yield tag;
            }
        };
    }

    private static ListTag doubles(List<Double> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(DoubleTag.valueOf(value)));
        return list;
    }

    private static List<Double> doubles(ListTag list) {
        List<Double> values = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            values.add(list.getDouble(i));
        }
        return values;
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
            return new BoardState.Analog(doubles(tag.getList(ANALOG, Tag.TAG_DOUBLE)),
                    doubles(tag.getList(HEATS, Tag.TAG_DOUBLE)),
                    doubles(tag.getList(MEMORY, Tag.TAG_DOUBLE)));
        }
        if (ComputerStateTag.isComputer(tag)) {
            return new BoardState.Computer(ComputerStateTag.read(tag));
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
                signals(tag.getString(TARGETS)), signals(tag.getString(CLOCKS)), changes), phases(tag));
    }

    private static List<BoardState.Phase> phases(CompoundTag tag) {
        long[] delaysPs = tag.getLongArray(QUARTZ_DELAYS_PS);
        List<Signal> levels = signals(tag.getString(QUARTZ_LEVELS));
        if (levels.size() != delaysPs.length) {
            throw new IllegalArgumentException("Listes de quartz de tailles différentes");
        }
        List<BoardState.Phase> phases = new ArrayList<>();
        for (int i = 0; i < delaysPs.length; i++) {
            phases.add(new BoardState.Phase(levels.get(i) == Signal.HIGH, delaysPs[i]));
        }
        return phases;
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
