package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlock;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/** Générateur à combustion. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class GeneratorGameTests {

    private static final BlockPos GENERATOR = new BlockPos(1, 1, 2);
    private static final BlockPos LAMP = new BlockPos(3, 1, 2);
    private static final int TICKS = 100;

    /** Il allume une lampe, brûle en proportion de E·I, puis au ralenti une fois la lampe retirée. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void generatorFeedsLampAndBurnsInProportion(GameTestHelper helper) {
        helper.setBlock(GENERATOR, GridTestKit.machine(ModBlocks.COMBUSTION_GENERATOR.get(), Direction.WEST));
        GridTestKit.cableLine(helper, 2, 2, 1, 2);
        helper.setBlock(LAMP, ModBlocks.LAMP.get());
        CombustionGeneratorBlockEntity generator = helper.getBlockEntity(GENERATOR);
        generator.selectNextVoltage();
        generator.selectNextVoltage(); // 48 V : la lampe tire plus que le ralenti
        IItemHandler hopper = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(GENERATOR), Direction.UP);
        helper.assertTrue(hopper != null, "pas d'inventaire");
        helper.assertTrue(!hopper.insertItem(0, new ItemStack(Items.STONE), false).isEmpty(), "pierre acceptée");
        helper.assertTrue(hopper.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty(), "charbon refusé");
        helper.assertTrue(hopper.extractItem(0, 1, false).isEmpty(), "combustible extrait");

        double[] measure = new double[2];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, LAMP, true);
                    helper.assertTrue(helper.getBlockState(GENERATOR).getValue(CombustionGeneratorBlock.LIT),
                            "générateur éteint");
                    helper.assertValueEqual(generator.fuel().getStackInSlot(0).getCount(), 1, "charbons restants");
                    measure[0] = generator.storedJ();
                    measure[1] = 48 * generator.currentA();
                    helper.assertTrue(measure[1] > 100 && measure[1] < 800, "puissance " + measure[1] + " W");
                })
                .thenIdle(TICKS)
                .thenExecute(() -> {
                    assertBurnt(helper, measure[0] - generator.storedJ(), measure[1]);
                    helper.setBlock(LAMP, Blocks.AIR);
                })
                .thenIdle(3)
                .thenExecute(() -> measure[0] = generator.storedJ())
                .thenIdle(TICKS)
                .thenExecute(() -> assertBurnt(helper, measure[0] - generator.storedJ(), 40.0))
                .thenSucceed();
    }

    /** Sur {@value #TICKS} ticks de 50 ms, à 2 % près. */
    private static void assertBurnt(GameTestHelper helper, double burntJ, double powerW) {
        double expectedJ = powerW * TICKS * 0.05;
        helper.assertTrue(Math.abs(burntJ - expectedJ) <= 0.02 * expectedJ,
                "brûlé " + burntJ + " J au lieu de " + expectedJ);
    }
}
