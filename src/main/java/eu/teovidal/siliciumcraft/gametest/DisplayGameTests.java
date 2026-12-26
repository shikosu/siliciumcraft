package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.block.display.DisplayBlock;
import eu.teovidal.siliciumcraft.block.display.DisplayBlockEntity;
import eu.teovidal.siliciumcraft.block.display.LedMatrixBlockEntity;
import eu.teovidal.siliciumcraft.block.display.SevenSegmentBlockEntity;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.display.LedMatrix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Afficheurs. Façade au nord : le bus est derrière (au sud), l'alimentation arrive par l'ouest, d'un convertisseur en
 * x = 1.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class DisplayGameTests {

    private static final BlockPos DISPLAY = new BlockPos(5, 1, 3);
    private static final BlockPos BEHIND = DISPLAY.south();
    /** Ticks laissés au bus et au réseau pour suivre un changement. */
    private static final int SETTLE_TICKS = 5;

    /** Un émetteur de test : il pilote le bus avec le mot voulu, sans carte. */
    private static final class Source implements SignalDevice {

        private final BlockPos pos;
        private BusWord word = BusWord.NONE;

        private Source(GameTestHelper helper, BlockPos relative) {
            pos = helper.absolutePos(relative);
            BoardManager.get(helper.getLevel()).signals().add(this);
        }

        /** Met les conducteurs de {@code ones} à 1 et les autres à 0. */
        void drive(int ones) {
            drive(ones, -1);
        }

        /** Ne pilote que les conducteurs de {@code mask} : les autres restent à d'autres émetteurs. */
        void drive(int ones, int mask) {
            word = new BusWord(mask & ~ones, mask & ones, 0);
        }

        void leave(GameTestHelper helper) {
            BoardManager.get(helper.getLevel()).signals().remove(this);
        }

        @Override
        public BlockPos getBlockPos() {
            return pos;
        }

        @Override
        public boolean hasPins(Direction side) {
            return true;
        }

        @Override
        public BusWord signalOut(Direction side) {
            return word;
        }
    }

    private static <T extends DisplayBlockEntity> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block.defaultBlockState().setValue(DisplayBlock.FACING, Direction.NORTH));
        return helper.getBlockEntity(pos);
    }

    private static SevenSegmentBlockEntity digit(GameTestHelper helper, BlockPos pos) {
        return place(helper, pos, ModBlocks.SEVEN_SEGMENT.get());
    }

    private static LedMatrixBlockEntity matrix(GameTestHelper helper, BlockPos pos) {
        return place(helper, pos, ModBlocks.LED_MATRIX.get());
    }

    /** Un câble de bus derrière l'afficheur, et un émetteur au bout. */
    private static Source bus(GameTestHelper helper, BlockPos behind, Block cable) {
        helper.setBlock(behind, cable);
        return new Source(helper, behind.south());
    }

    private static int matrixWord(int data, int row, int write, int select) {
        return data | row << LedMatrix.ROW | write << LedMatrix.WRITE | select << LedMatrix.SELECT;
    }

    private static void assertShown(GameTestHelper helper, DisplayBlockEntity display, long expected, String what) {
        helper.assertTrue(display.shown() == expected, what + " : affiché " + Long.toHexString(display.shown())
                + ", attendu " + Long.toHexString(expected) + ", " + display.voltageV() + " V");
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aBoardLightsTheSegments(GameTestHelper helper) {
        BlockPos board = DISPLAY.south(2);
        SevenSegmentBlockEntity digit = digit(helper, DISPLAY);
        helper.setBlock(BEHIND, ModBlocks.BUS_CABLE_8.get());
        BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.constant(0x5B));
        BoardTestKit.power(helper, board);
        BoardTestKit.power(helper, DISPLAY);
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, digit, 0x5B, "le chiffre 2"))
                .thenExecute(() -> helper.setBlock(BEHIND, Blocks.AIR))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> assertShown(helper, digit, 0, "sans bus"))
                .thenSucceed();
    }

    /** Un seul câble de bus et un seul câble d'énergie pour trois chiffres accolés. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aRowOfDigitsSharesPowerAndBus(GameTestHelper helper) {
        SevenSegmentBlockEntity first = digit(helper, DISPLAY.west(2));
        SevenSegmentBlockEntity middle = digit(helper, DISPLAY.west());
        SevenSegmentBlockEntity last = digit(helper, DISPLAY);
        Source source = bus(helper, BEHIND.west(), ModBlocks.BUS_CABLE_32.get());
        source.drive(0x4F5B_063F);
        BoardTestKit.power(helper, DISPLAY.west(2));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, last, 0x3F, "chiffre éloigné des deux câbles"))
                .thenExecute(() -> {
                    assertShown(helper, first, 0x3F, "premier chiffre");
                    helper.useBlock(middle.getBlockPos().subtract(helper.absolutePos(BlockPos.ZERO)));
                    helper.useBlock(DISPLAY);
                    helper.useBlock(DISPLAY);
                    helper.assertValueEqual(middle.offset(), 8, "un clic");
                    helper.assertValueEqual(last.offset(), 16, "deux clics");
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, first, 0x3F, "conducteurs 0 à 7");
                    assertShown(helper, middle, 0x06, "conducteurs 8 à 15");
                    assertShown(helper, last, 0x5B, "conducteurs 16 à 23");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    /** Un afficheur qui touche son propre bus ne prend pas celui de son voisin. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aDigitWithItsOwnBusStaysIndependent(GameTestHelper helper) {
        SevenSegmentBlockEntity left = digit(helper, DISPLAY.west());
        SevenSegmentBlockEntity right = digit(helper, DISPLAY);
        Source one = bus(helper, BEHIND.west(), ModBlocks.BUS_CABLE_8.get());
        // L'autre bus arrive par le dessus : derrière, les deux câbles se raccorderaient.
        helper.setBlock(DISPLAY.above(), ModBlocks.BUS_CABLE_8.get());
        Source two = new Source(helper, DISPLAY.above(2));
        one.drive(0x06);
        two.drive(0x5B);
        BoardTestKit.power(helper, DISPLAY.west());
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, right, 0x5B, "bus de droite"))
                .thenExecute(() -> {
                    assertShown(helper, left, 0x06, "bus de gauche");
                    one.leave(helper);
                    two.leave(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aMatrixLatchesOneRowAtATime(GameTestHelper helper) {
        LedMatrixBlockEntity matrix = matrix(helper, DISPLAY);
        Source source = bus(helper, BEHIND, ModBlocks.BUS_CABLE_16.get());
        BoardTestKit.power(helper, DISPLAY);
        source.drive(matrixWord(0x81, 0, 1, 0));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, matrix, 0x81L, "ligne 0"))
                .thenExecute(() -> source.drive(matrixWord(0xFF, 0, 0, 0)))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0x81L, "écriture à 0 : la ligne est gardée");
                    source.drive(matrixWord(0x3C, 7, 1, 0));
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0x3CL << 56 | 0x81L, "ligne 7");
                    source.drive(matrixWord(0xFF, 3, 1, 1));
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0x3CL << 56 | 0x81L, "écriture pour la matrice 1");
                    helper.useBlock(DISPLAY);
                    helper.assertValueEqual(matrix.address(), 1, "numéro après un clic");
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0x3CL << 56 | 0xFFL << 24 | 0x81L, "écriture devenue la sienne");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void aPowerCutDarkensAndThenForgets(GameTestHelper helper) {
        LedMatrixBlockEntity matrix = matrix(helper, DISPLAY);
        Source source = bus(helper, BEHIND, ModBlocks.BUS_CABLE_16.get());
        BoardTestKit.power(helper, DISPLAY);
        BlockPos cable = DISPLAY.west();
        source.drive(matrixWord(0x18, 1, 1, 0));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, matrix, 0x1800L, "allumée"))
                .thenExecute(() -> {
                    source.drive(0);
                    helper.setBlock(cable, Blocks.AIR);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0, "coupée");
                    helper.assertValueEqual(matrix.image(), 0x1800L, "coupure courte : image gardée");
                    helper.setBlock(cable, ModBlocks.COPPER_CABLE.get());
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, matrix, 0x1800L, "courant revenu");
                    helper.setBlock(cable, Blocks.AIR);
                })
                .thenIdle(LedMatrixBlockEntity.HOLD_TICKS + SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(matrix.image(), 0L, "longue coupure : image perdue");
                    source.drive(matrixWord(0xFF, 0, 1, 0));
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(matrix.image(), 0L, "pas d'écriture sans courant");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    /** Des chiffres qui défilent sous le même palier ne font pas recalculer le réseau. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void changingDigitsDoNotSolveTheGridAgain(GameTestHelper helper) {
        SevenSegmentBlockEntity digit = digit(helper, DISPLAY);
        Source source = bus(helper, BEHIND, ModBlocks.BUS_CABLE_8.get());
        BoardTestKit.power(helper, DISPLAY);
        source.drive(0x7F);
        long[] solves = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, digit, 0x7F, "le chiffre 8"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    solves[0] = digit.solveCount();
                    helper.assertValueEqual(digit.declaredLeds(), 8, "charge déclarée");
                    source.drive(0x06);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertShown(helper, digit, 0x06, "le chiffre 1");
                    source.drive(0x6D);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(digit.solveCount(), solves[0], "réseau recalculé pour rien");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    private static final int BIG_SIDE = 16;

    /** 256 chiffres, un câble derrière toute la rangée du bas, et une lampe témoin sur le même réseau. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aScreenOf256TilesKeepsItsNetworkAlive(GameTestHelper helper) {
        BlockPos corner = new BlockPos(0, 1, 3);
        for (int x = 0; x < BIG_SIDE; x++) {
            for (int y = 0; y < BIG_SIDE; y++) {
                digit(helper, corner.offset(x, y, 0));
            }
            helper.setBlock(corner.offset(x, 0, 1), ModBlocks.COPPER_CABLE.get());
        }
        BlockPos source = new BlockPos(1, 1, 6);
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.NORTH));
        helper.setBlock(source.north(), ModBlocks.COPPER_CABLE.get());
        GridTestKit.fill(GridTestKit.energy(helper, source));
        BlockPos lamp = new BlockPos(14, 1, 5);
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        Source bus = bus(helper, corner.offset(0, 1, 1), ModBlocks.BUS_CABLE_8.get());
        bus.drive(0x3F);
        SevenSegmentBlockEntity far = helper.getBlockEntity(corner.offset(BIG_SIDE - 1, BIG_SIDE - 1, 0));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, far, 0x3F, "coin opposé"))
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, lamp, true);
                    bus.leave(helper);
                    for (int x = 0; x < BIG_SIDE; x++) {
                        for (int y = 0; y < BIG_SIDE; y++) {
                            helper.setBlock(corner.offset(x, y, 0), Blocks.AIR);
                        }
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aVerticalPanelSharesPowerAndBus(GameTestHelper helper) {
        SevenSegmentBlockEntity bottom = digit(helper, DISPLAY);
        digit(helper, DISPLAY.above());
        SevenSegmentBlockEntity top = digit(helper, DISPLAY.above(2));
        Source source = bus(helper, BEHIND, ModBlocks.BUS_CABLE_8.get());
        source.drive(0x66);
        BoardTestKit.power(helper, DISPLAY);
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, top, 0x66, "en haut"))
                .thenExecute(() -> {
                    assertShown(helper, bottom, 0x66, "en bas");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    /** Dos à dos, ou accolé mais tourné autrement : deux circuits, et le courant ne passe pas. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void powerStaysInsideThePanel(GameTestHelper helper) {
        SevenSegmentBlockEntity fed = digit(helper, DISPLAY);
        helper.setBlock(BEHIND, ModBlocks.SEVEN_SEGMENT.get().defaultBlockState()
                .setValue(DisplayBlock.FACING, Direction.SOUTH));
        helper.setBlock(DISPLAY.east(), ModBlocks.SEVEN_SEGMENT.get().defaultBlockState()
                .setValue(DisplayBlock.FACING, Direction.EAST));
        BoardTestKit.power(helper, DISPLAY);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fed.powered(), "pas alimenté"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    DisplayBlockEntity back = helper.getBlockEntity(BEHIND);
                    DisplayBlockEntity side = helper.getBlockEntity(DISPLAY.east());
                    helper.assertTrue(back.voltageV() == 0.0, "dos à dos : " + back.voltageV() + " V");
                    helper.assertTrue(side.voltageV() == 0.0, "tourné autrement : " + side.voltageV() + " V");
                })
                .thenSucceed();
    }

    /**
     * Données par un câble, ligne par contact, depuis une vraie carte dont les deux changent à chaque tick : chaque ligne
     * doit garder la donnée publiée en même temps qu'elle. Un tick d'écart les inverserait.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void cableAndContactAreReadAtTheSameInstant(GameTestHelper helper) {
        LedMatrixBlockEntity matrix = matrix(helper, DISPLAY);
        helper.setBlock(BEHIND, ModBlocks.BUS_CABLE_8.get());
        BlockPos board = DISPLAY.east();
        helper.setBlock(board.south(), ModBlocks.BUS_CABLE_8.get());
        // Tournée vers le sud : sa gauche touche la matrice, son avant le câble.
        BoardTestKit.place(helper, board, Direction.SOUTH, BoardTestKit.rowClock());
        BlockPos source = board.north(2);
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.SOUTH));
        helper.setBlock(board.north(), ModBlocks.COPPER_CABLE.get());
        GridTestKit.fill(GridTestKit.energy(helper, source));
        BoardTestKit.power(helper, DISPLAY);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(matrix.image() != 0L, "rien écrit"))
                .thenIdle(3 * SETTLE_TICKS)
                .thenExecute(() -> helper.assertTrue(matrix.image() == 0xFF00L,
                        "ligne et donnée de ticks différents : " + Long.toHexString(matrix.image())))
                .thenSucceed();
    }

    /** Un chiffre contre le flanc d'un rack lit le panneau ; une carte contre un chiffre garde sa redstone. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void devicesThatDriveNothingAreNotABus(GameTestHelper helper) {
        digit(helper, DISPLAY.west());
        SevenSegmentBlockEntity beside = digit(helper, DISPLAY);
        helper.setBlock(DISPLAY.east(), GridTestKit.machine(ModBlocks.AUDIO_RACK.get(), Direction.NORTH));
        Source source = bus(helper, BEHIND.west(), ModBlocks.BUS_CABLE_8.get());
        source.drive(0x4F);
        BoardTestKit.power(helper, DISPLAY.west());
        BlockPos board = DISPLAY.west(2).south(3);
        var pcb = BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.inverter());
        helper.setBlock(board.north(), ModBlocks.SEVEN_SEGMENT.get().defaultBlockState()
                .setValue(DisplayBlock.FACING, Direction.WEST));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, beside, 0x4F, "contre le rack"))
                .thenExecute(() -> {
                    helper.assertTrue(BoardManager.get(helper.getLevel()).signals().read(pcb, Direction.NORTH).isEmpty(),
                            "la carte prend l'afficheur pour un bus");
                    source.leave(helper);
                })
                .thenSucceed();
    }

    private static final int WEAK_TICKS = 400;

    /** Quatorze matrices pleines sur une dynamo (12 V, 1 Ω) : la tension tombe à 8,7 V quand elles s'allument. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aWeakSourceDoesNotMakeThemBlinkForever(GameTestHelper helper) {
        int count = 14;
        LedMatrixBlockEntity[] matrices = new LedMatrixBlockEntity[count];
        CompoundTag full = new CompoundTag();
        full.putLong("image", -1L);
        for (int i = 0; i < count; i++) {
            matrices[i] = matrix(helper, new BlockPos(2 + i, 1, 3));
            GridTestKit.load(helper, matrices[i], full);
        }
        BlockPos dynamo = new BlockPos(0, 1, 5);
        helper.setBlock(dynamo, GridTestKit.machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
        GridTestKit.cableLine(helper, 1, 2, 1, 5);
        helper.setBlock(new BlockPos(2, 1, 4), ModBlocks.COPPER_CABLE.get());
        HandCrankDynamoBlockEntity crank = helper.getBlockEntity(dynamo);
        int[] ticks = {0};
        int[] starts = {0};
        boolean[] wasLit = {false};
        helper.onEachTick(() -> {
            crank.crank();
            boolean lit = matrices[0].shown() != 0L;
            if (lit && !wasLit[0]) {
                starts[0]++;
            }
            wasLit[0] = lit;
            ticks[0]++;
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ticks[0] >= WEAK_TICKS, "en cours"))
                .thenExecute(() -> {
                    // Essais vers 0, 2, 6 et 14 s : quatre au plus en 20 s, et non un toutes les 3 s.
                    helper.assertTrue(starts[0] >= 2 && starts[0] <= 4, "allumages : " + starts[0]);
                    helper.assertTrue(matrices[0].image() == -1L, "image perdue");
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void settingsAndImageSurviveAReload(GameTestHelper helper) {
        LedMatrixBlockEntity matrix = matrix(helper, DISPLAY);
        SevenSegmentBlockEntity digit = digit(helper, DISPLAY.above());
        Source source = bus(helper, BEHIND, ModBlocks.BUS_CABLE_16.get());
        BoardTestKit.power(helper, DISPLAY);
        helper.useBlock(DISPLAY);
        helper.useBlock(DISPLAY.above());
        source.drive(matrixWord(0xA5, 4, 1, 1));
        helper.startSequence()
                .thenWaitUntil(() -> assertShown(helper, matrix, 0xA5L << 32, "avant"))
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = matrix.saveCustomOnly(registries);
                    CompoundTag savedDigit = digit.saveCustomOnly(registries);
                    CompoundTag sent = matrix.getUpdateTag(registries);
                    helper.assertTrue(sent.getAllKeys().size() == 1
                            && sent.getLong(DisplayBlockEntity.SHOWN_KEY) == 0xA5L << 32, "envoi : " + sent);
                    source.drive(0);
                    helper.setBlock(DISPLAY, Blocks.AIR);
                    helper.setBlock(DISPLAY.above(), Blocks.AIR);
                    GridTestKit.load(helper, matrix(helper, DISPLAY), saved);
                    GridTestKit.load(helper, digit(helper, DISPLAY.above()), savedDigit);
                    helper.onEachTick(() -> assertShown(helper, helper.getBlockEntity(DISPLAY), 0xA5L << 32,
                            "clignotement au chargement"));
                })
                // Plus long que le maintien : un chargement ne doit pas passer pour une coupure.
                .thenIdle(LedMatrixBlockEntity.HOLD_TICKS + SETTLE_TICKS)
                .thenExecute(() -> {
                    LedMatrixBlockEntity loaded = helper.getBlockEntity(DISPLAY);
                    SevenSegmentBlockEntity loadedDigit = helper.getBlockEntity(DISPLAY.above());
                    helper.assertValueEqual(loaded.address(), 1, "numéro");
                    helper.assertValueEqual(loadedDigit.offset(), 8, "décalage");
                    assertShown(helper, loaded, 0xA5L << 32, "après");
                    source.leave(helper);
                })
                .thenSucceed();
    }
}
