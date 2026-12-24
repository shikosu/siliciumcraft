package eu.teovidal.siliciumcraft.design;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation des réglages d'un rack (disque et réseau) et des gestes sur sa façade (réseau).
 */
public final class RackCodecs {

    private static final Codec<JackSignal> SIGNAL = CheckedCodecs.enumByName(JackSignal.class);

    private static final Codec<RackSettings.Cable> CABLE = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.INT.fieldOf("from").forGetter(RackSettings.Cable::from),
                    Codec.INT.fieldOf("to").forGetter(RackSettings.Cable::to),
                    SIGNAL.fieldOf("input").forGetter(RackSettings.Cable::input)
            ).apply(instance, RackSettings.Cable::new)));

    private static final Codec<RackSettings.Level> LEVEL = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.INT.fieldOf("slot").forGetter(RackSettings.Level::slot),
                    SIGNAL.fieldOf("input").forGetter(RackSettings.Level::input),
                    Codec.DOUBLE.fieldOf("volts").forGetter(RackSettings.Level::volts)
            ).apply(instance, RackSettings.Level::new)));

    private static final Codec<RackSettings.Pot> POT = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.INT.fieldOf("slot").forGetter(RackSettings.Pot::slot),
                    Codec.INT.fieldOf("index").forGetter(RackSettings.Pot::index),
                    Codec.DOUBLE.fieldOf("position").forGetter(RackSettings.Pot::position)
            ).apply(instance, RackSettings.Pot::new)));

    private static final Codec<BusTaps> TAPS = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    list(Codec.INT, RackSettings.SLOTS).fieldOf("converters").forGetter(BusTaps::converters),
                    list(Codec.INT, BusTaps.GATES).fieldOf("gates").forGetter(BusTaps::gates)
            ).apply(instance, BusTaps::new)));

    /** Réglages d'un rack. Un champ absent prend la valeur d'un rack neuf. */
    public static final Codec<RackSettings> SETTINGS = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    list(CABLE, RackSettings.MAX_INPUTS).optionalFieldOf("cables", List.of())
                            .forGetter(RackSettings::cables),
                    list(LEVEL, RackSettings.MAX_INPUTS).optionalFieldOf("levels", List.of())
                            .forGetter(RackSettings::levels),
                    list(POT, RackSettings.MAX_POTS).optionalFieldOf("pots", List.of())
                            .forGetter(RackSettings::pots),
                    TAPS.optionalFieldOf("taps", BusTaps.INITIAL).forGetter(RackSettings::taps),
                    Codec.INT.optionalFieldOf("output", RackSettings.NO_OUTPUT).forGetter(RackSettings::outputSlot),
                    Codec.DOUBLE.optionalFieldOf("volume", RackSettings.EMPTY.volume())
                            .forGetter(RackSettings::volume)
            ).apply(instance, RackSettings::new)));

    private static <T> Codec<List<T>> list(Codec<T> element, int max) {
        return element.listOf(0, max);
    }

    // ---- Réseau -----------------------------------------------------------------------------------------

    private static final StreamCodec<ByteBuf, JackSignal> SIGNAL_STREAM = CheckedCodecs.enumStream(JackSignal.class);
    /** Un rang tient sur un octet ; {@link RackSettings#NO_OUTPUT} aussi. */
    private static final StreamCodec<ByteBuf, Integer> INDEX_STREAM =
            ByteBufCodecs.BYTE.map(Byte::intValue, Integer::byteValue);

    private static final StreamCodec<ByteBuf, RackEdit.Plug> PLUG = StreamCodec.composite(
            INDEX_STREAM, RackEdit.Plug::from, INDEX_STREAM, RackEdit.Plug::to,
            SIGNAL_STREAM, RackEdit.Plug::input, RackEdit.Plug::new);
    private static final StreamCodec<ByteBuf, RackEdit.Unplug> UNPLUG = StreamCodec.composite(
            INDEX_STREAM, RackEdit.Unplug::to, SIGNAL_STREAM, RackEdit.Unplug::input, RackEdit.Unplug::new);
    private static final StreamCodec<ByteBuf, RackEdit.PlugOutput> PLUG_OUTPUT =
            INDEX_STREAM.map(RackEdit.PlugOutput::new, RackEdit.PlugOutput::from);
    private static final StreamCodec<ByteBuf, RackEdit.SetLevel> SET_LEVEL = StreamCodec.composite(
            INDEX_STREAM, RackEdit.SetLevel::slot, SIGNAL_STREAM, RackEdit.SetLevel::input,
            ByteBufCodecs.DOUBLE, RackEdit.SetLevel::volts, RackEdit.SetLevel::new);
    private static final StreamCodec<ByteBuf, RackEdit.TurnPot> TURN_POT = StreamCodec.composite(
            INDEX_STREAM, RackEdit.TurnPot::slot, INDEX_STREAM, RackEdit.TurnPot::index,
            ByteBufCodecs.DOUBLE, RackEdit.TurnPot::position, RackEdit.TurnPot::new);
    private static final StreamCodec<ByteBuf, RackEdit.SetVolume> SET_VOLUME =
            ByteBufCodecs.DOUBLE.map(RackEdit.SetVolume::new, RackEdit.SetVolume::volume);
    private static final StreamCodec<ByteBuf, RackEdit.TapConverter> TAP_CONVERTER = StreamCodec.composite(
            INDEX_STREAM, RackEdit.TapConverter::slot, INDEX_STREAM, RackEdit.TapConverter::firstRank,
            RackEdit.TapConverter::new);
    private static final StreamCodec<ByteBuf, RackEdit.TapGate> TAP_GATE = StreamCodec.composite(
            INDEX_STREAM, RackEdit.TapGate::gate, INDEX_STREAM, RackEdit.TapGate::rank, RackEdit.TapGate::new);

    private static final StreamCodec<ByteBuf, RackSettings.Cable> CABLE_STREAM = StreamCodec.composite(
            INDEX_STREAM, RackSettings.Cable::from, INDEX_STREAM, RackSettings.Cable::to,
            SIGNAL_STREAM, RackSettings.Cable::input, RackSettings.Cable::new);
    private static final StreamCodec<ByteBuf, RackSettings.Level> LEVEL_STREAM = StreamCodec.composite(
            INDEX_STREAM, RackSettings.Level::slot, SIGNAL_STREAM, RackSettings.Level::input,
            ByteBufCodecs.DOUBLE, RackSettings.Level::volts, RackSettings.Level::new);
    private static final StreamCodec<ByteBuf, RackSettings.Pot> POT_STREAM = StreamCodec.composite(
            INDEX_STREAM, RackSettings.Pot::slot, INDEX_STREAM, RackSettings.Pot::index,
            ByteBufCodecs.DOUBLE, RackSettings.Pot::position, RackSettings.Pot::new);

    private static final StreamCodec<ByteBuf, BusTaps> TAPS_STREAM = StreamCodec.composite(
            INDEX_STREAM.apply(ByteBufCodecs.list(RackSettings.SLOTS)), BusTaps::converters,
            INDEX_STREAM.apply(ByteBufCodecs.list(BusTaps.GATES)), BusTaps::gates, BusTaps::new);

    /** Tous les réglages d'un rack : moins de 1 Ko. */
    public static final StreamCodec<ByteBuf, RackSettings> SETTINGS_STREAM = StreamCodec.composite(
            CABLE_STREAM.apply(ByteBufCodecs.list(RackSettings.MAX_INPUTS)), RackSettings::cables,
            LEVEL_STREAM.apply(ByteBufCodecs.list(RackSettings.MAX_INPUTS)), RackSettings::levels,
            POT_STREAM.apply(ByteBufCodecs.list(RackSettings.MAX_POTS)), RackSettings::pots,
            TAPS_STREAM, RackSettings::taps,
            INDEX_STREAM, RackSettings::outputSlot,
            ByteBufCodecs.DOUBLE, RackSettings::volume,
            RackSettings::new);

    /** Un geste : un octet pour sa sorte, puis ses valeurs. {@code RackState.edit} vérifie s'il est possible. */
    public static final StreamCodec<ByteBuf, RackEdit> EDIT = StreamCodec.of((buffer, edit) -> {
        switch (edit) {
            case RackEdit.Plug plug -> PLUG.encode(buffer.writeByte(0), plug);
            case RackEdit.Unplug unplug -> UNPLUG.encode(buffer.writeByte(1), unplug);
            case RackEdit.PlugOutput plug -> PLUG_OUTPUT.encode(buffer.writeByte(2), plug);
            case RackEdit.SetLevel set -> SET_LEVEL.encode(buffer.writeByte(3), set);
            case RackEdit.TurnPot turn -> TURN_POT.encode(buffer.writeByte(4), turn);
            case RackEdit.SetVolume set -> SET_VOLUME.encode(buffer.writeByte(5), set);
            case RackEdit.TapConverter tap -> TAP_CONVERTER.encode(buffer.writeByte(6), tap);
            case RackEdit.TapGate tap -> TAP_GATE.encode(buffer.writeByte(7), tap);
        }
    }, buffer -> {
        byte kind = buffer.readByte();
        return switch (kind) {
            case 0 -> PLUG.decode(buffer);
            case 1 -> UNPLUG.decode(buffer);
            case 2 -> PLUG_OUTPUT.decode(buffer);
            case 3 -> SET_LEVEL.decode(buffer);
            case 4 -> TURN_POT.decode(buffer);
            case 5 -> SET_VOLUME.decode(buffer);
            case 6 -> TAP_CONVERTER.decode(buffer);
            case 7 -> TAP_GATE.decode(buffer);
            default -> throw new DecoderException("geste inconnu : " + kind);
        };
    });

    public static final StreamCodec<ByteBuf, BusWord> BUS_WORD = StreamCodec.composite(
            ByteBufCodecs.INT, BusWord::low, ByteBufCodecs.INT, BusWord::high, ByteBufCodecs.INT, BusWord::unknown,
            BusWord::new);

    /** Une note tient sur un octet ; hors du clavier, le paquet est refusé. */
    public static final StreamCodec<ByteBuf, RackSignals.Key> KEY = CheckedCodecs.guarded(StreamCodec.composite(
            INDEX_STREAM, RackSignals.Key::semitone, ByteBufCodecs.BOOL, RackSignals.Key::open, RackSignals.Key::new));

    private RackCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
