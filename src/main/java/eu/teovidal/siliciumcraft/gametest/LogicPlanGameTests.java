package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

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
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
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

/** Enregistrement d'un plan logique de bout en bout, côté serveur. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class LogicPlanGameTests {

    private static final GateSpecs SPECS = GateSpecs.combinational(10_000, 1.0e-12, 1.0e-7, 50);

    @GameTest(template = GridTestKit.EMPTY)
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

        SaveDesignResultPayload refusal = save(player, pos, forged);
        helper.assertTrue(!refusal.saved() && refusal.issues().getFirst().code() == ErcIssue.Code.GATE_NOT_OWNED,
                "porte forgée : " + refusal);
        helper.assertTrue(!plan.has(ModDataComponents.LOGIC), "plan modifié malgré le refus");
        helper.assertTrue(!save(player, pos, bare).saved(), "nomenclature forgée acceptée");

        SaveDesignResultPayload reply = save(player, pos, owned);
        helper.assertTrue(reply.saved(), "refusé : " + reply.issues());
        helper.assertTrue(owned.equals(plan.get(ModDataComponents.LOGIC)), "plan non écrit");

        // Le brochage choisi est écrit tel quel.
        Pinout chosen = new Pinout(Map.of("A", new PinSlot(BoardFace.TOP, 5),
                "Y", new PinSlot(BoardFace.TOP, 5)));
        helper.assertTrue(save(player, pos, owned, chosen).saved(), "brochage refusé");
        helper.assertTrue(chosen.equals(plan.get(ModDataComponents.PINOUT)),
                "brochage non écrit : " + plan.get(ModDataComponents.PINOUT));
        // Brochage forgé : port inconnu, et port manquant. Le serveur le corrige.
        Pinout forgedPins = new Pinout(Map.of("A", new PinSlot(BoardFace.BOTTOM, 31),
                "ZZ", new PinSlot(BoardFace.LEFT, 0)));
        helper.assertTrue(save(player, pos, owned, forgedPins).saved(), "brochage forgé refusé");
        Pinout fixed = plan.get(ModDataComponents.PINOUT);
        helper.assertTrue(fixed != null && fixed.fits(BoardPort.of(owned))
                && fixed.slots().get("A").equals(new PinSlot(BoardFace.BOTTOM, 31)),
                "brochage non corrigé : " + fixed);
        // Un refus ne touche pas au brochage.
        save(player, pos, forged, chosen);
        helper.assertTrue(fixed.equals(plan.get(ModDataComponents.PINOUT)), "brochage modifié malgré le refus");
        // Trop de ports pour une carte : le plan s'enregistre, sans brochage.
        LogicDesign crowded = crowded();
        SaveDesignResultPayload accepted = save(player, pos, crowded, chosen);
        helper.assertTrue(accepted.saved(), "plan à nombreux ports refusé : " + accepted.issues());
        helper.assertTrue(!plan.has(ModDataComponents.PINOUT), "brochage gardé sur un plan qui ne tient pas");
        // Un plan inachevé (ici, sans aucun fil) s'enregistre aussi : rien n'est perdu.
        LogicSheet sheet = owned.sheet();
        LogicDesign unfinished = owned.withSheet(new LogicSheet(sheet.name(), sheet.parts(), List.of()));
        helper.assertTrue(save(player, pos, unfinished).saved(), "plan inachevé refusé");

        // Plan reçu d'un autre joueur : ses portes restent permises sans l'invention.
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY);
        helper.assertTrue(save(player, pos, owned).saved(), "plan reçu refusé");
        // Import dans un plan vierge, l'autre plan étant ailleurs dans l'inventaire.
        player.getInventory().setItem(20, plan.copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.LOGIC_PLAN.toStack());
        helper.assertTrue(save(player, pos, owned).saved(), "porte d'un plan transporté refusée");
        // Une fois l'autre plan parti, un plan vierge n'y a plus droit.
        player.getInventory().setItem(20, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.LOGIC_PLAN.toStack());
        helper.assertTrue(!save(player, pos, owned).saved(), "porte sans origine acceptée");

        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static SaveDesignResultPayload save(ServerPlayer player, BlockPos pos, LogicDesign design) {
        return save(player, pos, design, Pinout.EMPTY);
    }

    private static SaveDesignResultPayload save(ServerPlayer player, BlockPos pos, LogicDesign design,
                                                Pinout pinout) {
        return ServerPayloadHandlers.saveLogic(player,
                new SaveLogicPayload(pos, InteractionHand.MAIN_HAND, design, pinout));
    }

    /** Six entrées de 32 bits : une de plus que les faces d'une carte. */
    private static LogicDesign crowded() {
        List<LogicPart> parts = IntStream.range(0, 6)
                .mapToObj(i -> new LogicPart(new LogicElement.Input(32), 0, 10 * i, Orientation.R0, "I" + i))
                .toList();
        return new LogicDesign(new LogicSheet("BUS", parts, List.of()), List.of(), List.of(), Map.of());
    }

    /** A → NOT → Y. */
    static LogicDesign inverter(GateModel model) {
        LogicSheet sheet = new LogicSheet("INV", List.of(
                new LogicPart(new LogicElement.Input(1), 0, 0, Orientation.R0, "A"),
                new LogicPart(new LogicElement.Gate(model.id()), 10, 0, Orientation.R0, "U1"),
                new LogicPart(new LogicElement.Output(1), 20, 0, Orientation.R0, "Y")),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(13, 0, 20, 0)));
        return new LogicDesign(sheet, List.of(), List.of(model), Map.of());
    }
}
