package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlock;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.cleanroom.RoomStatus;
import eu.teovidal.siliciumcraft.cleanroom.WorldProbe;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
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
        CleanRoomFilterBlockEntity filter = placePoweredFilter(helper);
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

    /**
     * Les machines à lots sont des blocs pleins, donc des parois. Elles comptent pourtant l'air de la salle où
     * s'ouvrent leurs ports, par le dessus ou par la façade ; et la salle reste fermée. Un port resté dehors
     * suffit à salir le lot.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2000, skyAccess = true)
    public static void lotMachinesUseTheAirOfTheRoom(GameTestHelper helper) {
        buildRoom(helper);
        CleanRoomFilterBlockEntity filter = placePoweredFilter(helper);
        AssemblyMachineBlockEntity inside = AssemblyGameTests.place(helper, AssemblyKind.PHOTO_CELL,
                new BlockPos(2, 2, 2), 48);
        for (int x = 2; x <= 4; x++) {
            helper.setBlock(new BlockPos(x, 2, 3), Blocks.STONE); // façade bouchée : seul le dessus donne sur la salle
        }
        AssemblyMachineBlockEntity inWall = placeProcessCell(helper, new BlockPos(5, 4, 2), Direction.WEST);
        // Elle traverse le mur ouest : sa première case est dans la salle, ses ports n'y donnent pas.
        AssemblyMachineBlockEntity across = placeProcessCell(helper, new BlockPos(2, 3, 4), Direction.NORTH);
        // La même, mais dehors : elle travaille à l'air libre.
        AssemblyMachineBlockEntity outside = AssemblyGameTests.place(helper, AssemblyKind.PROCESS_CELL,
                new BlockPos(10, 2, 3), 48);
        CleanRoomManager rooms = CleanRoomManager.get(helper.getLevel());
        helper.startSequence()
                .thenWaitUntil(() -> {
                    int iso = CleanRooms.isoClass(helper.getLevel(), helper.absolutePos(CENTER));
                    helper.assertTrue(iso <= 8, "classe " + iso + ", " + rooms.status(filter));
                })
                .thenExecute(() -> {
                    AssemblyGameTests.put(inside, AssemblyKind.FIRST_SUPPLY_SLOT, ModItems.CONTACT_ALIGNER.toStack());
                    AssemblyGameTests.put(inside, AssemblyKind.SECOND_SUPPLY_SLOT, LotGameTests.maskItem());
                    AssemblyGameTests.put(inside, LotGameTests.RESIST, ModItems.PHOTORESIST.toStack());
                    AssemblyGameTests.put(inside, 0, LotGameTests.pod(0, false, LotGameTests.NEW_DEFECTS, 1));
                    inside.requestCycle();
                    for (AssemblyMachineBlockEntity process : List.of(inWall, across, outside)) {
                        AssemblyGameTests.put(process, AssemblyKind.FIRST_SUPPLY_SLOT, ModItems.PROCESS_GAS.toStack());
                        AssemblyGameTests.put(process, 0, LotGameTests.pod(0, true, LotGameTests.NEW_DEFECTS, 1));
                        process.requestCycle();
                    }
                })
                .thenWaitUntil(() -> List.of(inside, inWall, across, outside).forEach(machine -> helper.assertTrue(
                        !AssemblyGameTests.output(machine).isEmpty(), machine.kind() + " : " + machine.status())))
                .thenExecute(() -> {
                    helper.assertValueEqual(rooms.status(filter).result(), RoomScanner.Result.ENCLOSED, "salle");
                    // De ISO 8 aux classes plus fines, l'arrondi donne le même nombre de défauts au tier 1.
                    assertAddedDefects(helper, outside, CleanAir.OPEN_AIR_ISO, "dehors");
                    assertAddedDefects(helper, across, CleanAir.OPEN_AIR_ISO, "à cheval sur le mur");
                    assertAddedDefects(helper, inside, 8, "posée dans la salle, façade bouchée");
                    assertAddedDefects(helper, inWall, 8, "encastrée dans le mur");
                })
                .thenSucceed();
    }

    /** Îlot de procédés à la façade tournée vers {@code front}, alimenté par son dos. */
    private static AssemblyMachineBlockEntity placeProcessCell(GameTestHelper helper, BlockPos entry,
                                                               Direction front) {
        AssemblyKind kind = AssemblyKind.PROCESS_CELL;
        BlockState state = GridTestKit.machine(ModBlocks.assemblyOf(kind), front);
        for (int part = 0; part < kind.cells(); part++) {
            helper.setBlock(entry.relative(AssemblyMachineBlock.flow(state), part),
                    state.setValue(AssemblyMachineBlock.PART, part));
        }
        AssemblyGameTests.power(helper, entry.relative(front.getOpposite()), front, (int) kind.nominalV());
        return helper.getBlockEntity(entry);
    }

    private static void assertAddedDefects(GameTestHelper helper, AssemblyMachineBlockEntity machine, int iso,
                                           String where) {
        int defects = AssemblyGameTests.output(machine).get(ModDataComponents.POD).wafer().defects();
        helper.assertValueEqual(defects - LotGameTests.NEW_DEFECTS, LotProcesses.addedDefects(Lithography.T1, iso),
                "défauts ajoutés, machine " + where);
    }

    /** Filtre du mur ouest, sous 24 V. */
    private static CleanRoomFilterBlockEntity placePoweredFilter(GameTestHelper helper) {
        CleanRoomFilterBlockEntity filter = placeFilter(helper, FILTER, Direction.EAST);
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.SOUTH));
        helper.setBlock(new BlockPos(0, 3, 2), ModBlocks.COPPER_CABLE.get());
        helper.setBlock(new BlockPos(0, 3, 3), ModBlocks.COPPER_CABLE.get());
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", 24);
        GridTestKit.load(helper, helper.getBlockEntity(SOURCE), tag);
        GridTestKit.fill(GridTestKit.energy(helper, SOURCE));
        return filter;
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

    /** Des câbles côte à côte dans la paroi fuient, chacun pour soi, sans ouvrir la salle : {@code docs/07-FABRICATION.md}. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400, skyAccess = true)
    public static void cablesThroughTheWallOnlyLeak(GameTestHelper helper) {
        buildRoom(helper);
        CleanRoomFilterBlockEntity filter = placeFilter(helper, FILTER, Direction.EAST);
        helper.setBlock(HOLE, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(HOLE.north(), ModBlocks.COPPER_CABLE.get());
        CleanRoomManager rooms = CleanRoomManager.get(helper.getLevel());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(rooms.status(filter).result(),
                        RoomScanner.Result.ENCLOSED, "salle"))
                .thenExecute(() -> {
                    helper.assertValueEqual(rooms.status(filter).volumeM3(), 27, "volume");
                    helper.assertValueEqual(rooms.status(filter).leaks(), 2, "fuites");
                })
                .thenSucceed();
    }

    /** Un câble au sol sous un bloc plein est entouré comme dans une paroi, mais il reste dans la salle. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400, skyAccess = true)
    public static void cablesInsideTheRoomDoNotLeak(GameTestHelper helper) {
        buildRoom(helper);
        CleanRoomFilterBlockEntity filter = placeFilter(helper, FILTER, Direction.EAST);
        BlockPos floor = CENTER.below();
        for (BlockPos cable : List.of(floor.west(), floor, floor.east())) {
            helper.setBlock(cable, ModBlocks.NETWORK_CABLE.get());
        }
        helper.setBlock(CENTER, Blocks.STONE); // à la place d'une machine de ligne
        assertCell(helper, floor, RoomScanner.Cell.POROUS);
        CleanRoomManager rooms = CleanRoomManager.get(helper.getLevel());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(rooms.status(filter).result(),
                        RoomScanner.Result.ENCLOSED, "salle"))
                .thenExecute(() -> helper.assertValueEqual(rooms.status(filter).leaks(), 0, "fuites"))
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
        BlockPos floor = new BlockPos(6, 1, 2);
        for (Block cable : List.of(ModBlocks.COPPER_CABLE.get(), ModBlocks.POWER_CABLE.get(),
                ModBlocks.SIGNAL_CABLE.get(), ModBlocks.NETWORK_CABLE.get())) {
            helper.setBlock(crossing, cable);
            helper.setBlock(floor, cable);
            assertCell(helper, crossing, RoomScanner.Cell.POROUS);
            assertCell(helper, floor, RoomScanner.Cell.AIR);
        }
        BlockPos glass = new BlockPos(8, 1, 2);
        helper.setBlock(glass, Blocks.GLASS);
        BlockPos door = new BlockPos(10, 1, 2);
        helper.setBlock(door, Blocks.OAK_DOOR);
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
        helper.assertValueEqual(cell, expected, helper.getBlockState(pos).getBlock() + " en " + pos.toShortString());
    }
}
