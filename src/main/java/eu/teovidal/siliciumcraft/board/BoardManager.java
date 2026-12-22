package eu.teovidal.siliciumcraft.board;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardScheduler;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Cartes en service dans un monde (une dimension). Il y en a un par {@link ServerLevel}, rangé dedans
 * comme le {@code GridManager} ; mais toutes les dimensions avancent ensemble, car elles partagent le
 * budget de calcul du serveur.
 *
 * <p>Un tick se fait en trois temps : toutes les cartes lisent leurs entrées, toutes avancent, toutes
 * publient leurs sorties. Le résultat ne dépend donc pas de l'ordre, et deux cartes en boucle ne
 * changent qu'une fois par tick.
 */
public final class BoardManager {

    private final Set<PcbBlockEntity> members = new LinkedHashSet<>();
    /** Seul celui du monde principal sert. */
    private final BoardScheduler scheduler = new BoardScheduler();

    public static BoardManager get(ServerLevel level) {
        return level.getData(ModAttachments.BOARD_MANAGER);
    }

    public void add(PcbBlockEntity pcb) {
        members.add(pcb);
    }

    public void remove(PcbBlockEntity pcb) {
        members.remove(pcb);
    }

    /** Abonné au bus de jeu : fin de chaque tick du serveur, après tous les mondes. */
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!server.tickRateManager().runsNormally()) {
            return; // « /tick freeze » arrête aussi les cartes
        }
        List<PcbBlockEntity> running = new ArrayList<>();
        List<Board> boards = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (PcbBlockEntity pcb : get(level).members) {
                pcb.prepare().ifPresent(board -> {
                    running.add(pcb);
                    boards.add(board);
                });
            }
        }
        if (running.isEmpty()) {
            return;
        }
        running.forEach(PcbBlockEntity::readInputs);
        BoardStep[] steps = get(server.overworld()).scheduler
                .tick(boards, ServerConfig.BOARD_EVENTS_PER_TICK.get());
        for (int i = 0; i < steps.length; i++) {
            running.get(i).publish(steps[i]);
        }
    }
}
