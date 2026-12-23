package eu.teovidal.siliciumcraft.gametest;

import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ArmedCableBlock;
import eu.teovidal.siliciumcraft.block.BusCableBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalNetworks;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Bus entre cartes. {@code SENDER} regarde vers l'est, donc sa droite (sa sortie) est au nord, où se
 * trouve le câble ; {@code RECEIVER} est de l'autre côté du câble, et le reçoit par sa gauche.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BusGameTests {

    private static final BlockPos SENDER = new BlockPos(5, 1, 3);
    private static final BlockPos CABLE = SENDER.north();
    private static final BlockPos RECEIVER = CABLE.north();

    private static final long MAX_TEST_NS = 25_000_000_000L;

    /** @return le signal de redstone émis par la face nord (la droite) d'une carte tournée vers l'est */
    private static int output(GameTestHelper helper, BlockPos board) {
        return helper.getLevel().getSignal(helper.absolutePos(board), Direction.SOUTH);
    }

    private static String probe(GameTestHelper helper, BlockPos cable) {
        return BoardManager.get(helper.getLevel()).signals().readingAt(helper.absolutePos(cable))
                .map(reading -> reading.word().text(0, reading.width())).orElse("aucun réseau");
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void signalCableLinksTwoBoards(GameTestHelper helper) {
        for (BlockPos board : List.of(SENDER, RECEIVER)) {
            BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.inverter());
            BoardTestKit.power(helper, board);
        }
        helper.setBlock(CABLE, ModBlocks.SIGNAL_CABLE.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(probe(helper, CABLE), "1", "câble, A = 0"))
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertValueEqual(output(helper, RECEIVER), 0, "double inversion de 0");
                    helper.setBlock(SENDER.south(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(probe(helper, CABLE), "0", "câble, A = 1");
                    helper.assertValueEqual(output(helper, RECEIVER), 15, "double inversion de 1");
                    helper.setBlock(CABLE, Blocks.AIR);
                })
                .thenIdle(5)
                // Sans câble, l'entrée redevient une entrée de redstone, à 0.
                .thenExecute(() -> helper.assertValueEqual(output(helper, RECEIVER), 15, "câble coupé"))
                .thenSucceed();
    }

    /** Deux cartes accolées se touchent par leurs broches, sans câble. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void touchingBoardsAreLinked(GameTestHelper helper) {
        BlockPos neighbor = SENDER.north();
        for (BlockPos board : List.of(SENDER, neighbor)) {
            BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.inverter());
            BoardTestKit.power(helper, board);
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(output(helper, SENDER), 15, "première sortie"))
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertValueEqual(output(helper, neighbor), 0, "sortie, A = 0");
                    helper.setBlock(SENDER.south(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(5)
                .thenExecute(() -> helper.assertValueEqual(output(helper, neighbor), 15, "sortie, A = 1"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void eightBitsCrossTheBus(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.constant(0xA5));
        BoardTestKit.place(helper, RECEIVER, Direction.EAST, BoardTestKit.bus8());
        BlockPos after = RECEIVER.north();
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        helper.setBlock(after, ModBlocks.BUS_CABLE_8.get());
        BoardTestKit.power(helper, SENDER);
        BoardTestKit.power(helper, RECEIVER);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(probe(helper, after), "0xA5", "bus recopié"))
                .thenExecute(() -> {
                    helper.assertValueEqual(probe(helper, CABLE), "0xA5", "bus d'entrée");
                    helper.setBlock(SENDER, Blocks.AIR);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(probe(helper, CABLE), "0xZZ", "bus sans émetteur");
                    helper.assertValueEqual(probe(helper, after), "0xZZ", "un fil transmet un bus en l'air tel quel");
                })
                .thenSucceed();
    }

    /** Deux sorties opposées : X sur le câble, et le courant de court-circuit est facturé. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void opposedOutputsFight(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.inverter());
        // Tournée vers l'ouest : sa droite est au sud, donc sur le même câble ; sa gauche au nord.
        PcbBlockEntity high = BoardTestKit.place(helper, RECEIVER, Direction.WEST, BoardTestKit.inverter());
        helper.setBlock(CABLE, ModBlocks.SIGNAL_CABLE.get());
        helper.setBlock(SENDER.south(), Blocks.REDSTONE_BLOCK); // sa sortie : 0 ; l'autre : 1
        BoardTestKit.power(helper, SENDER);
        BoardTestKit.powerFromEast(helper, RECEIVER);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(probe(helper, CABLE), "X", "conflit"))
                .thenIdle(45) // deux périodes de mesure
                .thenExecute(() -> {
                    helper.assertTrue(high.powerW() >= 0.25, "P = " + high.powerW());
                    helper.assertValueEqual(high.activity(), BoardStatus.State.CONFLICT, "état");
                    helper.setBlock(RECEIVER.north(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(5)
                .thenExecute(() -> helper.assertValueEqual(probe(helper, CABLE), "0", "d'accord"))
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(high.powerW() < 0.01, "P = " + high.powerW()))
                .thenSucceed();
    }

    /** Un conflit présent un tick sur deux coûte la moitié d'un conflit permanent. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void flickeringConflictIsAveraged(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.inverter());
        PcbBlockEntity high = BoardTestKit.place(helper, RECEIVER, Direction.WEST, BoardTestKit.inverter());
        helper.setBlock(CABLE, ModBlocks.SIGNAL_CABLE.get());
        BoardTestKit.power(helper, SENDER);
        BoardTestKit.powerFromEast(helper, RECEIVER);
        helper.onEachTick(() -> helper.setBlock(SENDER.south(),
                helper.getTick() % 2 == 0 ? Blocks.REDSTONE_BLOCK : Blocks.AIR));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(probe(helper, CABLE), "X", "conflit"))
                .thenIdle(45) // deux périodes de mesure
                .thenExecute(() -> helper.assertTrue(Math.abs(high.powerW() - 0.125) < 0.01,
                        "P = " + high.powerW()))
                .thenSucceed();
    }

    /**
     * Chaîne A ┃ B ─ câble ─ C : au rechargement, C attend son alimentation pendant 5 s, et tout ce qui
     * lui est relié attend avec elle. Une carte jamais alimentée, elle, ne bloque personne.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void pausedBoardStallsWhatItIsLinkedTo(GameTestHelper helper) {
        BlockPos a = new BlockPos(5, 1, 6);
        BlockPos b = a.north();
        BlockPos c = b.north(2);
        for (BlockPos board : List.of(a, b, c)) {
            BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.inverter());
            BoardTestKit.power(helper, board);
        }
        BoardTestKit.place(helper, c.north(), Direction.EAST, BoardTestKit.inverter()); // sans courant
        helper.setBlock(b.north(), ModBlocks.SIGNAL_CABLE.get());
        PcbBlockEntity first = helper.getBlockEntity(a);
        PcbBlockEntity last = helper.getBlockEntity(c);
        CompoundTag[] saved = new CompoundTag[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(output(helper, c), 15, "C, après trois inversions"))
                .thenExecute(() -> {
                    saved[0] = last.saveCustomOnly(helper.getLevel().registryAccess());
                    helper.setBlock(c.west(), Blocks.AIR); // plus de courant
                })
                .thenWaitUntil(() -> helper.assertTrue(last.voltageV() == 0.0, "C encore alimentée"))
                .thenExecute(() -> GridTestKit.load(helper, last, saved[0]))
                .thenIdle(5)
                .thenExecute(() -> helper.setBlock(a.south(), Blocks.REDSTONE_BLOCK))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertValueEqual(output(helper, a), 15, "A attend C");
                    helper.assertValueEqual(first.activity(), BoardStatus.State.WAITING, "état de A");
                })
                .thenIdle(90) // C ne croit plus au retour du courant
                .thenExecute(() -> helper.assertValueEqual(output(helper, a), 0, "A repart"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void onlyEqualWidthsConnect(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.inverter());
        place(helper, SENDER.west(), ModBlocks.SIGNAL_CABLE.get());
        place(helper, CABLE, ModBlocks.BUS_CABLE_8.get());
        place(helper, CABLE.north(), ModBlocks.BUS_CABLE_8.get());
        place(helper, CABLE.east(), ModBlocks.BUS_CABLE_16.get());
        helper.succeedIf(() -> {
            assertArm(helper, SENDER.west(), Direction.EAST, false, "face d'alimentation");
            assertArm(helper, CABLE, Direction.SOUTH, true, "carte");
            assertArm(helper, CABLE, Direction.NORTH, true, "même largeur");
            assertArm(helper, CABLE, Direction.EAST, false, "largeur différente");
            assertArm(helper, CABLE.east(), Direction.WEST, false, "largeur différente");
        });
    }

    /** {@code setBlock} n'appelle pas la pose : on passe par la mise à jour des voisins. */
    private static void place(GameTestHelper helper, BlockPos pos, BusCableBlock cable) {
        BlockPos absolute = helper.absolutePos(pos);
        helper.getLevel().setBlockAndUpdate(absolute, Block
                .updateFromNeighbourShapes(cable.defaultBlockState(), helper.getLevel(), absolute));
    }

    private static void assertArm(GameTestHelper helper, BlockPos pos, Direction side, boolean arm, String what) {
        helper.assertTrue(helper.getBlockState(pos).getValue(ArmedCableBlock.PROPERTY_BY_DIRECTION.get(side))
                == arm, "bras " + side + " : " + what);
    }

    /**
     * Le chunk de l'émetteur est déchargé : le récepteur se fige avec sa valeur au lieu de lire un
     * câble en l'air, et reprend au retour, sans que sa sortie ait bougé.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100_000)
    public static void busFreezesWithItsUnloadedPart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos home = new ChunkPos(2800, 2800);
        // Le jeu garde en mémoire, inactifs, les chunks à moins de 14 d'un chunk forcé.
        ChunkPos far = new ChunkPos(home.x + 15, home.z);
        force(level, home, far, true);
        BlockPos receiver = new BlockPos(home.getMinBlockX() + 8, 100, home.getMinBlockZ() + 6);
        BlockPos sender = new BlockPos(far.getMinBlockX() + 8, 100, receiver.getZ() + 2);
        PcbBlockEntity[] before = new PcbBlockEntity[1];
        boolean[] watching = {false};
        long startNs = System.nanoTime();
        helper.onEachTick(() -> {
            helper.assertTrue(!watching[0] || level.getSignal(receiver, Direction.SOUTH) == 15,
                    "la sortie a changé");
            // Les ticks de ce serveur sont très courts : la vraie limite est en secondes.
            helper.assertTrue(System.nanoTime() - startNs < MAX_TEST_NS, "trop long");
        });

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isActive(level, receiver) && isActive(level, sender),
                        "Chunks pas encore actifs"))
                .thenExecute(() -> {
                    // Le monde de test est conservé d'un lancement à l'autre : on repart de vide.
                    BlockPos.betweenClosedStream(receiver.offset(-3, 0, -1), sender.offset(3, 0, 2))
                            .forEach(pos -> level.removeBlock(pos, false));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    buildBoard(level, receiver);
                    buildBoard(level, sender);
                    level.setBlockAndUpdate(sender.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    for (BlockPos pos = receiver.south(); pos.getX() <= sender.getX(); pos = pos.east()) {
                        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(
                                ModBlocks.SIGNAL_CABLE.get().defaultBlockState(), level, pos));
                    }
                })
                .thenWaitUntil(() -> helper.assertValueEqual(probeAt(level, receiver.south()), "0", "câble"))
                .thenIdle(5)
                .thenExecute(() -> {
                    watching[0] = true;
                    before[0] = (PcbBlockEntity) level.getBlockEntity(sender);
                    force(level, new ChunkPos(home.x + 1, home.z), far, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(before[0].isRemoved(), "Chunk pas encore déchargé"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(!level.hasChunk(far.x, far.z), "Le bus a rechargé le chunk");
                    force(level, home, far, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(isActive(level, sender)
                        && level.getBlockEntity(sender) instanceof PcbBlockEntity pcb && pcb.board().isPresent(),
                        "L'émetteur ne repart pas"))
                .thenIdle(40)
                .thenExecute(() -> {
                    watching[0] = false;
                    // Le bus est de nouveau vivant : un changement au loin arrive ici.
                    level.removeBlock(sender.south(), false);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(level.getSignal(receiver, Direction.SOUTH), 0, "bus reparti");
                    force(level, home, far, false);
                })
                .thenSucceed();
    }

    private static void force(ServerLevel level, ChunkPos from, ChunkPos to, boolean forced) {
        for (int x = from.x; x <= to.x; x++) {
            level.setChunkForced(x, from.z, forced);
        }
    }

    private static String probeAt(ServerLevel level, BlockPos cable) {
        SignalNetworks signals = BoardManager.get(level).signals();
        return signals.readingAt(cable).map(reading -> reading.word().text(0, reading.width())).orElse("aucun réseau");
    }

    private static boolean isActive(ServerLevel level, BlockPos pos) {
        return level.shouldTickBlocksAt(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    /** Un inverseur tourné vers l'est, avec son alimentation 12 V à l'ouest. */
    private static void buildBoard(ServerLevel level, BlockPos pos) {
        BoardDesign design = BoardTestKit.inverter();
        level.setBlockAndUpdate(pos, GridTestKit.machine(ModBlocks.PCB.get(), Direction.EAST));
        ItemStack stack = ModItems.PCB.toStack();
        BoardStacks.write(stack, design);
        level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
        BlockPos source = pos.west(2); // deux appareils ne se raccordent que par un câble
        level.setBlockAndUpdate(pos.west(), ModBlocks.COPPER_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(source,
                GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        GridTestKit.fill(level.getCapability(Capabilities.EnergyStorage.BLOCK, source, null));
    }
}
