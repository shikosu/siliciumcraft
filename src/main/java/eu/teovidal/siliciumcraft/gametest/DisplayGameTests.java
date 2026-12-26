package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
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
            word = new BusWord(~ones, ones, 0);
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
