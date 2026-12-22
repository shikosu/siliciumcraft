package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.GridTestKit.cableLine;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.energy;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.machine;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** e. Échauffement et fusion des câbles. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class OverheatGameTests {

    /** Lot à part : les tests d'un même lot tournent en même temps, et l'option est globale. */
    private static final String NO_OVERHEAT_BATCH = "no_overheat";

    /** Chaleur imposée, juste sous la limite de 724 J. */
    private static final double PRELOAD_J = 720.0;

    /** Câbles de la ligne, de x = 2 à x = 8. */
    private static final int CABLE_COUNT = 7;

    @GameTest(template = GridTestKit.EMPTY)
    public static void hotCableMeltsAlone(GameTestHelper helper) {
        List<BlockPos> cables = buildOverloadedLine(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(remaining(helper, cables) < CABLE_COUNT, "Rien n'a fondu"))
                .thenIdle(40)
                .thenExecute(() -> helper.assertValueEqual(remaining(helper, cables), CABLE_COUNT - 1,
                        "nombre de câbles restants"))
                .thenSucceed();
    }

    @BeforeBatch(batch = NO_OVERHEAT_BATCH)
    public static void disableOverheat(ServerLevel level) {
        ServerConfig.CABLE_OVERHEAT.set(false);
    }

    @AfterBatch(batch = NO_OVERHEAT_BATCH)
    public static void restoreOverheat(ServerLevel level) {
        ServerConfig.CABLE_OVERHEAT.set(true);
    }

    @GameTest(template = GridTestKit.EMPTY, batch = NO_OVERHEAT_BATCH)
    public static void nothingMeltsWhenOverheatDisabled(GameTestHelper helper) {
        List<BlockPos> cables = buildOverloadedLine(helper);
        CableBlockEntity heated = helper.getBlockEntity(cables.getFirst());
        double startJ = heated.heatJ();
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(remaining(helper, cables), CABLE_COUNT, "nombre de câbles restants");
                    CableBlockEntity first = helper.getBlockEntity(cables.getFirst());
                    helper.assertTrue(first.currentA() > 16.0, "La ligne n'est pas surchargée : " + first.currentA());
                    helper.assertTrue(first.heatJ() < startJ, "Pas de refroidissement : " + first.heatJ() + " J");
                })
                .thenSucceed();
    }

    /** Source 48 V, 7 câbles préchauffés et 10 lampes en bout de ligne : environ 22 A. */
    private static List<BlockPos> buildOverloadedLine(GameTestHelper helper) {
        BlockPos source = new BlockPos(1, 1, 3);
        helper.setBlock(source, machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        cableLine(helper, 2, 1 + CABLE_COUNT, 1, 3);
        for (int x = 4; x <= 8; x++) {
            helper.setBlock(new BlockPos(x, 1, 2), ModBlocks.LAMP.get());
            helper.setBlock(new BlockPos(x, 1, 4), ModBlocks.LAMP.get());
        }
        List<BlockPos> cables = new ArrayList<>();
        CompoundTag hot = new CompoundTag();
        hot.putDouble("heat_j", PRELOAD_J);
        for (int x = 2; x <= 1 + CABLE_COUNT; x++) {
            BlockPos pos = new BlockPos(x, 1, 3);
            cables.add(pos);
            GridTestKit.load(helper, helper.getBlockEntity(pos), hot);
        }
        helper.useBlock(source); // 24 V
        helper.useBlock(source); // 48 V
        GridTestKit.fill(energy(helper, source));
        return cables;
    }

    private static int remaining(GameTestHelper helper, List<BlockPos> cables) {
        return (int) cables.stream()
                .filter(pos -> helper.getBlockState(pos).is(ModBlocks.COPPER_CABLE.get()))
                .count();
    }
}
