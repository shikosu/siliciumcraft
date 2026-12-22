package eu.teovidal.siliciumcraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import eu.teovidal.siliciumcraft.progression.PlayerTaskQueue;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** Réception des paquets des clients. Rien de ce qu'ils disent n'est cru sans vérification. */
public final class ServerPayloadHandlers {

    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    private static final double REACH_MARGIN = 4.0;

    /** Vérifications de plans logiques en attente, en plus de celle qui tourne. */
    private static final int LOGIC_QUEUE_CAPACITY = 8;

    public static final String LOGIC_BUSY_KEY = "message.siliciumcraft.logic.busy";

    public static final PlayerTaskQueue LOGIC_CHECKS =
            new PlayerTaskQueue("SiliciumCraft-plans", LOGIC_QUEUE_CAPACITY);

    private ServerPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void saveDesign(SaveDesignPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, save(player, payload));
        }
    }

    /** Enregistre le schéma si tout est en règle. */
    public static SaveDesignResultPayload save(ServerPlayer player, SaveDesignPayload payload) {
        ItemStack plan = player.getItemInHand(payload.hand());
        if (!canEdit(player, plan, ModItems.SCHEMATIC_PLAN, payload.pos(), ModBlocks.ELECTRONIC_WORKBENCH)) {
            return refused(List.of());
        }
        List<ErcIssue> issues = DesignValidator.validate(payload.design());
        if (issues.isEmpty()) {
            plan.set(ModDataComponents.SCHEMATIC, payload.design());
        }
        return new SaveDesignResultPayload(issues.isEmpty(), issues);
    }

    static void saveLogic(SaveLogicPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            saveLogic(player, payload, (current, result) -> PacketDistributor.sendToPlayer(current, result));
        }
    }

    /**
     * Enregistre le plan logique si tout est en règle. Compiler un très gros plan peut prendre plus
     * d'une seconde : la vérification tourne sur un fil à part, et la réponse arrive plus tard.
     *
     * @param reply reçoit la réponse, sur le fil du serveur
     */
    public static void saveLogic(ServerPlayer player, SaveLogicPayload payload,
                                 BiConsumer<ServerPlayer, SaveDesignResultPayload> reply) {
        ItemStack plan = player.getItemInHand(payload.hand());
        if (!canEdit(player, plan, ModItems.LOGIC_PLAN, payload.pos(), ModBlocks.LOGIC_WORKBENCH)) {
            reply.accept(player, refused(List.of()));
            return;
        }
        LogicDesign design = payload.design();
        List<ErcIssue> notOwned = notOwned(player, design);
        if (!notOwned.isEmpty()) {
            reply.accept(player, refused(notOwned));
            return;
        }
        PlayerTaskQueue.Submission submission = LOGIC_CHECKS.submit(player,
                () -> LogicValidator.validate(design), (current, issues) -> {
                    // Pendant le calcul, le joueur a pu changer de plan ou s'éloigner.
                    if (issues == null || current.getItemInHand(payload.hand()) != plan || !canEdit(current,
                            plan, ModItems.LOGIC_PLAN, payload.pos(), ModBlocks.LOGIC_WORKBENCH)) {
                        reply.accept(current, refused(List.of()));
                        return;
                    }
                    if (issues.isEmpty()) {
                        plan.set(ModDataComponents.LOGIC, design);
                    }
                    reply.accept(current, new SaveDesignResultPayload(issues.isEmpty(), issues));
                });
        if (submission != PlayerTaskQueue.Submission.STARTED) {
            player.displayClientMessage(Component.translatable(LOGIC_BUSY_KEY), true);
            reply.accept(player, refused(List.of()));
        }
    }

    private static SaveDesignResultPayload refused(List<ErcIssue> issues) {
        return new SaveDesignResultPayload(false, issues);
    }

    /** @return {@code true} si le joueur tient ce plan et peut se servir de cet établi */
    private static boolean canEdit(ServerPlayer player, ItemStack plan, DeferredItem<?> item, BlockPos pos,
                                   DeferredBlock<?> workbench) {
        // La portée d'abord : le bloc n'est lu que près du joueur, donc dans un chunk chargé.
        return player.isAlive() && !player.isSpectator() && plan.is(item.get())
                && player.canInteractWithBlock(pos, REACH_MARGIN)
                && player.level().getBlockState(pos).is(workbench);
    }

    /**
     * Une porte est permise si le joueur l'a inventée, ou si elle est déjà, à l'identique, dans un
     * plan logique qu'il transporte : un plan reçu d'un autre joueur reste modifiable, et peut être
     * importé comme puce dans celui qu'il tient.
     */
    private static List<ErcIssue> notOwned(ServerPlayer player, LogicDesign design) {
        List<GateModel> owned = new ArrayList<>();
        player.getData(ModAttachments.INVENTIONS).list()
                .forEach(invention -> owned.add(invention.gateModel()));
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            owned.addAll(inventory.getItem(slot)
                    .getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY).gateModels());
        }
        return design.gateModels().stream()
                .filter(model -> owned.stream().noneMatch(model::isSameGate))
                .map(model -> new ErcIssue(ErcIssue.Code.GATE_NOT_OWNED, new GridPoint(0, 0), model.name()))
                .toList();
    }
}
