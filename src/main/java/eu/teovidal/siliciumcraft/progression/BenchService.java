package eu.teovidal.siliciumcraft.progression;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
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

    public static final PlayerTaskQueue QUEUE = new PlayerTaskQueue("SiliciumCraft-banc", QUEUE_CAPACITY);

    private BenchService() {
        // Classe utilitaire : pas d'instance.
    }

    /** Relit le plan dans la main du joueur, le vérifie, puis lance l'essai. */
    public static void start(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(ModItems.SCHEMATIC_PLAN)) {
            return;
        }
        if (QUEUE.isBusy(player)) {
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
        // Les composants doivent être dans l'inventaire ; le banc ne les consomme pas.
        Bom bom = Bom.of(design);
        if (!player.hasInfiniteMaterials()) {
            Inventory inventory = player.getInventory();
            List<ErcIssue> missing = bom.missing(design,
                    kind -> ModItems.forComponent(kind).map(inventory::countItem).orElse(0));
            if (!missing.isEmpty()) {
                report(player, design.name(), missing, Optional.empty());
                return;
            }
        }
        submit(player, design.name(), gate, family, bom);
    }

    private static void submit(ServerPlayer player, String designName, GateUnderTest gate, LogicFamily family,
                               Bom bom) {
        switch (QUEUE.submit(player, () -> InventionBench.test(gate, family),
                (current, verdict) -> finish(current, designName, bom, verdict))) {
            case STARTED -> notify(player, STARTED_KEY);
            case BUSY -> notify(player, BUSY_KEY);
            case FULL -> notify(player, QUEUE_FULL_KEY);
        }
    }

    /** Sur le fil du serveur. {@code verdict} est {@code null} si le calcul a échoué. */
    private static void finish(ServerPlayer player, String designName, Bom bom,
                               @Nullable InventionReport verdict) {
        if (verdict == null) {
            notify(player, FAILED_KEY);
            return;
        }
        if (verdict instanceof InventionReport.Accepted accepted) {
            reward(player, designName, bom, accepted);
            Milestone.GATE_INVENTED.reachedBy(player);
            if (accepted.type().isMemory()) {
                Milestone.MEMORY_INVENTED.reachedBy(player);
            }
        }
        report(player, designName, List.of(), Optional.of(verdict));
    }

    /**
     * Ajoute l'invention au joueur et lui donne sa fiche. Retester le même circuit ne crée pas une
     * seconde invention : on redonne une fiche de la première, complétée de sa nomenclature si elle
     * ne l'avait pas.
     */
    private static void reward(ServerPlayer player, String designName, Bom bom,
                               InventionReport.Accepted result) {
        PlayerInventions known = player.getData(ModAttachments.INVENTIONS);
        Optional<Invention> same = known.findSame(designName, result, bom);
        Invention invention = new Invention(same.map(Invention::id).orElseGet(UUID::randomUUID), designName,
                same.map(Invention::inventor).orElseGet(() -> player.getGameProfile().getName()), result, bom);
        if (same.isPresent()) {
            if (!same.get().equals(invention)) {
                player.setData(ModAttachments.INVENTIONS, known.replacing(invention));
            }
        } else if (known.isFull()) {
            notify(player, INVENTORY_FULL_KEY);
        } else {
            player.setData(ModAttachments.INVENTIONS, known.with(invention));
            notify(player, INVENTED_KEY);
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
}
