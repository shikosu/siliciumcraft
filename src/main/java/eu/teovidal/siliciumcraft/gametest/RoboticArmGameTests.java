package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.ArmMove;
import eu.teovidal.siliciumcraft.block.industry.ArmStatus;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Bras robotisé, tourné vers l'est : prise à l'ouest, connecteurs au nord et au sud. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class RoboticArmGameTests {

    private static final BlockPos ARM = new BlockPos(6, 1, 3);
    private static final BlockPos PICK = new BlockPos(8, 1, 4);
    private static final BlockPos PLACE = new BlockPos(6, 1, 6);

    private static RoboticArmBlockEntity arm(GameTestHelper helper) {
        helper.setBlock(ARM, GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), Direction.EAST));
        IndustryTestKit.power(helper, ARM.getX() - 1, ARM.getY(), ARM.getZ());
        return helper.getBlockEntity(ARM);
    }

    private static void teach(GameTestHelper helper, RoboticArmBlockEntity arm, BlockPos pick, BlockPos place) {
        helper.assertTrue(arm.teach(helper.absolutePos(pick), helper.absolutePos(place)), "mouvement refusé");
    }

    /** {@code RUN} = 1 par un inverseur au nord du bras ; un bloc de redstone sur son entrée l'arrête. */
    private static BlockPos runSignal(GameTestHelper helper) {
        BlockPos board = ARM.north(2);
        helper.setBlock(ARM.north(), ModBlocks.SIGNAL_CABLE.get());
        BoardTestKit.place(helper, board, Direction.WEST, BoardTestKit.inverter());
        BoardTestKit.powerFromEast(helper, board);
        return board.north();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void buttonRunsOneCycle(GameTestHelper helper) {
        ChestBlockEntity from = IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 40));
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(arm.status(), ArmStatus.NO_MOVES, "état");
                    teach(helper, arm, PICK, PLACE);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(arm.status(), ArmStatus.READY, "en Manuel, rien ne démarre seul");
                    arm.requestCycle();
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 16))
                .thenIdle(60)
                .thenExecute(() -> {
                    IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 16);
                    IndustryTestKit.assertCount(helper, from, Items.IRON_INGOT, 24);
                    helper.assertValueEqual(arm.status(), ArmStatus.READY, "un seul cycle");
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 800)
    public static void signalRunsTheArm(GameTestHelper helper) {
        ChestBlockEntity from = IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 40));
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        teach(helper, arm, PICK, PLACE);
        arm.toggleRemote();
        BlockPos stop = runSignal(helper);
        helper.startSequence()
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 40))
                .thenExecute(() -> {
                    helper.assertTrue(from.isEmpty(), "coffre vidé");
                    helper.setBlock(stop, Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(5)
                .thenExecute(() -> from.setItem(0, new ItemStack(Items.IRON_INGOT, 8)))
                .thenIdle(60)
                .thenExecute(() -> {
                    IndustryTestKit.assertCount(helper, from, Items.IRON_INGOT, 8);
                    helper.assertValueEqual(arm.status(), ArmStatus.READY, "RUN = 0");
                })
                .thenSucceed();
    }

    /** Une cellule complète : le bras nourrit une presse depuis une bande et un coffre, puis range la plaque. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void armServesAMachine(GameTestHelper helper) {
        BlockPos press = new BlockPos(8, 1, 3);
        BlockPos belt = new BlockPos(8, 1, 5);
        BlockPos copper = new BlockPos(7, 1, 6);
        IndustryTestKit.conveyor(helper, belt, Direction.EAST); // sans moteur : elle ne sert que de table
        helper.assertTrue(helper.<ConveyorBlockEntity>getBlockEntity(belt)
                .automation().insertItem(0, ModItems.LAMINATE.toStack(), false).isEmpty(), "bande pleine");
        IndustryTestKit.chest(helper, copper, new ItemStack(Items.COPPER_INGOT));
        ChestBlockEntity out = IndustryTestKit.chest(helper, PLACE.west());
        // Une seule ligne d'énergie : la presse a sa prise au nord, le bras à l'ouest.
        helper.setBlock(press, GridTestKit.machine(ModBlocks.LAMINATING_PRESS.get(), Direction.SOUTH));
        IndustryTestKit.power(helper, 8, 1, 2);
        helper.setBlock(ARM, GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), Direction.EAST));
        helper.setBlock(ARM.west(), ModBlocks.COPPER_CABLE.get());
        RoboticArmBlockEntity arm = helper.getBlockEntity(ARM);
        teach(helper, arm, belt, press);
        teach(helper, arm, copper, press);
        teach(helper, arm, press, PLACE.west());
        helper.onEachTick(() -> {
            if (arm.status() == ArmStatus.READY) {
                arm.requestCycle();
            }
        });
        helper.succeedWhen(() -> IndustryTestKit.assertCount(helper, out, ModItems.COPPER_CLAD.get(), 1));
    }

    /** Un four ne donne que sa cuisson : ni le minerai, ni le combustible. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void armLeavesTheOreInTheFurnace(GameTestHelper helper) {
        helper.setBlock(PICK, Blocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(PICK);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8)); // sans combustible, il ne cuit pas
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        teach(helper, arm, PICK, PLACE);
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(arm.status(), ArmStatus.WAITING, "état");
                    furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 3));
                })
                .thenWaitUntil(() -> helper.assertValueEqual(arm.status(), ArmStatus.READY, "état"))
                .thenExecute(arm::requestCycle)
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 3))
                .thenExecute(() -> helper.assertValueEqual(furnace.getItem(0).getCount(), 8, "minerai"))
                .thenSucceed();
    }

    /** Deux bras accolés se touchent par leurs broches : le câble posé sur l'autre face compte quand même. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void neighbourArmDoesNotHideTheCable(GameTestHelper helper) {
        IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 5));
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        helper.setBlock(ARM.south(), GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), Direction.EAST));
        teach(helper, arm, PICK, PLACE);
        arm.toggleRemote();
        runSignal(helper);
        helper.succeedWhen(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 5));
    }

    /** Un appui sur Cycle sans mouvement appris ne reste pas en mémoire. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void cycleWithoutMovesIsForgotten(GameTestHelper helper) {
        IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 5));
        IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        arm.requestCycle();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> teach(helper, arm, PICK, PLACE))
                .thenIdle(40)
                .thenExecute(() -> helper.assertValueEqual(arm.status(), ArmStatus.READY, "état"))
                .thenSucceed();
    }

    /** Dépose pleine en route : le bras garde la pièce, et la rend si on le casse. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void blockedArmLosesNothing(GameTestHelper helper) {
        IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 5));
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity arm = arm(helper);
        teach(helper, arm, PICK, PLACE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(arm.status(), ArmStatus.READY, "état"))
                .thenExecute(arm::requestCycle)
                .thenWaitUntil(() -> helper.assertValueEqual(arm.held().getCount(), 5, "pièce tenue"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < to.getContainerSize(); slot++) {
                        to.setItem(slot, new ItemStack(Items.DIRT, 64));
                    }
                })
                .thenWaitUntil(() -> helper.assertValueEqual(arm.status(), ArmStatus.BLOCKED, "état"))
                .thenExecute(() -> helper.setBlock(ARM, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertItemEntityCountIs(Items.IRON_INGOT, ARM, 3, 5))
                .thenSucceed();
    }

    /** Un rechargement au milieu d'un trajet ne perd ni la pièce, ni la position. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void armResumesAfterAReload(GameTestHelper helper) {
        IndustryTestKit.chest(helper, PICK, new ItemStack(Items.IRON_INGOT, 5));
        ChestBlockEntity to = IndustryTestKit.chest(helper, PLACE);
        RoboticArmBlockEntity[] arm = {arm(helper)};
        teach(helper, arm[0], PICK, PLACE);
        arm[0].setFilter(0, new ItemStack(Items.IRON_INGOT, 3));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(arm[0].status(), ArmStatus.READY, "état"))
                .thenExecute(() -> arm[0].requestCycle())
                .thenWaitUntil(() -> helper.assertValueEqual(arm[0].held().getCount(), 5, "pièce tenue"))
                .thenIdle(5)
                .thenExecute(() -> {
                    CompoundTag saved = arm[0].saveCustomOnly(helper.getLevel().registryAccess());
                    double yaw = arm[0].pose(0).yawRad();
                    arm[0].setFilter(0, ItemStack.EMPTY);
                    GridTestKit.load(helper, arm[0], saved);
                    ArmMove move = arm[0].moves().getFirst();
                    helper.assertTrue(move.filter().is(Items.IRON_INGOT), "filtre relu");
                    helper.assertValueEqual(arm[0].pose(0).yawRad(), yaw, "angle");
                })
                .thenWaitUntil(() -> IndustryTestKit.assertCount(helper, to, Items.IRON_INGOT, 5))
                .thenSucceed();
    }

    private static void show(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos target = helper.absolutePos(pos);
        player.getMainHandItem().onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void pendantTeachesWithinReach(GameTestHelper helper) {
        IndustryTestKit.chest(helper, PICK);
        IndustryTestKit.chest(helper, PLACE);
        BlockPos far = new BlockPos(11, 1, 3);
        IndustryTestKit.chest(helper, far);
        BlockPos stone = new BlockPos(7, 1, 3);
        helper.setBlock(stone, Blocks.STONE);
        RoboticArmBlockEntity arm = arm(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.TEACH_PENDANT.toStack());
        show(helper, player, PICK); // sans bras relié : refusé
        show(helper, player, ARM);
        show(helper, player, far);
        show(helper, player, stone);
        show(helper, player, PICK);
        show(helper, player, PICK); // la même : refusé
        helper.assertTrue(arm.moves().isEmpty(), "rien d'appris encore");
        show(helper, player, PLACE);
        helper.assertValueEqual(arm.moves().size(), 1, "mouvements");
        helper.assertValueEqual(arm.moves().getFirst().pick(), PICK.subtract(ARM), "prise");
        helper.assertValueEqual(arm.moves().getFirst().place(), PLACE.subtract(ARM), "dépose");
        helper.succeed();
    }
}
