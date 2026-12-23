package eu.teovidal.siliciumcraft.board;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.board.AnalogBoard;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardScheduler;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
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

    private final Set<PcbBlockEntity> members = new LinkedHashSet<>();
    /** Seuls ceux du monde principal servent. */
    private final BoardScheduler scheduler = new BoardScheduler();
    private final AnalogWorker analog = new AnalogWorker();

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
        if (server.tickRateManager().runsNormally()) { // « /tick freeze » arrête aussi les cartes
            get(server.overworld()).tick(server);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        get(event.getServer().overworld()).analog.stop();
    }

    private void tick(MinecraftServer server) {
        // Copie : publier un signal peut casser un bloc, donc retirer une carte de ces ensembles.
        List<PcbBlockEntity> all = new ArrayList<>();
        server.getAllLevels().forEach(level -> all.addAll(get(level).members));

        boolean analogIdle = analog.collect();
        List<PcbBlockEntity> running = new ArrayList<>();
        List<Board> boards = new ArrayList<>();
        List<AnalogWorker.Job> analogJobs = new ArrayList<>();
        for (PcbBlockEntity pcb : all) {
            Optional<Board> board = pcb.isRemoved() ? Optional.empty() : pcb.prepare();
            if (board.isEmpty()) {
                continue;
            }
            pcb.countTick();
            if (board.get() instanceof AnalogBoard) {
                analogJobs.add(new AnalogWorker.Job(pcb, board.get()));
            } else {
                running.add(pcb);
                boards.add(board.get());
            }
        }

        running.forEach(PcbBlockEntity::readInputs);
        if (analogIdle) {
            analog.launch(analogJobs);
        }
        BoardStep[] steps = scheduler.tick(boards, ServerConfig.BOARD_EVENTS_PER_TICK.get());
        for (int i = 0; i < steps.length; i++) {
            running.get(i).publish(boards.get(i), steps[i]);
        }
        for (PcbBlockEntity pcb : all) {
            if (!pcb.isRemoved() && pcb.mustShutDown()) {
                pcb.shutDown();
            }
        }
    }
}
