package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlock;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlockEntity;
import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.cleanroom.RoomStatus;
import eu.teovidal.siliciumcraft.cleanroom.WorldProbe;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Salle blanche. La structure vide fait 16×5×8 et ses couches vont de y = 1 à 5. Le ciel est laissé
 * ouvert ({@code skyAccess}) : sinon un plafond de barrières refermerait une salle percée.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class CleanRoomGameTests {

    private static final BlockPos SOURCE = new BlockPos(0, 3, 1);
    private static final BlockPos FILTER = new BlockPos(1, 3, 3);
    private static final BlockPos CENTER = new BlockPos(3, 3, 3);
    private static final BlockPos HOLE = new BlockPos(5, 3, 3);

    /** Pièce de 3×3×3 à l'intérieur, filtre dans la paroi ouest, alimenté par l'extérieur. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1500, skyAccess = true)
    public static void sealedRoomGetsCleanThenDirtyWhenPierced(GameTestHelper helper) {
        buildRoom(helper);
        placeFilter(helper, FILTER, Direction.EAST);
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.SOUTH));
        helper.setBlock(new BlockPos(0, 3, 2), ModBlocks.COPPER_CABLE.get());
        helper.setBlock(new BlockPos(0, 3, 3), ModBlocks.COPPER_CABLE.get());
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", 24);
        GridTestKit.load(helper, helper.getBlockEntity(SOURCE), tag);
        GridTestKit.fill(GridTestKit.energy(helper, SOURCE));
        CleanRoomFilterBlockEntity filter = helper.getBlockEntity(FILTER);
        CleanRoomManager rooms = CleanRoomManager.get(helper.getLevel());

        helper.startSequence()
                .thenWaitUntil(() -> {
                    int iso = CleanRooms.isoClass(helper.getLevel(), helper.absolutePos(CENTER));
                    helper.assertTrue(iso <= 8, "classe " + iso + ", " + rooms.status(filter));
                })
                .thenExecute(() -> {
                    RoomStatus status = rooms.status(filter);
                    helper.assertValueEqual(status.volumeM3(), 27, "volume");
                    helper.assertTrue(filter.saveWithoutMetadata(helper.getLevel().registryAccess())
                            .getDouble("particles_per_m3") < 3_600_000, "concentration non sauvegardée");
                    helper.setBlock(HOLE, Blocks.AIR);
                })
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(rooms.status(filter).result(), RoomScanner.Result.OPEN, "état");
                    helper.assertValueEqual(CleanRooms.isoClass(helper.getLevel(), helper.absolutePos(CENTER)), 9,
                            "classe après percement");
                })
                .thenSucceed();
    }

    private static void buildRoom(GameTestHelper helper) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                for (int z = 1; z <= 5; z++) {
                    boolean shell = x == 1 || x == 5 || y == 1 || y == 5 || z == 1 || z == 5;
                    if (shell) {
                        helper.setBlock(new BlockPos(x, y, z), z == 1 ? Blocks.GLASS : Blocks.STONE);
                    }
                }
            }
        }
    }

    private static CleanRoomFilterBlockEntity placeFilter(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ModBlocks.CLEAN_ROOM_FILTER.get().defaultBlockState()
                .setValue(CleanRoomFilterBlock.FACING, facing));
        return helper.getBlockEntity(pos);
    }

    /** Boucher un filtre sur deux ne fait pas disparaître la salle, pas même un instant. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400, skyAccess = true)
    public static void blockingOneFilterKeepsTheRoom(GameTestHelper helper) {
        buildRoom(helper);
        CleanRoomFilterBlockEntity first = placeFilter(helper, FILTER, Direction.EAST);
        CleanRoomFilterBlockEntity second = placeFilter(helper, HOLE, Direction.WEST);
        CleanRoomManager rooms = CleanRoomManager.get(helper.getLevel());
        Runnable detected = () -> helper.assertValueEqual(rooms.status(second).result(),
                RoomScanner.Result.ENCLOSED, "salle vue du filtre resté libre");
        helper.startSequence()
                .thenWaitUntil(detected)
                .thenExecute(() -> helper.setBlock(FILTER.east(), Blocks.STONE))
                // Plus de deux vérifications : chaque filtre a eu l'occasion de lancer la sienne.
                .thenExecuteFor(120, detected)
                .thenExecute(() -> {
                    helper.assertValueEqual(rooms.status(first).result(), RoomScanner.Result.BLOCKED, "bouché");
                    helper.assertValueEqual(rooms.status(second).volumeM3(), 26, "volume sans la case bouchée");
                })
                .thenSucceed();
    }

    /** Ce que le balayage lit dans le monde : verre, porte, câble posé ou traversant. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void worldCellsAreClassified(GameTestHelper helper) {
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                helper.setBlock(new BlockPos(2, y, z), Blocks.STONE);
            }
        }
        BlockPos crossing = new BlockPos(2, 2, 2);
        helper.setBlock(crossing, ModBlocks.COPPER_CABLE.get());
        BlockPos floor = new BlockPos(6, 1, 2);
        helper.setBlock(floor, ModBlocks.COPPER_CABLE.get());
        BlockPos glass = new BlockPos(8, 1, 2);
        helper.setBlock(glass, Blocks.GLASS);
        BlockPos door = new BlockPos(10, 1, 2);
        helper.setBlock(door, Blocks.OAK_DOOR);
        assertCell(helper, crossing, RoomScanner.Cell.POROUS);
        assertCell(helper, floor, RoomScanner.Cell.AIR);
        assertCell(helper, glass, RoomScanner.Cell.WALL);
        assertCell(helper, door, RoomScanner.Cell.DOOR);
        helper.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.OPEN, true));
        assertCell(helper, door, RoomScanner.Cell.OPEN_DOOR);
        helper.succeed();
    }

    private static void assertCell(GameTestHelper helper, BlockPos pos, RoomScanner.Cell expected) {
        BlockPos at = helper.absolutePos(pos);
        RoomScanner.Cell cell = new WorldProbe(helper.getLevel())
                .cell(new RoomScanner.Pos(at.getX(), at.getY(), at.getZ()));
        helper.assertValueEqual(cell, expected, "case " + pos.toShortString());
    }
}
