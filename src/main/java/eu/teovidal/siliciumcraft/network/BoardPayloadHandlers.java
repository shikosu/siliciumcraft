package eu.teovidal.siliciumcraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Réception des paquets de l'écran d'une carte posée. Une demande qui ne passe pas les vérifications
 * reste sans réponse.
 */
public final class BoardPayloadHandlers {

    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    private static final double REACH_MARGIN = 4.0;

    private BoardPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void watch(WatchBoardPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            watch(player, payload).ifPresent(status -> PacketDistributor.sendToPlayer(player, status));
        }
    }

    static void setSlowdown(SetSlowdownPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            setSlowdown(player, payload).ifPresent(status -> PacketDistributor.sendToPlayer(player, status));
        }
    }

    /** @return l'état de la carte ; vide si le joueur ne peut pas la consulter */
    public static Optional<BoardStatusPayload> watch(ServerPlayer player, WatchBoardPayload payload) {
        return board(player, payload.pos()).map(BoardPayloadHandlers::status);
    }

    /** Règle le ralenti, borné par la carte. @return son nouvel état ; vide si la demande est refusée */
    public static Optional<BoardStatusPayload> setSlowdown(ServerPlayer player, SetSlowdownPayload payload) {
        return board(player, payload.pos()).map(pcb -> {
            pcb.setSlowdown(payload.factor());
            return status(pcb);
        });
    }

    private static Optional<PcbBlockEntity> board(ServerPlayer player, BlockPos pos) {
        Level level = player.level();
        // La portée et le chunk d'abord : lire un bloc d'un chunk absent le ferait charger.
        if (!player.isAlive() || player.isSpectator() || !player.canInteractWithBlock(pos, REACH_MARGIN)
                || !level.isLoaded(pos) || !level.getBlockState(pos).is(ModBlocks.PCB)) {
            return Optional.empty();
        }
        return level.getBlockEntity(pos) instanceof PcbBlockEntity pcb ? Optional.of(pcb) : Optional.empty();
    }

    /** Ne lit jamais la carte simulée elle-même : elle peut être en plein calcul sur un autre fil. */
    private static BoardStatusPayload status(PcbBlockEntity pcb) {
        Optional<BoardDesign> design = pcb.design();
        BoardStatus.State state = BoardStatus.state(design.isPresent(), pcb.defect().isPresent(),
                pcb.voltageV(), pcb.activity(), pcb.supply());
        List<BoardStatusPayload.Port> ports = new ArrayList<>();
        design.ifPresent(plan -> plan.ports().forEach(port ->
                ports.add(port(pcb, port, plan.pinout().slots().get(port.name())))));
        return new BoardStatusPayload(pcb.getBlockPos(), state, design.map(BoardDesign::name).orElse(""),
                pcb.defect(), pcb.voltageV(), Math.abs(pcb.currentA()),
                state.isRunning() ? pcb.powerW() : 0.0, state.isRunning() ? pcb.speed() : 1.0,
                pcb.slowdown(), ports, pcb.supply(), state.isRunning() ? pcb.warmth() : -1.0, pcb.burntParts(),
                state.isRunning() ? pcb.sensedLux() : Optional.empty(),
                state.isRunning() ? pcb.sensedCelsius() : Optional.empty());
    }

    private static BoardStatusPayload.Port port(PcbBlockEntity pcb, BoardPort port, PinSlot slot) {
        BoardFace face = slot.face();
        Optional<BusWord> bus = port.input() ? pcb.busIn(face)
                : pcb.board().map(running -> pcb.busOut(face));
        // Une entrée reliée à un bus ne lit pas la redstone.
        boolean redstone = slot.firstRank() == 0 && !(port.input() && bus.isPresent());
        return new BoardStatusPayload.Port(port, slot, bus, !redstone ? BoardStatusPayload.NO_REDSTONE
                : port.input() ? pcb.redstoneIn(face) : pcb.redstoneOut(face));
    }
}
