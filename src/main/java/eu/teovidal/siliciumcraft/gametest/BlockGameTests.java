package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.GridTestKit.energy;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.machine;

import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CableBlock;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridConnectable;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Sauvegarde, butin et orientation des blocs. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BlockGameTests {

    private static final BlockPos TARGET = new BlockPos(4, 1, 4);

    /** f. Chaque BlockEntity relit exactement ce qu'elle a écrit. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyBlockEntityRoundTripsThroughNbt(GameTestHelper helper) {
        CompoundTag dynamo = new CompoundTag();
        dynamo.putInt("spin_ticks", 123);
        CompoundTag cable = new CompoundTag();
        cable.putDouble("heat_j", 500.0);
        CompoundTag source = new CompoundTag();
        source.putInt("energy_fe", 4321);
        source.putInt("setpoint_v", 48);
        source.putDouble("debt_j", 0.25);
        source.putBoolean("delivering", true);
        CompoundTag sink = new CompoundTag();
        sink.putInt("energy_fe", 1234);
        sink.putDouble("credit_j", 0.5);
        sink.putBoolean("charging", false);

        assertRoundTrip(helper, ModBlocks.HAND_CRANK_DYNAMO.get(), dynamo);
        assertRoundTrip(helper, ModBlocks.COPPER_CABLE.get(), cable);
        assertRoundTrip(helper, ModBlocks.LAMP.get(), new CompoundTag());
        assertRoundTrip(helper, ModBlocks.FE_TO_GRID_CONVERTER.get(), source);
        assertRoundTrip(helper, ModBlocks.GRID_TO_FE_CONVERTER.get(), sink);
        helper.succeed();
    }

    /** Pose le bloc, lui charge {@code data}, le sauvegarde et recrée une BlockEntity neuve. */
    private static void assertRoundTrip(GameTestHelper helper, Block block, CompoundTag data) {
        helper.setBlock(TARGET, block);
        BlockEntity original = helper.getBlockEntity(TARGET);
        GridTestKit.load(helper, original, data);
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = original.saveWithFullMetadata(registries);
        for (String key : data.getAllKeys()) {
            helper.assertTrue(data.get(key).equals(saved.get(key)),
                    block + " : « " + key + " » sauvegardé " + saved.get(key) + " au lieu de " + data.get(key));
        }
        BlockEntity copy = BlockEntity.loadStatic(original.getBlockPos(), original.getBlockState(), saved, registries);
        helper.assertTrue(copy != null && copy.getClass() == original.getClass(), block + " : type non recréé");
        helper.assertValueEqual(copy.saveWithFullMetadata(registries), saved, block + " après relecture");
        helper.setBlock(TARGET, Blocks.AIR);
    }

    /** g. Cassé à la pioche, chaque bloc redonne son item ; une machine cassée à la main, rien. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void brokenBlocksDropThemselves(GameTestHelper helper) {
        for (Block block : ModBlocks.all()) {
            boolean needsTool = block.defaultBlockState().requiresCorrectToolForDrops();
            assertDrops(helper, block, new ItemStack(Items.IRON_PICKAXE), 1);
            assertDrops(helper, block, ItemStack.EMPTY, needsTool ? 0 : 1);
        }
        helper.succeed();
    }

    /** Casse le bloc comme un joueur en survie et compte les items tombés. */
    private static void assertDrops(GameTestHelper helper, Block block, ItemStack tool, int expected) {
        helper.setBlock(TARGET, block);
        FakePlayer player = survivalPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool.copy());
        player.gameMode.destroyBlock(helper.absolutePos(TARGET));
        helper.assertBlockPresent(Blocks.AIR, TARGET);

        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(TARGET)).inflate(1.0));
        int count = drops.stream().filter(drop -> drop.getItem().is(block.asItem()))
                .mapToInt(drop -> drop.getItem().getCount()).sum();
        helper.assertValueEqual(count, expected, "items de " + block + " avec " + tool);
        helper.assertValueEqual(drops.size(), expected, "entités tombées pour " + block);
        drops.forEach(ItemEntity::discard);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** h. Pose par un joueur dans les quatre directions : la prise est du côté prévu, et lui seul. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void placementPutsGridPortOnExpectedSide(GameTestHelper helper) {
        for (Direction look : Direction.Plane.HORIZONTAL) {
            // Dynamo : manivelle vers le joueur, prise à l'opposé de lui.
            assertPort(helper, ModBlocks.HAND_CRANK_DYNAMO.get(), look, look);
            // Réseau → FE : le réseau entre par l'arrière.
            assertPort(helper, ModBlocks.GRID_TO_FE_CONVERTER.get(), look, look);
            // FE → réseau : la tension sort par l'avant, tourné vers le joueur.
            assertPort(helper, ModBlocks.FE_TO_GRID_CONVERTER.get(), look, look.getOpposite());
        }
        helper.succeed();
    }

    private static void assertPort(GameTestHelper helper, Block block, Direction look, Direction expected) {
        BlockPos floor = TARGET.below();
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(TARGET, Blocks.AIR);
        FakePlayer player = survivalPlayer(helper);
        player.setYRot(look.toYRot());
        ItemStack stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos clicked = helper.absolutePos(floor);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(clicked).add(0, 0.5, 0), Direction.UP, clicked, false)));

        helper.assertBlockPresent(block, TARGET);
        BlockState state = helper.getBlockState(TARGET);
        for (Direction side : Direction.values()) {
            helper.assertTrue(GridConnectable.canConnect(state, side) == (side == expected),
                    block + " posé en regardant " + look + " : prise attendue " + expected + ", face " + side);
        }
        // Un câble posé contre la prise tend un bras vers elle.
        BlockPos cable = TARGET.relative(expected);
        helper.setBlock(cable, ModBlocks.COPPER_CABLE.get());
        helper.getLevel().updateNeighborsAt(helper.absolutePos(TARGET), block);
        BlockState cableState = Block.updateFromNeighbourShapes(helper.getBlockState(cable),
                helper.getLevel(), helper.absolutePos(cable));
        helper.assertTrue(cableState.getValue(CableBlock.PROPERTY_BY_DIRECTION.get(expected.getOpposite())),
                "Pas de bras de câble vers " + block);
        helper.setBlock(cable, Blocks.AIR);
        helper.setBlock(TARGET, Blocks.AIR);
    }

    private static FakePlayer survivalPlayer(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }
}
