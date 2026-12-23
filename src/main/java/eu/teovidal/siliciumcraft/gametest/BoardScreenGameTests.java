package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.network.BoardPayloadHandlers;
import eu.teovidal.siliciumcraft.network.BoardStatusPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignPayload;
import eu.teovidal.siliciumcraft.network.ServerPayloadHandlers;
import eu.teovidal.siliciumcraft.network.SetSlowdownPayload;
import eu.teovidal.siliciumcraft.network.WatchBoardPayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Écran d'une carte posée et brochage d'un plan électronique : les vérifications du serveur. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BoardScreenGameTests {

    private static final BlockPos BOARD = new BlockPos(5, 1, 3);

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void boardAnswersOnlyNearbyPlayers(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.inverter());
        BoardTestKit.power(helper, BOARD);
        BlockPos pos = helper.absolutePos(BOARD);
        ServerPlayer player = player(helper, pos);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!pcb.busOut(BoardFace.RIGHT).equals(BusWord.NONE),
                        "pas encore calculée"))
                .thenIdle(3)
                .thenExecute(() -> {
                    BoardStatusPayload status = watch(player, pos).orElseThrow();
                    helper.assertTrue(status.state() == BoardStatus.State.RUNNING && status.name().equals("INV"),
                            "état : " + status);
                    BoardStatusPayload.Port out = status.ports().stream().filter(p -> p.port().name().equals("Y"))
                            .findFirst().orElseThrow();
                    helper.assertTrue(out.redstone() == Board.MAX_REDSTONE
                            && out.bus().orElseThrow().text(0, 1).equals("1"), "Y : " + out);

                    // Le ralenti est borné, quoi que dise le client.
                    helper.assertValueEqual(slow(player, pos, Long.MAX_VALUE).orElseThrow().slowdown(),
                            Board.MAX_SLOWDOWN, "ralenti");
                    helper.assertValueEqual(slow(player, pos, -40).orElseThrow().slowdown(), 1L, "ralenti");
                    helper.assertValueEqual(slow(player, pos, 100).orElseThrow().slowdown(), 100L, "ralenti");

                    // Un bloc qui n'est pas une carte.
                    helper.assertTrue(watch(player, pos.west()).isEmpty(), "un câble a répondu");
                    // Hors de portée : ni lecture, ni écriture.
                    player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 30.5);
                    helper.assertTrue(watch(player, pos).isEmpty(), "lu de trop loin");
                    helper.assertTrue(slow(player, pos, 10).isEmpty(), "réglé de trop loin");
                    helper.assertValueEqual(pcb.slowdown(), 100L, "ralenti inchangé");
                    // Une position d'un chunk absent n'est pas chargée.
                    BlockPos far = pos.offset(100_000, 0, 0);
                    helper.assertTrue(watch(player, far).isEmpty() && !helper.getLevel().isLoaded(far),
                            "chunk chargé à la demande d'un client");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void electronicPlanKeepsItsPinout(GameTestHelper helper) {
        BlockPos workbench = new BlockPos(1, 1, 1);
        helper.setBlock(workbench, ModBlocks.ELECTRONIC_WORKBENCH.get());
        BlockPos pos = helper.absolutePos(workbench);
        ServerPlayer player = player(helper, pos);
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        SchematicDesign design = ((BoardDesign.Analog) BoardTestKit.divider()).design();

        // Plan d'avant les brochages : la carte reçoit le brochage automatique.
        plan.set(ModDataComponents.SCHEMATIC, design);
        Pinout automatic = Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow();
        helper.assertTrue(BoardStacks.read(plan).orElseThrow().pinout().equals(automatic), "pas automatique");

        Pinout chosen = new Pinout(Map.of("A", new PinSlot(BoardFace.TOP, 7), "Y", new PinSlot(BoardFace.FRONT, 3)));
        helper.assertTrue(save(player, pos, design, chosen), "enregistrement refusé");
        helper.assertTrue(chosen.equals(plan.get(ModDataComponents.PINOUT)),
                "brochage non écrit : " + plan.get(ModDataComponents.PINOUT));

        // Brochage forgé (port inconnu, port manquant) : le serveur le corrige.
        Pinout forged = new Pinout(Map.of("A", new PinSlot(BoardFace.BOTTOM, 31),
                "ZZ", new PinSlot(BoardFace.LEFT, 0)));
        helper.assertTrue(save(player, pos, design, forged), "enregistrement refusé");
        Pinout fixed = plan.get(ModDataComponents.PINOUT);
        helper.assertTrue(fixed != null && fixed.fits(BoardPort.of(design))
                && fixed.slots().get("A").equals(new PinSlot(BoardFace.BOTTOM, 31)), "non corrigé : " + fixed);

        // Hors de portée : rien n'est écrit.
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 30.5);
        helper.assertTrue(!save(player, pos, design, chosen), "enregistré de trop loin");
        helper.assertTrue(fixed.equals(plan.get(ModDataComponents.PINOUT)), "brochage modifié malgré le refus");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, BlockPos near) {
        @SuppressWarnings("removal") // seul moyen d'avoir un ServerPlayer connu du serveur
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 1.5);
        return player;
    }

    private static Optional<BoardStatusPayload> watch(ServerPlayer player, BlockPos pos) {
        return BoardPayloadHandlers.watch(player, new WatchBoardPayload(pos));
    }

    private static Optional<BoardStatusPayload> slow(ServerPlayer player, BlockPos pos, long factor) {
        return BoardPayloadHandlers.setSlowdown(player, new SetSlowdownPayload(pos, factor));
    }

    private static boolean save(ServerPlayer player, BlockPos pos, SchematicDesign design, Pinout pinout) {
        return ServerPayloadHandlers.save(player,
                new SaveDesignPayload(pos, InteractionHand.MAIN_HAND, design, pinout)).saved();
    }
}
