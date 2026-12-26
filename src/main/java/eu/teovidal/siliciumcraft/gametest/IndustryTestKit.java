package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Outils communs aux GameTests de l'industrie. */
final class IndustryTestKit {

    private IndustryTestKit() {
        // Classe utilitaire : pas d'instance.
    }

    /** Source 24 V à l'ouest, reliée par câble jusqu'à la case {@code (toX, y, z)} comprise. */
    static void power(GameTestHelper helper, int toX, int y, int z) {
        BlockPos source = new BlockPos(1, y, z);
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", 24);
        GridTestKit.load(helper, helper.getBlockEntity(source), tag);
        GridTestKit.fill(GridTestKit.energy(helper, source));
        GridTestKit.cableLine(helper, 2, toX, y, z);
    }

    /** Moteur tourné vers le nord, alimenté par sa prise au sud. */
    static ConveyorMotorBlockEntity motor(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.CONVEYOR_MOTOR.get(), Direction.NORTH));
        power(helper, pos.getX(), pos.getY(), pos.getZ() + 1);
        return helper.getBlockEntity(pos);
    }

    static void conveyor(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, Block.updateFromNeighbourShapes(
                ModBlocks.CONVEYOR.get().defaultBlockState().setValue(ConveyorBlock.FACING, facing),
                helper.getLevel(), helper.absolutePos(pos)));
    }

    /** Ligne vers l'est, bornes comprises. */
    static void line(GameTestHelper helper, int fromX, int toX, int y, int z) {
        for (int x = fromX; x <= toX; x++) {
            conveyor(helper, new BlockPos(x, y, z), Direction.EAST);
        }
    }

    static ChestBlockEntity chest(GameTestHelper helper, BlockPos pos, ItemStack... content) {
        helper.setBlock(pos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        for (int i = 0; i < content.length; i++) {
            chest.setItem(i, content[i]);
        }
        return chest;
    }

    static void assertCount(GameTestHelper helper, ChestBlockEntity chest, Item item, int count) {
        helper.assertValueEqual(chest.countItem(item), count, item + " dans le coffre "
                + helper.relativePos(chest.getBlockPos()).toShortString());
    }

    /** Clic droit sur une face, objet en main. */
    static void click(GameTestHelper helper, Player player, BlockPos pos, Direction side) {
        click(helper, player, pos, side, Vec3.atLowerCornerOf(side.getNormal()).scale(0.5));
    }

    /** Clic droit sur le dessus, près d'un bord. */
    static void clickTopEdge(GameTestHelper helper, Player player, BlockPos pos, Direction edge) {
        click(helper, player, pos, Direction.UP,
                Vec3.atLowerCornerOf(edge.getNormal()).scale(0.4).add(0, ConveyorBlock.SURFACE - 0.5, 0));
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos, Direction side, Vec3 fromCenter) {
        BlockPos target = helper.absolutePos(pos);
        helper.useBlock(pos, player,
                new BlockHitResult(Vec3.atCenterOf(target).add(fromCenter), side, target, false));
    }
}
