package eu.teovidal.siliciumcraft.network;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → client : l'état d'une carte posée.
 *
 * @param state    ce qu'elle fait
 * @param name     nom de son plan ; vide sans circuit ou sans nom
 * @param defect   pourquoi le plan est refusé
 * @param supplyV  tension du réseau, en volts
 * @param currentA courant pris au réseau, en ampères
 * @param powerW   puissance des circuits, en watts, sans la perte du régulateur
 * @param speed    durée simulée / durée demandée, de 0 à 1
 * @param slowdown ralenti réglé
 * @param ports    entrées et sorties, avec leur valeur
 * @param supply   alimentation montée sur la carte
 * @param warmth   chauffe des tubes, de 0 à 1 ; négatif sans tube en marche
 * @param burnt    composants partis en fumée depuis sa fabrication
 * @param lux      lumière mesurée ; vide sans photorésistance
 * @param celsius  température mesurée ; vide sans thermistance
 */
public record BoardStatusPayload(BlockPos pos, BoardStatus.State state, String name,
                                 Optional<ErcIssue> defect, double supplyV, double currentA, double powerW,
                                 double speed, long slowdown, List<Port> ports, BoardSupply supply,
                                 double warmth, List<BurntPart> burnt,
                                 Optional<Double> lux, Optional<Double> celsius)
        implements CustomPacketPayload {

    /** Une carte a 5 faces de 32 conducteurs, et chacun porte au plus une entrée et une sortie. */
    static final int MAX_PORTS = 2 * PinSlot.CONDUCTORS * BoardFace.values().length;

    /** Pas de signal de redstone à montrer sur ce port. */
    public static final int NO_REDSTONE = -1;

    /**
     * @param bus      ce que la carte pilote ou lit sur la face du port ; vide pour une entrée qui ne
     *                 touche aucun bus, ou si la carte n'est pas prête
     * @param redstone signal de 0 à 15 lu ou émis au rang 0, sinon {@link #NO_REDSTONE}
     */
    public record Port(BoardPort port, PinSlot slot, Optional<BusWord> bus, int redstone) {
    }

    public static final Type<BoardStatusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "board_status"));

    private static final StreamCodec<ByteBuf, BusWord> BUS = StreamCodec.composite(
            ByteBufCodecs.INT, BusWord::low,
            ByteBufCodecs.INT, BusWord::high,
            ByteBufCodecs.INT, BusWord::unknown,
            BusWord::new);

    private static final StreamCodec<ByteBuf, BoardPort> BOARD_PORT = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(LogicLimits.MAX_REF_LENGTH), BoardPort::name,
            ByteBufCodecs.VAR_INT, BoardPort::width,
            ByteBufCodecs.BOOL, BoardPort::input,
            BoardPort::new);

    private static final StreamCodec<ByteBuf, PinSlot> SLOT = CheckedCodecs.guarded(StreamCodec.composite(
            CheckedCodecs.enumStream(BoardFace.class), PinSlot::face,
            ByteBufCodecs.VAR_INT, PinSlot::firstRank,
            PinSlot::new));

    private static final StreamCodec<ByteBuf, Port> PORT = StreamCodec.composite(
            BOARD_PORT, Port::port,
            SLOT, Port::slot,
            ByteBufCodecs.optional(BUS), Port::bus,
            ByteBufCodecs.VAR_INT, Port::redstone,
            Port::new);

    private static final StreamCodec<ByteBuf, List<Port>> PORTS = PORT.apply(ByteBufCodecs.list(MAX_PORTS));
    private static final StreamCodec<ByteBuf, String> NAME =
            ByteBufCodecs.stringUtf8(LogicLimits.MAX_NAME_LENGTH);
    private static final StreamCodec<ByteBuf, BoardStatus.State> STATE =
            CheckedCodecs.enumStream(BoardStatus.State.class);

    private static final StreamCodec<ByteBuf, BoardSupply> SUPPLY =
            CheckedCodecs.enumStream(BoardSupply.class);

    private static final StreamCodec<ByteBuf, Optional<Double>> MEASURE =
            ByteBufCodecs.optional(ByteBufCodecs.DOUBLE);

    /** Trop de champs pour {@code StreamCodec.composite} : on les écrit et relit dans le même ordre. */
    public static final StreamCodec<ByteBuf, BoardStatusPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, status) -> {
                BlockPos.STREAM_CODEC.encode(buffer, status.pos);
                STATE.encode(buffer, status.state);
                NAME.encode(buffer, status.name);
                SchematicCodecs.ISSUES_STREAM.encode(buffer, status.defect.stream().toList());
                buffer.writeDouble(status.supplyV);
                buffer.writeDouble(status.currentA);
                buffer.writeDouble(status.powerW);
                buffer.writeDouble(status.speed);
                ByteBufCodecs.VAR_LONG.encode(buffer, status.slowdown);
                PORTS.encode(buffer, status.ports);
                SUPPLY.encode(buffer, status.supply);
                buffer.writeDouble(status.warmth);
                BurntPart.STREAM_CODEC.encode(buffer, status.burnt);
                MEASURE.encode(buffer, status.lux);
                MEASURE.encode(buffer, status.celsius);
            },
            // Java évalue les arguments de gauche à droite : c'est l'ordre de lecture.
            buffer -> new BoardStatusPayload(BlockPos.STREAM_CODEC.decode(buffer), STATE.decode(buffer),
                    NAME.decode(buffer), SchematicCodecs.ISSUES_STREAM.decode(buffer).stream().findFirst(),
                    buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                    ByteBufCodecs.VAR_LONG.decode(buffer), PORTS.decode(buffer), SUPPLY.decode(buffer),
                    buffer.readDouble(), BurntPart.STREAM_CODEC.decode(buffer), MEASURE.decode(buffer),
                    MEASURE.decode(buffer)));

    public BoardStatusPayload {
        defect = defect.flatMap(issue -> SchematicCodecs.truncated(List.of(issue)).stream().findFirst());
        ports = List.copyOf(ports);
        burnt = List.copyOf(burnt);
    }

    @Override
    public Type<BoardStatusPayload> type() {
        return TYPE;
    }
}
