package eu.teovidal.siliciumcraft.progression;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Essais du banc d'invention. Le calcul peut durer plusieurs secondes : il tourne sur un fil à
 * part, et son résultat revient sur le fil du serveur.
 *
 * <p>Toutes les méthodes s'appellent depuis le fil du serveur. Le fil de calcul ne reçoit que des
 * données de {@code sim} (un circuit neuf) : il ne touche jamais au monde ni au joueur.
 */
public final class BenchService {

    public static final String STARTED_KEY = "message.siliciumcraft.bench.started";
    public static final String BUSY_KEY = "message.siliciumcraft.bench.busy";
    public static final String QUEUE_FULL_KEY = "message.siliciumcraft.bench.queue_full";
    public static final String FAILED_KEY = "message.siliciumcraft.bench.failed";
    public static final String INVENTED_KEY = "message.siliciumcraft.bench.invented";
    public static final String INVENTORY_FULL_KEY = "message.siliciumcraft.invention.full";

    /** Essais en attente, en plus de celui qui tourne. */
    private static final int QUEUE_CAPACITY = 8;

    /** Essai en cours ou en attente de chaque joueur. */
    private static final Map<UUID, FutureTask<Void>> PENDING = new HashMap<>();

    /** Créé au premier essai, détruit à l'arrêt du serveur. */
    @Nullable
    private static ThreadPoolExecutor executor;

    private BenchService() {
        // Classe utilitaire : pas d'instance.
    }

    /** Relit le plan dans la main du joueur, le vérifie, puis lance l'essai. */
    public static void start(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(ModItems.SCHEMATIC_PLAN)) {
            return;
        }
        if (PENDING.containsKey(player.getUUID())) {
            notify(player, BUSY_KEY);
            return;
        }
        SchematicDesign design = stack.getOrDefault(ModDataComponents.SCHEMATIC, SchematicDesign.EMPTY);
        List<ErcIssue> issues = DesignValidator.validate(design);
        if (!issues.isEmpty()) {
            report(player, design.name(), issues, Optional.empty());
            return;
        }
        GateUnderTest gate;
        try {
            gate = CircuitExtractor.forBench(design);
        } catch (ErcException invalid) {
            report(player, design.name(), List.of(invalid.issue()), Optional.empty());
            return;
        }
        LogicFamily family = LogicFamily.byName(design.family()).orElseThrow(); // validé plus haut
        submit(player, design.name(), gate, family);
    }

    private static void submit(ServerPlayer player, String designName, GateUnderTest gate, LogicFamily family) {
        MinecraftServer server = player.server;
        UUID playerId = player.getUUID();
        FutureTask<Void> task = new FutureTask<>(() -> {
            InventionReport result = null;
            try {
                result = InventionBench.test(gate, family);
            } catch (RuntimeException bug) {
                SiliciumCraft.LOGGER.error("Le banc d'invention a échoué", bug);
            }
            InventionReport verdict = result;
            server.execute(() -> {
                // Serveur arrêté : execute() lancerait ce code sur le fil de calcul, on abandonne.
                if (server.isSameThread()) {
                    finish(server, playerId, designName, verdict);
                }
            });
        }, null);
        if (executor == null) {
            executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(QUEUE_CAPACITY), runnable -> {
                        Thread thread = new Thread(runnable, "SiliciumCraft-banc");
                        thread.setDaemon(true); // un calcul en cours ne retarde pas la fermeture du jeu
                        return thread;
                    });
        }
        try {
            executor.execute(task);
        } catch (RejectedExecutionException full) {
            notify(player, QUEUE_FULL_KEY);
            return;
        }
        PENDING.put(playerId, task);
        notify(player, STARTED_KEY);
    }

    /** Sur le fil du serveur. {@code verdict} est {@code null} si le calcul a échoué. */
    private static void finish(MinecraftServer server, UUID playerId, String designName,
                               @Nullable InventionReport verdict) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        // Plus d'essai attendu : le joueur s'est déconnecté entre-temps.
        if (PENDING.remove(playerId) == null || player == null) {
            return;
        }
        if (verdict == null) {
            notify(player, FAILED_KEY);
            return;
        }
        if (verdict instanceof InventionReport.Accepted accepted) {
            reward(player, designName, accepted);
        }
        report(player, designName, List.of(), Optional.of(verdict));
    }

    /**
     * Ajoute l'invention au joueur et lui donne sa fiche. Retester le même circuit ne crée pas une
     * seconde invention : on redonne une fiche de la première.
     */
    private static void reward(ServerPlayer player, String designName, InventionReport.Accepted result) {
        PlayerInventions known = player.getData(ModAttachments.INVENTIONS);
        Optional<Invention> same = known.findSame(designName, result);
        Invention invention = same.orElseGet(() -> new Invention(UUID.randomUUID(), designName,
                player.getGameProfile().getName(), result));
        if (same.isEmpty()) {
            if (known.isFull()) {
                notify(player, INVENTORY_FULL_KEY);
            } else {
                player.setData(ModAttachments.INVENTIONS, known.with(invention));
                notify(player, INVENTED_KEY);
            }
        }
        ItemStack sheet = ModItems.INVENTION_SHEET.toStack();
        sheet.set(ModDataComponents.INVENTION, invention);
        // Inventaire plein ou joueur mort : la fiche tombe à ses pieds.
        if (!player.isAlive() || !player.getInventory().add(sheet)) {
            player.drop(sheet, false);
        }
    }

    private static void report(ServerPlayer player, String designName, List<ErcIssue> issues,
                               Optional<InventionReport> verdict) {
        PacketDistributor.sendToPlayer(player, new BenchReportPayload(designName, issues, verdict));
    }

    private static void notify(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    /** Joueur parti : son essai est retiré de la file, ou son résultat sera ignoré. */
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        FutureTask<Void> task = PENDING.remove(event.getEntity().getUUID());
        if (task != null && executor != null) {
            executor.remove(task);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        PENDING.clear();
    }
}
