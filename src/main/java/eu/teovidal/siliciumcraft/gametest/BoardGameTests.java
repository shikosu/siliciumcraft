package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.PcbBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Cartes posées dans le monde. Une carte tournée vers l'est a sa prise à l'ouest, sa gauche au sud
 * et sa droite au nord.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BoardGameTests {

    private static final BlockPos BOARD = new BlockPos(5, 1, 3);
    private static final BlockPos LEFT = BOARD.south();
    private static final BlockPos RIGHT = BOARD.north();
    private static final BlockPos FRONT = BOARD.east();

    private static void assertLamp(GameTestHelper helper, boolean lit, String when) {
        helper.assertTrue(helper.getBlockState(RIGHT).getValue(RedstoneLampBlock.LIT) == lit,
                "Lampe " + (lit ? "éteinte" : "allumée") + " : " + when);
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void inverterDrivesRedstone(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.inverter());
        helper.setBlock(RIGHT, Blocks.REDSTONE_LAMP);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    assertLamp(helper, false, "carte sans alimentation");
                    BoardTestKit.power(helper, BOARD);
                })
                .thenWaitUntil(() -> assertLamp(helper, true, "A = 0"))
                .thenExecute(() -> {
                    helper.assertTrue(helper.getBlockState(BOARD).getValue(PcbBlock.LIT), "voyant éteint");
                    helper.setBlock(LEFT, Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(6) // une lampe de redstone met 4 ticks à s'éteindre
                .thenExecute(() -> {
                    assertLamp(helper, false, "A = 1");
                    helper.setBlock(LEFT, Blocks.AIR);
                })
                .thenIdle(2)
                .thenExecute(() -> assertLamp(helper, true, "A = 0 à nouveau"))
                .thenIdle(25)
                .thenExecute(() -> {
                    // Au repos, seul le régulateur consomme : 5 mA.
                    helper.assertTrue(Math.abs(pcb.currentA() - 5.0e-3) < 2.0e-4, "I = " + pcb.currentA());
                    helper.setBlock(BOARD.west(), Blocks.AIR); // câble coupé
                })
                .thenIdle(8)
                .thenExecute(() -> {
                    assertLamp(helper, false, "alimentation coupée");
                    helper.assertTrue(!helper.getBlockState(BOARD).getValue(PcbBlock.LIT), "voyant allumé");
                })
                .thenSucceed();
    }

    /** Une bascule garde son bit quand son chunk est déchargé, et n'émet pas d'impulsion au retour. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void flipFlopSurvivesReload(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.flipFlop();
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, design);
        BoardTestKit.power(helper, BOARD);
        helper.setBlock(LEFT, Blocks.REDSTONE_BLOCK); // D = 1
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.board().isPresent(), "pas encore compilée"))
                .thenIdle(3)
                .thenExecute(() -> helper.setBlock(FRONT, Blocks.REDSTONE_BLOCK)) // front de CLK
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(signalToTheRight(helper) == 15, "D non capturé");
                    helper.setBlock(LEFT, Blocks.AIR);
                    helper.setBlock(FRONT, Blocks.AIR);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    CompoundTag saved = pcb.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.setBlock(BOARD, Blocks.AIR);
                    helper.setBlock(BOARD, pcb.getBlockState());
                    GridTestKit.load(helper, helper.getBlockEntity(BOARD), saved);
                    helper.assertTrue(signalToTheRight(helper) == 15, "sortie perdue dès le chargement");
                    helper.onEachTick(() -> helper.assertTrue(signalToTheRight(helper) == 15,
                            "la sortie a clignoté"));
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    PcbBlockEntity reloaded = helper.getBlockEntity(BOARD);
                    helper.assertTrue(reloaded.board().isPresent() && reloaded.defect().isEmpty(),
                            "carte arrêtée après rechargement");
                    helper.assertTrue(reloaded.design().equals(Optional.of(design)), "plan perdu");
                })
                .thenSucceed();
    }

    /** @return le signal que reçoit un bloc posé à droite de la carte */
    private static int signalToTheRight(GameTestHelper helper) {
        return helper.getLevel().getSignal(helper.absolutePos(BOARD), Direction.SOUTH);
    }

    /** Un inverseur rebouclé par de la poudre oscille sans boucle infinie : un changement par tick au plus. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void redstoneLoopOscillatesOncePerTick(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.inverter());
        BoardTestKit.power(helper, BOARD);
        for (BlockPos pos : List.of(RIGHT, RIGHT.east(), FRONT, LEFT.east(), LEFT)) {
            helper.setBlock(pos.below(), Blocks.STONE);
            helper.setBlock(pos, Blocks.REDSTONE_WIRE);
        }
        int[] last = {0};
        int[] changes = {0};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.board().isPresent(), "pas encore compilée"))
                .thenExecuteFor(40, () -> {
                    int signal = signalToTheRight(helper);
                    changes[0] += signal == last[0] ? 0 : 1;
                    last[0] = signal;
                })
                .thenExecute(() -> helper.assertTrue(changes[0] >= 30 && changes[0] <= 41,
                        changes[0] + " changements en 40 ticks"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void brokenBoardKeepsItsDesign(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.flipFlop();
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, design);
        List<ItemStack> drops = Block.getDrops(pcb.getBlockState(), helper.getLevel(),
                helper.absolutePos(BOARD), pcb);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(ModItems.PCB.get()), "butin : " + drops);
        helper.assertTrue(BoardStacks.read(drops.getFirst()).equals(Optional.of(design)),
                "le plan n'est pas dans l'item");
        // Une carte sans circuit ne fait rien, et ne plante pas.
        helper.setBlock(LEFT, ModItems.PCB.get().getBlock());
        helper.runAfterDelay(5, () -> {
            helper.assertBlockPresent(ModItems.PCB.get().getBlock(), LEFT);
            helper.succeed();
        });
    }
}
