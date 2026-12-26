package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.OpticalSensorBlock;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Convoyeurs, moteur, aiguillage et capteur. La plupart des lignes vont vers l'est, en {@code z = 3}. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ConveyorGameTests {

    private static final BlockPos FIRST = new BlockPos(5, 1, 3);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 4);
    private static final BlockPos SORTER = new BlockPos(7, 1, 3);

    private static ConveyorBlockEntity belt(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos);
    }

    /** Pose un objet sur un segment, comme un entonnoir. */
    private static void drop(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        helper.assertTrue(belt(helper, pos).automation().insertItem(0, stack, false).isEmpty(), "segment plein");
    }

    private static int onBelts(GameTestHelper helper, Item item, int fromX, int toX) {
        int count = 0;
        for (int x = fromX; x <= toX; x++) {
            for (Belt.Piece<ItemStack> piece : belt(helper, new BlockPos(x, 1, 3)).belt().pieces()) {
                count += piece.load().is(item) ? piece.load().getCount() : 0;
            }
        }
        return count;
    }

    /** 5 segments à 1 bloc/s : la première pile arrive en 5 s environ. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void lineEmptiesAChestIntoAnother(GameTestHelper helper) {
        ChestBlockEntity from = IndustryTestKit.chest(helper, FIRST.west(),
                new ItemStack(ModItems.COPPER_WIRE.get(), 20));
        IndustryTestKit.line(helper, 5, 9, 1, 3);
        ChestBlockEntity to = IndustryTestKit.chest(helper, new BlockPos(10, 1, 3));
        ConveyorMotorBlockEntity motor = IndustryTestKit.motor(helper, MOTOR);
        helper.startSequence()
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, ModItems.COPPER_WIRE.get(), 16))
                .thenExecute(() -> {
                    long ticks = helper.getTick();
                    helper.assertTrue(ticks > 95 && ticks < 130, "arrivée au tick " + ticks);
                    helper.assertValueEqual(motor.segments(), 5, "segments");
                    double powerW = motor.voltageV() * motor.currentA();
                    helper.assertTrue(Math.abs(powerW - 20) < 1, "P = " + powerW);
                    helper.assertTrue(from.isEmpty(), "coffre de départ vidé");
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, ModItems.COPPER_WIRE.get(), 20))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void curveKeepsThePiece(GameTestHelper helper) {
        BlockPos corner = new BlockPos(7, 1, 3);
        IndustryTestKit.line(helper, 5, 6, 1, 3);
        IndustryTestKit.conveyor(helper, corner, Direction.SOUTH);
        IndustryTestKit.conveyor(helper, corner.south(), Direction.SOUTH);
        ChestBlockEntity to = IndustryTestKit.chest(helper, corner.south(2));
        IndustryTestKit.motor(helper, new BlockPos(5, 1, 4));
        helper.assertTrue(helper.getBlockState(corner).getValue(ConveyorBlock.RIGHT), "rail ouvert à droite");
        helper.assertTrue(!helper.getBlockState(corner).getValue(ConveyorBlock.LEFT), "rail fermé à gauche");
        drop(helper, FIRST, new ItemStack(Items.IRON_INGOT, 3));
        boolean[] turned = {false};
        helper.onEachTick(() -> belt(helper, corner).belt().pieces()
                .forEach(piece -> turned[0] |= piece.entry() == Belt.Entry.RIGHT));
        helper.startSequence()
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 3))
                .thenExecute(() -> helper.assertTrue(turned[0], "entrée par la droite"))
                .thenSucceed();
    }

    /** Sortie pleine : les pièces se rangent à un demi-bloc, et aucune ne se perd. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void piecesQueueWhenTheExitIsFull(GameTestHelper helper) {
        ChestBlockEntity from = IndustryTestKit.chest(helper, FIRST.west(), new ItemStack(Items.IRON_INGOT, 64),
                new ItemStack(Items.IRON_INGOT, 64));
        IndustryTestKit.line(helper, 5, 7, 1, 3);
        ChestBlockEntity to = IndustryTestKit.chest(helper, new BlockPos(8, 1, 3));
        for (int slot = 0; slot < to.getContainerSize(); slot++) {
            to.setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        IndustryTestKit.motor(helper, MOTOR);
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 7), 6 * 16, "pièces en attente");
                    helper.assertValueEqual(from.countItem(Items.IRON_INGOT), 128 - 6 * 16, "restent au départ");
                    to.setItem(0, ItemStack.EMPTY);
                    to.setItem(1, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 128))
                .thenExecute(() -> helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 7), 0, "bande vide"))
                .thenSucceed();
    }

    /** Un câble sur le moteur : il attend {@code RUN}, ici la sortie d'un inverseur (au sud de la carte). */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void motorObeysItsCable(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 7, 1, 3);
        IndustryTestKit.motor(helper, MOTOR);
        helper.setBlock(MOTOR.above(), ModBlocks.SIGNAL_CABLE.get());
        BlockPos board = MOTOR.above().north();
        BoardTestKit.place(helper, board, Direction.WEST, BoardTestKit.inverter());
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    assertRunning(helper, false); // carte sans courant : le fil est en l'air
                    BoardTestKit.powerFromEast(helper, board);
                })
                .thenWaitUntil(() -> assertRunning(helper, true))
                .thenExecute(() -> helper.setBlock(board.north(), Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> assertRunning(helper, false))
                .thenExecute(() -> helper.setBlock(MOTOR.above(), Blocks.AIR))
                .thenWaitUntil(() -> assertRunning(helper, true)) // sans câble, il tourne toujours
                .thenSucceed();
    }

    private static void assertRunning(GameTestHelper helper, boolean running) {
        helper.assertValueEqual(helper.getBlockState(MOTOR).getValue(ConveyorMotorBlock.LIT), running, "moteur");
        for (int x = 5; x <= 7; x++) {
            helper.assertValueEqual(helper.getBlockState(new BlockPos(x, 1, 3)).getValue(ConveyorBlock.RUNNING),
                    running, "segment " + x);
        }
    }

    private static void sorter(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModBlocks.CONVEYOR_SORTER.get().defaultBlockState()
                .setValue(ConveyorBlock.FACING, Direction.EAST));
    }

    /** Un clic sur le côté d'une sortie, ou sur son bord, pose son filtre ; le reste va tout droit. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void sorterFollowsItsFilters(GameTestHelper helper) {
        ChestBlockEntity from = IndustryTestKit.chest(helper, FIRST.west(), new ItemStack(Items.DIRT, 2),
                new ItemStack(ModItems.RESISTOR.get(), 3), new ItemStack(ModItems.COPPER_WIRE.get(), 4));
        IndustryTestKit.line(helper, 5, 6, 1, 3);
        sorter(helper, SORTER);
        ChestBlockEntity straight = IndustryTestKit.chest(helper, SORTER.east());
        ChestBlockEntity left = IndustryTestKit.chest(helper, SORTER.north());
        ChestBlockEntity right = IndustryTestKit.chest(helper, SORTER.south());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.RESISTOR.toStack());
        IndustryTestKit.click(helper, player, SORTER, Direction.NORTH);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.COPPER_WIRE.toStack());
        IndustryTestKit.clickTopEdge(helper, player, SORTER, Direction.SOUTH);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "le filtre ne consomme rien");
        IndustryTestKit.motor(helper, MOTOR);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    IndustryTestKit.assertCount(helper, straight, Items.DIRT, 2);
                    IndustryTestKit.assertCount(helper, left, ModItems.RESISTOR.get(), 3);
                    IndustryTestKit.assertCount(helper, right, ModItems.COPPER_WIRE.get(), 4);
                })
                .thenExecute(() -> helper.assertTrue(from.isEmpty(), "tout est trié"))
                .thenSucceed();
    }

    /** Bus sous l'aiguillage : {@code RUN} = 1 et {@code SEL} = 1, donc à gauche, malgré les filtres. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void sorterObeysTheBus(GameTestHelper helper) {
        BlockPos sorter = SORTER.above();
        IndustryTestKit.line(helper, 5, 6, 2, 3);
        sorter(helper, sorter);
        helper.setBlock(SORTER, ModBlocks.BUS_CABLE_8.get());
        BlockPos board = SORTER.north();
        BoardTestKit.place(helper, board, Direction.WEST, BoardTestKit.constant(0b0011));
        ChestBlockEntity straight = IndustryTestKit.chest(helper, sorter.east());
        ChestBlockEntity left = IndustryTestKit.chest(helper, sorter.north());
        IndustryTestKit.motor(helper, MOTOR.above());
        drop(helper, FIRST.above(), new ItemStack(Items.IRON_INGOT));
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    List<Belt.Piece<ItemStack>> waiting = belt(helper, sorter).belt().pieces();
                    helper.assertValueEqual(waiting.size(), 1, "sans ordre, la pièce attend");
                    helper.assertValueEqual(waiting.getFirst().position(), Belt.MIDDLE, "au centre");
                    BoardTestKit.powerFromEast(helper, board);
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, left, Items.IRON_INGOT, 1))
                .thenExecute(() -> helper.assertTrue(straight.isEmpty(), "rien tout droit"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void sensorSeesOnlyItsFilter(GameTestHelper helper) {
        BlockPos sensor = new BlockPos(6, 1, 2);
        BlockPos cable = sensor.east();
        IndustryTestKit.line(helper, 5, 7, 1, 3);
        helper.setBlock(sensor, ModBlocks.OPTICAL_SENSOR.get().defaultBlockState()
                .setValue(OpticalSensorBlock.FACING, Direction.SOUTH));
        helper.setBlock(cable, ModBlocks.SIGNAL_CABLE.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.RESISTOR.toStack());
        IndustryTestKit.click(helper, player, sensor, Direction.NORTH);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    assertSensor(helper, cable, "0");
                    drop(helper, new BlockPos(6, 1, 3), new ItemStack(Items.DIRT));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    assertSensor(helper, cable, "0");
                    helper.setBlock(new BlockPos(6, 1, 3), Blocks.AIR);
                    IndustryTestKit.line(helper, 6, 6, 1, 3);
                    drop(helper, new BlockPos(6, 1, 3), ModItems.RESISTOR.toStack());
                })
                .thenIdle(5)
                .thenExecute(() -> assertSensor(helper, cable, "1"))
                .thenSucceed();
    }

    private static void assertSensor(GameTestHelper helper, BlockPos cable, String level) {
        helper.assertValueEqual(BoardManager.get(helper.getLevel()).signals().readingAt(helper.absolutePos(cable))
                .map(reading -> reading.word().text(0, reading.width())).orElse("aucun réseau"), level, "capteur");
    }

    /** Un clic pose la pile au milieu du segment, un clic à main vide la reprend. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void handPutsAndTakes(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 5, 1, 3);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 5));
        IndustryTestKit.click(helper, player, FIRST, Direction.UP);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "la pile est posée");
        helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 5), 5, "sur la bande");
        IndustryTestKit.click(helper, player, FIRST, Direction.UP);
        helper.assertValueEqual(player.getInventory().countItem(Items.IRON_INGOT), 5, "reprise");
        helper.assertTrue(belt(helper, FIRST).belt().isEmpty(), "bande vide");
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void piecesSurviveAReload(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 6, 1, 3);
        drop(helper, FIRST, new ItemStack(Items.IRON_INGOT, 7));
        CompoundTag saved = belt(helper, FIRST).saveCustomOnly(helper.getLevel().registryAccess());
        ConveyorBlockEntity other = belt(helper, FIRST.east());
        GridTestKit.load(helper, other, saved);
        helper.assertValueEqual(other.belt().pieces().size(), 1, "pièces relues");
        Belt.Piece<ItemStack> piece = other.belt().pieces().getFirst();
        helper.assertValueEqual(piece.load().getCount(), 7, "quantité");
        helper.assertValueEqual(piece.position(), Belt.MIDDLE, "position");
        helper.succeed();
    }

    /** Un tuyau d'un autre mod peut présenter plus qu'une pile : le surplus lui revient. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void oversizedStackIsSplit(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 5, 1, 3);
        ItemStack rest = belt(helper, FIRST).automation().insertItem(0, new ItemStack(Items.IRON_INGOT, 500), false);
        helper.assertValueEqual(rest.getCount(), 500 - 64, "rendus");
        helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 5), 64, "sur la bande");
        helper.succeed();
    }

    /** Un objet d'un mod retiré disparaît, mais seul. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void unknownItemLosesOnlyItself(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 5, 1, 3);
        belt(helper, FIRST).belt().add(new ItemStack(Items.DIRT, 3), Belt.Entry.BACK, 0.9);
        belt(helper, FIRST).belt().add(new ItemStack(Items.IRON_INGOT, 7), Belt.Entry.BACK, 0);
        CompoundTag saved = belt(helper, FIRST).saveCustomOnly(helper.getLevel().registryAccess());
        saved.getList("pieces", Tag.TAG_COMPOUND).getCompound(0).getCompound("item").putString("id", "absent:objet");
        GridTestKit.load(helper, belt(helper, FIRST), saved);
        helper.assertValueEqual(belt(helper, FIRST).belt().pieces().size(), 1, "pièces relues");
        helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 5), 7, "l'autre pièce est là");
        helper.succeed();
    }

    /** La ligne prend la cuisson d'un four, pas son minerai ni son charbon. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void lineTakesOnlyWhatAFurnaceCooked(GameTestHelper helper) {
        BlockPos oven = FIRST.west();
        helper.setBlock(oven, Blocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(oven);
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        furnace.setItem(1, new ItemStack(Items.LAVA_BUCKET)); // combustible en réserve
        IndustryTestKit.line(helper, 5, 7, 1, 3);
        IndustryTestKit.motor(helper, MOTOR);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(onBelts(helper, Items.IRON_INGOT, 5, 7), 2, "cuisson prise");
                    helper.assertTrue(furnace.getItem(1).is(Items.LAVA_BUCKET), "combustible en place");
                })
                .thenSucceed();
    }

    /** Une ligne qui arrive par le côté n'est pas une sortie ; changer un filtre libère la pièce qui attend. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void sorterNeverSendsIntoAFeeder(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 6, 1, 3);
        sorter(helper, SORTER);
        IndustryTestKit.conveyor(helper, SORTER.north(), Direction.SOUTH); // vient vers l'aiguillage
        ChestBlockEntity straight = IndustryTestKit.chest(helper, SORTER.east());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.RESISTOR.toStack());
        IndustryTestKit.clickTopEdge(helper, player, SORTER, Direction.EAST);
        IndustryTestKit.motor(helper, MOTOR);
        drop(helper, FIRST, new ItemStack(Items.IRON_INGOT));
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    Belt.Piece<ItemStack> piece = belt(helper, SORTER).belt().pieces().getFirst();
                    helper.assertValueEqual(piece.position(), Belt.MIDDLE, "elle attend au centre");
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    IndustryTestKit.clickTopEdge(helper, player, SORTER, Direction.EAST);
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, straight, Items.IRON_INGOT, 1))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 60)
    public static void brokenSegmentDropsItsPieces(GameTestHelper helper) {
        IndustryTestKit.line(helper, 5, 5, 1, 3);
        drop(helper, FIRST, new ItemStack(Items.IRON_INGOT, 7));
        helper.setBlock(FIRST, Blocks.AIR);
        helper.succeedWhen(() -> helper.assertItemEntityCountIs(Items.IRON_INGOT, FIRST, 2, 7));
    }
}
