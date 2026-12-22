package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.network.SaveDesignResultPayload;
import eu.teovidal.siliciumcraft.network.SaveLogicPayload;
import eu.teovidal.siliciumcraft.network.ServerPayloadHandlers;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Enregistrement d'un plan logique de bout en bout, fil de vérification compris. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class LogicPlanGameTests {

    private static final GateSpecs SPECS = GateSpecs.combinational(10_000, 1.0e-12, 1.0e-7, 50);

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void savesOnlyOwnedGates(GameTestHelper helper) {
        BlockPos workbench = new BlockPos(1, 1, 1);
        helper.setBlock(workbench, ModBlocks.LOGIC_WORKBENCH.get());
        BlockPos pos = helper.absolutePos(workbench);
        @SuppressWarnings("removal") // seul moyen d'avoir un ServerPlayer connu du serveur
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        // Sans cela, la synchronisation des inventions est refusée sur la connexion factice.
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        ItemStack plan = ModItems.LOGIC_PLAN.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);

        UUID id = UUID.randomUUID();
        Bom bom = new Bom(Map.of("nmos", 1, "pmos", 1));
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(new Invention(id, "NOT", "test",
                new InventionReport.Accepted(GateType.NOT, 1, LogicFamily.CMOS_5V, SPECS, 2.0, 2.0), bom)));
        LogicDesign owned = inverter(new GateModel(id, "NOT", GateType.NOT, 1, SPECS, bom));
        // La même porte, avec un retard inventé.
        LogicDesign forged = inverter(new GateModel(id, "NOT", GateType.NOT, 1,
                GateSpecs.combinational(1, 0, 0, 50), bom));
        // La même porte, déclarée sans transistor.
        LogicDesign bare = inverter(new GateModel(id, "NOT", GateType.NOT, 1, SPECS, Bom.EMPTY));

        List<SaveDesignResultPayload> replies = new ArrayList<>();
        Runnable saveForged = () -> save(player, pos, forged, replies);

        saveForged.run(); // refus immédiat
        helper.assertTrue(replies.size() == 1 && !replies.getFirst().saved(), "porte forgée acceptée");
        helper.assertTrue(replies.getFirst().issues().getFirst().code() == ErcIssue.Code.GATE_NOT_OWNED,
                "mauvais défaut : " + replies.getFirst().issues());
        helper.assertTrue(!plan.has(ModDataComponents.LOGIC), "plan modifié malgré le refus");

        save(player, pos, bare, replies);
        helper.assertTrue(replies.size() == 2 && !replies.get(1).saved(), "nomenclature forgée acceptée");
        replies.removeLast();

        save(player, pos, owned, replies);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(replies.size() == 2, "pas de réponse"))
                .thenExecute(() -> {
                    helper.assertTrue(replies.get(1).saved(), "refusé : " + replies.get(1).issues());
                    helper.assertTrue(owned.equals(plan.get(ModDataComponents.LOGIC)), "plan non écrit");
                    // Plan reçu d'un autre joueur : ses portes restent permises sans l'invention.
                    player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY);
                    save(player, pos, owned, replies);
                })
                .thenWaitUntil(() -> helper.assertTrue(replies.size() == 3, "pas de réponse"))
                .thenExecute(() -> {
                    helper.assertTrue(replies.get(2).saved(), "plan reçu refusé");
                    // Import dans un plan vierge, l'autre plan étant ailleurs dans l'inventaire.
                    player.getInventory().setItem(20, plan.copy());
                    player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.LOGIC_PLAN.toStack());
                    save(player, pos, owned, replies);
                })
                .thenWaitUntil(() -> helper.assertTrue(replies.size() == 4, "pas de réponse"))
                .thenExecute(() -> {
                    helper.assertTrue(replies.get(3).saved(), "porte d'un plan transporté refusée");
                    // Une fois l'autre plan parti, un plan vierge n'y a plus droit.
                    player.getInventory().setItem(20, ItemStack.EMPTY);
                    player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.LOGIC_PLAN.toStack());
                    save(player, pos, owned, replies);
                    helper.assertTrue(replies.size() == 5 && !replies.get(4).saved(), "porte sans origine acceptée");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    private static void save(ServerPlayer player, BlockPos pos, LogicDesign design,
                             List<SaveDesignResultPayload> replies) {
        ServerPayloadHandlers.saveLogic(player, new SaveLogicPayload(pos, InteractionHand.MAIN_HAND, design),
                (current, reply) -> replies.add(reply));
    }

    /** A → NOT → Y. */
    private static LogicDesign inverter(GateModel model) {
        LogicSheet sheet = new LogicSheet("INV", List.of(
                new LogicPart(new LogicElement.Input(1), 0, 0, Orientation.R0, "A"),
                new LogicPart(new LogicElement.Gate(model.id()), 10, 0, Orientation.R0, "U1"),
                new LogicPart(new LogicElement.Output(1), 20, 0, Orientation.R0, "Y")),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(13, 0, 20, 0)));
        return new LogicDesign(sheet, List.of(), List.of(model));
    }
}
