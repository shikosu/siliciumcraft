package eu.teovidal.siliciumcraft.board;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.CompiledBoard;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Compile les plans de carte sur un fil à part, et garde les derniers résultats : cent cartes
 * identiques partagent une seule netlist.
 *
 * <p>On redemande à chaque tick jusqu'à obtenir la réponse. Une BlockEntity peut ainsi disparaître
 * pendant le calcul sans que personne n'ait à l'annuler.
 */
public final class BoardCompiler {

    /** Résultat d'une compilation. */
    public sealed interface Outcome {
    }

    public record Ready(CompiledBoard board) implements Outcome {
    }

    /** Le plan ne peut pas devenir une carte. */
    public record Refused(ErcIssue issue) implements Outcome {
    }

    /** Résultats conservés ; le moins récemment utilisé est oublié. */
    private static final int CACHE_SIZE = 64;

    private static final Map<String, Outcome> CACHE = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Outcome> eldest) {
            return size() > CACHE_SIZE;
        }
    };
    private static final Set<String> RUNNING = new HashSet<>();

    /** Créé à la première demande, détruit à l'arrêt du serveur. */
    @Nullable
    private static ExecutorService executor;

    private BoardCompiler() {
    }

    /**
     * @param fingerprint empreinte de {@code design}, que l'appelant garde pour ne pas la recalculer
     * @return vide tant que la compilation n'est pas finie
     */
    public static synchronized Optional<Outcome> request(BoardDesign design, String fingerprint) {
        Outcome known = CACHE.get(fingerprint);
        if (known == null && RUNNING.add(fingerprint)) {
            if (executor == null) {
                executor = Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, SiliciumCraft.MODID + "-board-compiler");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            ExecutorService owner = executor;
            owner.execute(() -> finish(owner, fingerprint, compile(design)));
        }
        return Optional.ofNullable(known);
    }

    private static Outcome compile(BoardDesign design) {
        try {
            design.parts(); // une carte dont on ignore les composants ne peut pas être soudée
            return new Ready(CompiledBoard.compile(design));
        } catch (ErcException refused) {
            return new Refused(refused.issue());
        } catch (Throwable bug) { // même une Error : sinon la demande resterait « en cours »
            SiliciumCraft.LOGGER.error("Échec de la compilation d'une carte", bug);
            return new Refused(new ErcIssue(ErcIssue.Code.BAD_CIRCUIT, new GridPoint(0, 0), ""));
        }
    }

    private static synchronized void finish(ExecutorService owner, String fingerprint, Outcome outcome) {
        if (owner == executor) { // sinon le serveur s'est arrêté entre-temps
            RUNNING.remove(fingerprint);
            CACHE.put(fingerprint, outcome);
        }
    }

    public static synchronized void onServerStopping(ServerStoppingEvent event) {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        RUNNING.clear();
        CACHE.clear();
    }
}
