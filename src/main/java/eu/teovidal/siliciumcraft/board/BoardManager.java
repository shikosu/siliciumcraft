package eu.teovidal.siliciumcraft.board;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.block.BoardHostBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.board.AnalogBoard;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardScheduler;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Cartes en service dans un monde (une dimension). Il y en a un par {@link ServerLevel}, rangé dedans
 * comme le {@code GridManager} ; mais toutes les dimensions avancent ensemble, car elles partagent le
 * budget de calcul du serveur.
 *
 * <p>Un tick se fait en trois temps : toutes les cartes lisent leurs entrées, toutes avancent, toutes
 * publient leurs sorties. Le résultat ne dépend donc pas de l'ordre, et deux cartes en boucle ne
 * changent qu'une fois par tick. Les cartes logiques font les trois temps ici ; les cartes analogiques
 * publient au tick suivant (voir {@link AnalogWorker}).
 */
public final class BoardManager {

    private final Map<BlockPos, BoardHostBlockEntity> members = new LinkedHashMap<>();
    private final SignalNetworks signals = new SignalNetworks(members);
    /** Seuls ceux du monde principal servent. */
    private final BoardScheduler scheduler = new BoardScheduler();
    private final AnalogWorker analog = new AnalogWorker();

    public static BoardManager get(ServerLevel level) {
        return level.getData(ModAttachments.BOARD_MANAGER);
    }

    public void add(BoardHostBlockEntity host) {
        members.put(host.getBlockPos(), host);
        signals.boardChanged(host.getBlockPos());
    }

    public void remove(BoardHostBlockEntity host) {
        if (members.remove(host.getBlockPos(), host)) { // elle a pu être déjà remplacée
            signals.boardChanged(host.getBlockPos());
        }
    }

    /** Une carte a tourné : ses faces ne sont plus au même endroit. */
    public void turned(BoardHostBlockEntity host) {
        signals.boardChanged(host.getBlockPos());
    }

    public SignalNetworks signals() {
        return signals;
    }

    /** Abonné au bus de jeu : fin de chaque tick du serveur, après tous les mondes. */
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.tickRateManager().runsNormally()) { // « /tick freeze » arrête aussi les cartes
            get(server.overworld()).tick(server);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        get(event.getServer().overworld()).analog.stop();
    }

    private void tick(MinecraftServer server) {
        // Copie : publier un signal peut casser un bloc, donc retirer une carte de ces ensembles.
        List<BoardHostBlockEntity> all = new ArrayList<>();
        boolean analogIdle = analog.collect();
        for (ServerLevel level : server.getAllLevels()) {
            BoardManager manager = get(level);
            manager.signals.update(level);
            manager.members.values().forEach(BoardHostBlockEntity::prepare);
            Set<BoardHostBlockEntity> stalled = manager.signals.stalled();
            manager.members.values().forEach(host -> host.setStalled(stalled.contains(host)));
            all.addAll(manager.members.values());
        }
        List<BoardHostBlockEntity> running = new ArrayList<>();
        List<Board> boards = new ArrayList<>();
        List<AnalogWorker.Job> analogJobs = new ArrayList<>();
        for (BoardHostBlockEntity host : all) {
            if (!host.isWorkable() || host.isStalled()) {
                continue;
            }
            Board board = host.board().orElseThrow(); // une carte pas encore compilée est en pause
            host.countTick();
            if (board instanceof AnalogBoard) {
                analogJobs.add(new AnalogWorker.Job(host, board));
            } else {
                running.add(host);
                boards.add(board);
            }
        }

        running.forEach(BoardHostBlockEntity::readInputs);
        if (analogIdle) {
            analog.launch(analogJobs);
        }
        BoardStep[] steps = scheduler.tick(boards, ServerConfig.BOARD_EVENTS_PER_TICK.get());
        for (int i = 0; i < steps.length; i++) {
            running.get(i).publish(boards.get(i), steps[i]);
        }
        for (BoardHostBlockEntity host : all) {
            if (!host.isRemoved() && host.mustShutDown()) {
                host.shutDown();
            }
        }
    }
}
