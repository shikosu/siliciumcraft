package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ContactorBlock;
import eu.teovidal.siliciumcraft.block.ContactorBlockEntity;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Contacteur de puissance. Montage de base le long de x : source, câble, contacteur (avant vers l'est),
 * câble, lampe ; le signal est un bloc de redstone posé au sud du contacteur.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ContactorGameTests {

    private static final BlockPos SOURCE = new BlockPos(0, 1, 2);
    private static final BlockPos BACK_CABLE = new BlockPos(1, 1, 2);
    private static final BlockPos CONTACTOR = new BlockPos(2, 1, 2);
    private static final BlockPos FRONT_CABLE = new BlockPos(3, 1, 2);
    private static final BlockPos LAMP = new BlockPos(4, 1, 2);
    /** Ticks laissés au contacteur puis au réseau pour suivre un changement de signal établi. */
    private static final int SETTLE_TICKS = 8;

    private static void source(GameTestHelper helper) {
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        GridTestKit.fill(GridTestKit.energy(helper, SOURCE));
    }

    private static void contactor(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.CONTACTOR.get(), Direction.EAST));
    }

    private static void line(GameTestHelper helper) {
        source(helper);
        helper.setBlock(BACK_CABLE, ModBlocks.COPPER_CABLE.get());
        helper.setBlock(FRONT_CABLE, ModBlocks.COPPER_CABLE.get());
        // Après les câbles : sa pose leur fait dessiner leurs bras ({@code setBlock} ne le fait pas pour eux).
        contactor(helper, CONTACTOR);
        helper.setBlock(LAMP, ModBlocks.LAMP.get());
    }

    private static void signal(GameTestHelper helper, BlockPos contactor, boolean on) {
        helper.setBlock(contactor.south(), on ? Blocks.REDSTONE_BLOCK : Blocks.AIR);
    }

    private static boolean closed(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(ContactorBlock.CLOSED);
    }

    /** Les deux câbles gardent leur bras vers les bornes. */
    private static void assertArms(GameTestHelper helper) {
        helper.assertTrue(helper.getBlockState(BACK_CABLE)
                .getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "bras arrière absent");
        helper.assertTrue(helper.getBlockState(FRONT_CABLE)
                .getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.WEST)), "bras avant absent");
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void contactorSwitchesALamp(GameTestHelper helper) {
        line(helper);
        ContactorBlockEntity contactor = helper.getBlockEntity(CONTACTOR);
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, LAMP, false);
                    assertArms(helper);
                    signal(helper, CONTACTOR, true);
                })
                .thenIdle(1)
                .thenExecute(() -> helper.assertTrue(!closed(helper, CONTACTOR), "fermé sans délai"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(closed(helper, CONTACTOR), "resté ouvert");
                    GridTestKit.assertLit(helper, LAMP, true);
                    assertArms(helper);
                    // Aucune résistance propre : la lampe reçoit ce que le câble lui apporte.
                    helper.assertTrue(contactor.voltageV() > 11 && Math.abs(contactor.currentA()) > 0.5,
                            "mesure " + contactor.voltageV() + " V, " + contactor.currentA() + " A");
                    signal(helper, CONTACTOR, false);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(!closed(helper, CONTACTOR), "resté fermé");
                    GridTestKit.assertLit(helper, LAMP, false);
                    assertArms(helper);
                    helper.setBlock(CONTACTOR, Blocks.AIR);
                    helper.assertTrue(!helper.getBlockState(BACK_CABLE)
                            .getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "bras resté");
                })
                .thenSucceed();
    }

    /** Posé à côté d'un signal déjà présent, il se ferme. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void contactorPlacedOnASignalCloses(GameTestHelper helper) {
        signal(helper, CONTACTOR, true);
        line(helper);
        helper.startSequence()
                .thenWaitUntil(() -> GridTestKit.assertLit(helper, LAMP, true))
                .thenSucceed();
    }

    /**
     * Un signal qui change à chaque tick ne fait pas bouger les contacts, donc ne reconstruit rien ; une
     * horloge plus lente les fait suivre, sans jamais dépasser la cadence de l'appareil.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void flickeringSignalIsFiltered(GameTestHelper helper) {
        line(helper);
        long[] last = {Long.MIN_VALUE / 2, Long.MAX_VALUE};
        boolean[] was = {false};
        int[] switches = {0};
        var sequence = helper.startSequence().thenIdle(SETTLE_TICKS);
        for (int i = 0; i < 40; i++) {
            boolean on = i % 2 == 0;
            sequence.thenExecuteAfter(1, () -> {
                signal(helper, CONTACTOR, on);
                helper.assertTrue(!closed(helper, CONTACTOR), "a suivi un signal d'un tick");
            });
        }
        // Horloge de 2 ticks haut, 2 ticks bas.
        for (int i = 0; i < 40; i++) {
            boolean on = i % 4 < 2;
            sequence.thenExecuteAfter(1, () -> {
                signal(helper, CONTACTOR, on);
                if (closed(helper, CONTACTOR) != was[0]) {
                    was[0] = !was[0];
                    switches[0]++;
                    long now = helper.getTick();
                    last[1] = Math.min(last[1], now - last[0]);
                    last[0] = now;
                }
            });
        }
        sequence.thenExecute(() -> {
                    helper.assertTrue(last[1] >= ContactorBlock.MIN_HOLD_TICKS, "écart " + last[1]);
                    helper.assertTrue(switches[0] <= 10, "manœuvres " + switches[0]);
                    signal(helper, CONTACTOR, true);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(closed(helper, CONTACTOR), "bloqué après le clignotement");
                    GridTestKit.assertLit(helper, LAMP, true);
                })
                .thenSucceed();
    }

    /** Deux contacteurs en série : la lampe ne s'allume que si les deux sont fermés. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void contactorsInSeries(GameTestHelper helper) {
        BlockPos second = FRONT_CABLE.east();
        BlockPos lamp = second.east(2);
        source(helper);
        helper.setBlock(BACK_CABLE, ModBlocks.COPPER_CABLE.get());
        contactor(helper, CONTACTOR);
        helper.setBlock(FRONT_CABLE, ModBlocks.COPPER_CABLE.get());
        contactor(helper, second);
        helper.setBlock(second.east(), ModBlocks.COPPER_CABLE.get());
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        var sequence = helper.startSequence();
        for (boolean[] state : new boolean[][] {{true, false}, {false, true}, {true, true}, {false, false}}) {
            sequence.thenExecute(() -> {
                signal(helper, CONTACTOR, state[0]);
                signal(helper, second, state[1]);
            }).thenIdle(SETTLE_TICKS).thenExecute(() -> GridTestKit.assertLit(helper, lamp, state[0] && state[1]));
        }
        sequence.thenSucceed();
    }

    /**
     * Les deux bornes reliées entre elles par un câble qui fait le tour : un seul réseau, que le
     * contacteur soit ouvert ou fermé, et la lampe reste alimentée.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void contactorBridgedByItsOwnLine(GameTestHelper helper) {
        line(helper);
        for (int x = BACK_CABLE.getX(); x <= FRONT_CABLE.getX(); x++) {
            helper.setBlock(new BlockPos(x, 1, 1), ModBlocks.COPPER_CABLE.get());
        }
        var sequence = helper.startSequence().thenIdle(SETTLE_TICKS)
                .thenExecute(() -> GridTestKit.assertLit(helper, LAMP, true));
        for (boolean on : new boolean[] {true, false, true}) {
            sequence.thenExecute(() -> signal(helper, CONTACTOR, on)).thenIdle(SETTLE_TICKS).thenExecute(() -> {
                helper.assertValueEqual(closed(helper, CONTACTOR), on, "contacts");
                GridTestKit.assertLit(helper, LAMP, true);
            });
        }
        sequence.thenSucceed();
    }

    /**
     * Déchargement réel : un contacteur fermé le reste et réalimente sa lampe ; si sa commande a disparu
     * sans qu'il l'apprenne, il la relit au chargement et s'ouvre.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100_000)
    public static void contactorSurvivesChunkReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(2600, 2600);
        level.setChunkForced(chunk.x, chunk.z, true);
        BlockPos source = new BlockPos(chunk.getMinBlockX() + 2, 100, chunk.getMinBlockZ() + 2);
        BlockPos contactor = source.east(2);
        BlockPos lamp = source.east(4);
        BlockPos power = contactor.south();
        BlockEntity[] before = new BlockEntity[1];

        var sequence = helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.shouldTickBlocksAt(contactor), "Chunk pas encore actif"))
                .thenExecute(() -> {
                    for (BlockPos pos : BlockPos.betweenClosed(source, lamp.south())) {
                        level.removeBlock(pos, false);
                    }
                    level.setBlockAndUpdate(source,
                            GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
                    level.setBlockAndUpdate(source.east(), ModBlocks.COPPER_CABLE.get().defaultBlockState());
                    level.setBlockAndUpdate(contactor,
                            GridTestKit.machine(ModBlocks.CONTACTOR.get(), Direction.EAST));
                    level.setBlockAndUpdate(source.east(3), ModBlocks.COPPER_CABLE.get().defaultBlockState());
                    level.setBlockAndUpdate(lamp, ModBlocks.LAMP.get().defaultBlockState());
                    level.setBlockAndUpdate(power, Blocks.REDSTONE_BLOCK.defaultBlockState());
                    level.getCapability(Capabilities.EnergyStorage.BLOCK,
                            source, null).receiveEnergy(10_000, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(lit(level, lamp), "lampe éteinte avant déchargement"));
        for (boolean keepSignal : new boolean[] {true, false}) {
            sequence.thenExecute(() -> {
                        before[0] = level.getBlockEntity(contactor);
                        if (!keepSignal) { // sans prévenir les voisins, comme une commande d'un autre chunk
                            level.setBlock(power, Blocks.AIR.defaultBlockState(),
                                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
                        level.setChunkForced(chunk.x, chunk.z, false);
                    })
                    .thenWaitUntil(() -> helper.assertTrue(before[0].isRemoved()
                            && !GridManager.get(level).isTracked(contactor), "Chunk pas encore déchargé"))
                    .thenIdle(5)
                    .thenExecute(() -> {
                        helper.assertTrue(!level.hasChunk(chunk.x, chunk.z), "chunk rechargé par le contacteur");
                        level.setChunkForced(chunk.x, chunk.z, true);
                    })
                    // Une source ne débite qu'une fois les entités de son chunk chargées.
                    .thenWaitUntil(() -> helper.assertTrue(GridManager.get(level).isTracked(contactor)
                            && level.shouldTickBlocksAt(contactor)
                            && level.areEntitiesLoaded(ChunkPos.asLong(source)), "Non rechargé"))
                    .thenIdle(SETTLE_TICKS)
                    .thenExecute(() -> {
                        helper.assertValueEqual(level.getBlockState(contactor).getValue(ContactorBlock.CLOSED),
                                keepSignal, "contacts après rechargement");
                        helper.assertValueEqual(lit(level, lamp), keepSignal, "lampe après rechargement");
                    });
        }
        sequence.thenExecute(() -> level.setChunkForced(chunk.x, chunk.z, false)).thenSucceed();
    }

    private static boolean lit(ServerLevel level, BlockPos lamp) {
        return level.getBlockState(lamp).getValue(LampBlock.LIT);
    }
}
