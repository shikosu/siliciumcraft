package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.GridTestKit.assertLit;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.cableLine;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.energy;
import static eu.teovidal.siliciumcraft.gametest.GridTestKit.machine;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Circuits complets posés dans un monde.
 *
 * <p>Notion Minecraft, <b>GameTest</b> : un test qui tourne dans un vrai serveur. Chaque
 * méthode reçoit sa propre parcelle de monde (la structure {@code template}) et avance tick
 * par tick. {@code startSequence()} enchaîne des étapes, comme une coroutine Unity.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class CircuitGameTests {

    /** E de la dynamo, en volts. */
    private static final double DYNAMO_EMF_V = 12.0;

    /** a. Dynamo + 5 câbles + lampe : allumée tant que la dynamo tourne (200 ticks). */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void dynamoLightsLampThenStops(GameTestHelper helper) {
        BlockPos dynamo = new BlockPos(1, 1, 1);
        BlockPos lamp = new BlockPos(7, 1, 1);
        helper.setBlock(dynamo, machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
        cableLine(helper, 2, 6, 1, 1);
        helper.setBlock(lamp, ModBlocks.LAMP.get());

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    assertLit(helper, lamp, false);
                    helper.useBlock(dynamo); // clic droit : un tour de manivelle
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    assertLit(helper, lamp, true);
                    GridBlockEntity node = helper.getBlockEntity(lamp);
                    helper.assertTrue(node.voltageV() > 10.0 && node.voltageV() < DYNAMO_EMF_V,
                            "Tension de lampe inattendue : " + node.voltageV());
                })
                .thenIdle(180)
                .thenExecute(() -> assertLit(helper, lamp, true))
                .thenIdle(30)
                .thenExecute(() -> {
                    assertLit(helper, lamp, false);
                    GridBlockEntity node = helper.getBlockEntity(lamp);
                    helper.assertTrue(node.voltageV() == 0.0, "Tension restée à " + node.voltageV());
                })
                .thenSucceed();
    }

    /** b. Câble cassé au milieu puis reposé. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void brokenCableCutsTheLamp(GameTestHelper helper) {
        BlockPos dynamo = new BlockPos(1, 1, 1);
        BlockPos middle = new BlockPos(4, 1, 1);
        BlockPos lamp = new BlockPos(7, 1, 1);
        helper.setBlock(dynamo, machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
        cableLine(helper, 2, 6, 1, 1);
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        helper.<HandCrankDynamoBlockEntity>getBlockEntity(dynamo).crank();

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> assertLit(helper, lamp, true))
                .thenExecute(() -> helper.destroyBlock(middle))
                .thenIdle(3)
                .thenExecute(() -> assertLit(helper, lamp, false))
                .thenExecute(() -> helper.setBlock(middle, ModBlocks.COPPER_CABLE.get()))
                .thenIdle(3)
                .thenExecute(() -> assertLit(helper, lamp, true))
                .thenSucceed();
    }

    /** c. Cinq lampes en parallèle éclairent (5,5 W chacune) ; une sixième les éteint toutes (< 5 W). */
    @GameTest(template = GridTestKit.EMPTY)
    public static void sixthLampPutsAllLampsOut(GameTestHelper helper) {
        BlockPos dynamo = new BlockPos(1, 1, 3);
        helper.setBlock(dynamo, machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
        cableLine(helper, 2, 6, 1, 3);
        BlockPos[] lamps = {new BlockPos(2, 1, 2), new BlockPos(3, 1, 2), new BlockPos(4, 1, 2),
                new BlockPos(5, 1, 2), new BlockPos(6, 1, 2), new BlockPos(2, 1, 4)};
        for (int i = 0; i < 5; i++) {
            helper.setBlock(lamps[i], ModBlocks.LAMP.get());
        }
        helper.<HandCrankDynamoBlockEntity>getBlockEntity(dynamo).crank();

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    for (int i = 0; i < 5; i++) {
                        assertLit(helper, lamps[i], true);
                    }
                })
                .thenExecute(() -> helper.setBlock(lamps[5], ModBlocks.LAMP.get()))
                .thenIdle(3)
                .thenExecute(() -> {
                    for (BlockPos lamp : lamps) {
                        assertLit(helper, lamp, false);
                    }
                })
                .thenSucceed();
    }

    /** d. FE → réseau → lampe : la lampe éclaire et le tampon paie E·I·Δt / 0,95. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void feConverterPowersLamp(GameTestHelper helper) {
        BlockPos source = new BlockPos(1, 1, 1);
        BlockPos lamp = new BlockPos(7, 1, 1);
        helper.setBlock(source, machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        cableLine(helper, 2, 6, 1, 1);
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        GridTestKit.fill(energy(helper, source));
        helper.assertValueEqual(energy(helper, source).getEnergyStored(), 10_000, "tampon source");

        int[] storedAtStart = new int[1];
        // R totale = R_int (0,036) + lampe (14,4) + 5 câbles (0,056) Ω ; E = 12 V.
        double expectedFePerTick = 12.0 * (12.0 / (0.036 + 14.4 + 5 * 0.0112)) * 0.05 / 0.95;
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    assertLit(helper, lamp, true);
                    storedAtStart[0] = energy(helper, source).getEnergyStored();
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    int paid = storedAtStart[0] - energy(helper, source).getEnergyStored();
                    helper.assertTrue(Math.abs(paid - 200 * expectedFePerTick) <= 2.0,
                            "FE prélevés en 200 ticks : " + paid + ", attendus " + 200 * expectedFePerTick);
                    assertLit(helper, lamp, true);
                })
                .thenSucceed();
    }

    /** d. FE → réseau → FE jusqu'à épuisement : jamais plus de 0,95² de ce qui a été payé. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1500)
    public static void feToFeNeverCreatesEnergy(GameTestHelper helper) {
        BlockPos source = new BlockPos(1, 1, 1);
        BlockPos sink = new BlockPos(7, 1, 1);
        helper.setBlock(source, machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        cableLine(helper, 2, 6, 1, 1);
        // Entrée réseau à l'ouest, sortie FE à l'est, sur du vide : le tampon garde tout.
        helper.setBlock(sink, machine(ModBlocks.GRID_TO_FE_CONVERTER.get(), Direction.EAST));
        GridTestKit.fill(energy(helper, source));
        helper.useBlock(source); // consigne 12 V → 24 V, pour finir plus vite

        double maxEfficiency = 0.95 * 0.95;
        helper.onEachTick(() -> {
            int paid = 10_000 - energy(helper, source).getEnergyStored();
            int gained = energy(helper, sink).getEnergyStored();
            // « + 1 » : le tampon source ne compte qu'en FE entiers, il peut devoir une fraction.
            helper.assertTrue(gained <= maxEfficiency * (paid + 1),
                    "Énergie créée : " + gained + " FE reçus pour " + paid + " FE payés");
        });
        helper.succeedWhen(() -> {
            IEnergyStorage from = energy(helper, source);
            GridBlockEntity node = helper.getBlockEntity(sink);
            helper.assertTrue(from.getEnergyStored() == 0 && node.voltageV() == 0.0, "Source pas encore vide");
            int gained = energy(helper, sink).getEnergyStored();
            helper.assertTrue(gained > 7_000 && gained <= maxEfficiency * 10_000,
                    "FE arrivés sur 10 000 : " + gained);
            SiliciumCraft.LOGGER.info("[gametest] FE→réseau→FE : {} FE arrivés sur 10 000", gained);
        });
    }

    /** d. Boucle fermée FE → réseau → FE → même source : l'énergie totale ne peut que baisser. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void closedFeLoopOnlyLosesEnergy(GameTestHelper helper) {
        BlockPos sink = new BlockPos(2, 1, 1);
        BlockPos source = new BlockPos(3, 1, 1);
        // La sortie FE du récepteur (à l'est) touche l'entrée FE de la source (à l'ouest).
        helper.setBlock(sink, machine(ModBlocks.GRID_TO_FE_CONVERTER.get(), Direction.EAST));
        helper.setBlock(source, machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        cableLine(helper, 1, 4, 1, 3);
        for (int x : new int[] {1, 4}) {
            helper.setBlock(new BlockPos(x, 1, 1), ModBlocks.COPPER_CABLE.get());
            helper.setBlock(new BlockPos(x, 1, 2), ModBlocks.COPPER_CABLE.get());
        }
        GridTestKit.fill(energy(helper, source));

        int[] previous = {10_000};
        helper.onEachTick(() -> {
            int total = energy(helper, source).getEnergyStored() + energy(helper, sink).getEnergyStored();
            helper.assertTrue(total <= previous[0] + 1, "Le total monte : " + previous[0] + " → " + total);
            previous[0] = Math.min(previous[0], total);
        });
        helper.runAtTickTime(400, () -> {
            helper.assertTrue(previous[0] < 9_800, "La boucle n'a pas circulé : total " + previous[0]);
            SiliciumCraft.LOGGER.info("[gametest] boucle FE : {} FE restants après 400 ticks", previous[0]);
            helper.succeed();
        });
    }
}
