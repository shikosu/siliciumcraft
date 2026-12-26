package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.assertOutput;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.place;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlock;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.design.AccumulatorCharge;
import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.grid.LeadAccumulator;
import eu.teovidal.siliciumcraft.sim.grid.LeadAccumulator.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Accumulateur, disjoncteur, câble de puissance et tréfileuse. Les montages sont des lignes le long de x, à
 * y = 1 et z = 2 ; la source de gauche regarde de façon que sa prise soit à l'est.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class EnergyGameTests {

    /** Le temps qu'un accumulateur quitte le mode où il est, et que le réseau suive. */
    private static final int SETTLE_TICKS = LeadAccumulator.HOLD_TICKS + 10;
    private static final double HALF_C = LeadAccumulator.CAPACITY_C / 2;

    private static BlockPos at(int x) {
        return new BlockPos(x, 1, 2);
    }

    /** Accumulateur dont la prise (à l'arrière) regarde vers {@code port}. */
    private static LeadAccumulatorBlockEntity battery(GameTestHelper helper, BlockPos pos, Direction port,
            double chargeC) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.LEAD_BATTERY.get(), port.getOpposite()));
        LeadAccumulatorBlockEntity battery = helper.getBlockEntity(pos);
        CompoundTag tag = new CompoundTag();
        tag.putDouble("charge_c", chargeC);
        tag.putInt("voltage_v", 12);
        GridTestKit.load(helper, battery, tag);
        return battery;
    }

    /** Convertisseur FE plein, prise vers {@code port}, rempli à chaque tick. */
    private static void source(GameTestHelper helper, BlockPos pos, Direction port, int volts) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), port));
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", volts);
        GridTestKit.load(helper, helper.getBlockEntity(pos), tag);
        helper.onEachTick(() -> {
            if (helper.getBlockState(pos).is(ModBlocks.FE_TO_GRID_CONVERTER.get())) {
                GridTestKit.fill(GridTestKit.energy(helper, pos));
            }
        });
    }

    private static CircuitBreakerBlockEntity breaker(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.CIRCUIT_BREAKER.get(), Direction.EAST));
        return helper.getBlockEntity(pos);
    }

    private static boolean closed(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(CircuitBreakerBlock.CLOSED);
    }

    private static int comparator(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(pos));
    }

    private static long solves(GameTestHelper helper, BlockPos pos) {
        return ((GridBlockEntity) helper.getBlockEntity(pos)).solveCount();
    }

    // ---- Accumulateur -----------------------------------------------------------

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void batterySuppliesALamp(GameTestHelper helper) {
        LeadAccumulatorBlockEntity battery = battery(helper, at(0), Direction.EAST, HALF_C);
        GridTestKit.cableLine(helper, 1, 2, 1, 2);
        helper.setBlock(at(3), ModBlocks.LAMP.get());
        long[] count = new long[1];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, at(3), true);
                    helper.assertValueEqual(battery.accumulator().mode(), Mode.DISCHARGING, "mode");
                    helper.assertValueEqual(helper.getBlockState(at(0)).getValue(LeadAccumulatorBlock.CHARGE), 2,
                            "jauge");
                    // Juste sous la moitié, un tick après le départ : 1 + ⌊0,4999 × 14⌋.
                    helper.assertValueEqual(comparator(helper, at(0)), 7, "comparateur");
                    helper.assertTrue(battery.currentA() > 0.5, "courant " + battery.currentA());
                    count[0] = solves(helper, at(1));
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "calculs au repos");
                    helper.assertTrue(battery.accumulator().chargeC() < HALF_C, "charge non consommée");
                    helper.useBlock(at(0)); // 12 V → 24 V : la charge reste
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(battery.accumulator().nominalV(), 24, "couplage");
                    helper.assertTrue(battery.voltageV() > 20, "tension " + battery.voltageV());
                    helper.assertTrue(battery.accumulator().soc() > 0.49, "charge perdue");
                })
                .thenSucceed();
    }

    /** Sans source : les deux débitent ensemble, aucun ne se charge sur l'autre, et le réseau se tait. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void twoBatteriesWithoutSource(GameTestHelper helper) {
        LeadAccumulatorBlockEntity full = battery(helper, at(0), Direction.EAST, LeadAccumulator.CAPACITY_C);
        LeadAccumulatorBlockEntity low = battery(helper, at(4), Direction.WEST, LeadAccumulator.CAPACITY_C / 20);
        GridTestKit.cableLine(helper, 1, 3, 1, 2);
        BlockPos lamp = at(2).south();
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        helper.onEachTick(() -> helper.assertTrue(full.accumulator().mode() != Mode.CHARGING
                && low.accumulator().mode() != Mode.CHARGING, "un accumulateur charge sur l'autre"));
        long[] count = new long[1];
        double[] charges = new double[2];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, lamp, true);
                    count[0] = solves(helper, at(2));
                    charges[0] = full.accumulator().chargeC();
                    charges[1] = low.accumulator().chargeC();
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(2)) - count[0], 0L, "calculs au repos");
                    helper.assertTrue(full.accumulator().chargeC() < charges[0]
                            && low.accumulator().chargeC() < charges[1], "l'un ne fournit rien");
                    helper.setBlock(lamp, Blocks.AIR);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> count[0] = solves(helper, at(2)))
                .thenIdle(100)
                .thenExecute(() -> helper.assertValueEqual(solves(helper, at(2)) - count[0], 0L, "à vide"))
                .thenSucceed();
    }

    /** Vide : ni source ni oscillation. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void emptyBatteryStaysOff(GameTestHelper helper) {
        LeadAccumulatorBlockEntity battery = battery(helper, at(0), Direction.EAST, 0);
        GridTestKit.cableLine(helper, 1, 2, 1, 2);
        helper.setBlock(at(3), ModBlocks.LAMP.get());
        long[] count = new long[1];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> count[0] = solves(helper, at(1)))
                .thenIdle(150)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "calculs");
                    helper.assertValueEqual(battery.accumulator().mode(), Mode.IDLE, "mode");
                    helper.assertValueEqual(comparator(helper, at(0)), 0, "comparateur");
                    GridTestKit.assertLit(helper, at(3), false);
                })
                .thenSucceed();
    }

    /** Sur une source, il se charge ; plein, il se tait ; la source retirée, il prend le relais. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void batteryChargesThenTakesOver(GameTestHelper helper) {
        source(helper, at(0), Direction.EAST, 12);
        GridTestKit.cableLine(helper, 1, 3, 1, 2);
        LeadAccumulatorBlockEntity battery = battery(helper, at(4), Direction.WEST, HALF_C);
        BlockPos lamp = at(2).south();
        helper.setBlock(lamp, ModBlocks.LAMP.get());
        LeadAccumulatorBlockEntity full = battery(helper, at(2).north(), Direction.SOUTH,
                LeadAccumulator.CAPACITY_C);
        long[] count = new long[1];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(battery.accumulator().mode(), Mode.CHARGING, "mode");
                    helper.assertValueEqual(full.accumulator().mode(), Mode.IDLE, "plein");
                    count[0] = solves(helper, at(1));
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "calculs en charge");
                    double gainedC = battery.accumulator().chargeC() - HALF_C;
                    // 7 C/s au plus, pendant 130 ticks au plus.
                    helper.assertTrue(gainedC > 30 && gainedC <= 7 * 0.05 * 131, "charge " + gainedC);
                    helper.setBlock(at(0), Blocks.AIR);
                })
                .thenIdle(2 * SETTLE_TICKS)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, lamp, true);
                    // Celui qui était au repos part le premier ; sa tension suffit alors à l'autre, qui attend.
                    helper.assertValueEqual(full.accumulator().mode(), Mode.DISCHARGING, "relais plein");
                    helper.assertValueEqual(battery.accumulator().mode(), Mode.IDLE, "relais en attente");
                })
                .thenSucceed();
    }

    /** Dynamo à manivelle : trop faible pour 119 W, la puissance de charge baisse et s'y tient. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void weakSourceChargesSlowly(GameTestHelper helper) {
        helper.setBlock(at(0), GridTestKit.machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
        GridTestKit.cableLine(helper, 1, 2, 1, 2);
        LeadAccumulatorBlockEntity battery = battery(helper, at(3), Direction.WEST, HALF_C);
        int[] ticks = {0};
        helper.onEachTick(() -> {
            if (ticks[0]++ % 50 == 0) {
                helper.useBlock(at(0));
            }
        });
        long[] count = new long[1];
        double[] charge = new double[1];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS + 20)
                .thenExecute(() -> {
                    helper.assertValueEqual(battery.accumulator().mode(), Mode.CHARGING, "mode");
                    helper.assertTrue(battery.accumulator().chargeShare() < 0.1,
                            "part " + battery.accumulator().chargeShare());
                    count[0] = solves(helper, at(1));
                    charge[0] = battery.accumulator().chargeC();
                })
                .thenIdle(150)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "le réseau bat");
                    helper.assertTrue(battery.accumulator().chargeC() > charge[0], "pas de charge");
                })
                .thenSucceed();
    }

    /** Casser puis reposer : la charge et le couplage suivent l'item. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void batteryKeepsItsChargeAsAnItem(GameTestHelper helper) {
        LeadAccumulatorBlockEntity battery = battery(helper, at(3), Direction.EAST, HALF_C);
        helper.useBlock(at(3)); // 24 V
        helper.getLevel().destroyBlock(helper.absolutePos(at(3)), true);
        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(at(3))).inflate(2));
        helper.assertValueEqual(drops.size(), 1, "butin");
        ItemStack stack = drops.getFirst().getItem().copy();
        drops.forEach(ItemEntity::discard);
        helper.assertValueEqual(stack.get(ModDataComponents.ACCUMULATOR.get()),
                new AccumulatorCharge(HALF_C, 24), "component");
        helper.assertTrue(battery.isRemoved(), "ancienne BlockEntity");

        helper.setBlock(at(3).below(), Blocks.STONE);
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos floor = helper.absolutePos(at(3).below());
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        LeadAccumulatorBlockEntity placed = helper.getBlockEntity(at(3));
        helper.assertValueEqual(placed.accumulator().chargeC(), HALF_C, "charge reposée");
        helper.assertValueEqual(placed.accumulator().nominalV(), 24, "couplage reposé");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(
                        helper.getBlockState(at(3)).getValue(LeadAccumulatorBlock.CHARGE), 2, "jauge"))
                .thenSucceed();
    }

    /** Déchargement réel du chunk : charge, couplage et disjoncteur ouvert sont retrouvés. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100_000)
    public static void batteryAndBreakerSurviveChunkReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(2700, 2700);
        level.setChunkForced(chunk.x, chunk.z, true);
        BlockPos battery = new BlockPos(chunk.getMinBlockX() + 2, 100, chunk.getMinBlockZ() + 2);
        BlockPos breaker = battery.east(2);
        BlockPos lamp = battery.east(4);
        double[] charge = new double[1];
        BlockEntity[] before = new BlockEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.shouldTickBlocksAt(battery), "Chunk pas encore actif"))
                .thenExecute(() -> {
                    for (BlockPos pos : BlockPos.betweenClosed(battery, lamp)) {
                        level.removeBlock(pos, false);
                    }
                    level.setBlockAndUpdate(battery,
                            GridTestKit.machine(ModBlocks.LEAD_BATTERY.get(), Direction.WEST));
                    CompoundTag tag = new CompoundTag();
                    tag.putDouble("charge_c", HALF_C);
                    tag.putInt("voltage_v", 12);
                    level.getBlockEntity(battery).loadCustomOnly(tag, level.registryAccess());
                    level.setBlockAndUpdate(battery.east(), ModBlocks.COPPER_CABLE.get().defaultBlockState());
                    level.setBlockAndUpdate(breaker,
                            GridTestKit.machine(ModBlocks.CIRCUIT_BREAKER.get(), Direction.EAST));
                    level.setBlockAndUpdate(battery.east(3), ModBlocks.POWER_CABLE.get().defaultBlockState());
                    level.setBlockAndUpdate(lamp, ModBlocks.LAMP.get().defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(lit(level, lamp), "lampe éteinte avant déchargement"))
                .thenExecute(() -> {
                    charge[0] = ((LeadAccumulatorBlockEntity) level.getBlockEntity(battery)).accumulator().chargeC();
                    before[0] = level.getBlockEntity(battery);
                    level.setChunkForced(chunk.x, chunk.z, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(before[0].isRemoved()
                        && !GridManager.get(level).isTracked(battery), "Chunk pas encore déchargé"))
                .thenIdle(5)
                .thenExecute(() -> level.setChunkForced(chunk.x, chunk.z, true))
                .thenWaitUntil(() -> helper.assertTrue(GridManager.get(level).isTracked(battery)
                        && level.shouldTickBlocksAt(battery)
                        && level.areEntitiesLoaded(ChunkPos.asLong(battery)), "Non rechargé"))
                .thenWaitUntil(() -> helper.assertTrue(lit(level, lamp), "lampe éteinte après rechargement"))
                .thenExecute(() -> {
                    LeadAccumulator reloaded =
                            ((LeadAccumulatorBlockEntity) level.getBlockEntity(battery)).accumulator();
                    helper.assertTrue(reloaded.chargeC() <= charge[0] && reloaded.chargeC() > charge[0] - 100,
                            "charge " + reloaded.chargeC() + " au lieu de " + charge[0]);
                    helper.assertTrue(level.getBlockState(breaker).getValue(CircuitBreakerBlock.CLOSED), "ouvert");
                    level.setChunkForced(chunk.x, chunk.z, false);
                })
                .thenSucceed();
    }

    private static boolean lit(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.LAMP.get()) && level.getBlockState(pos).getValue(LampBlock.LIT);
    }

    // ---- Disjoncteur -------------------------------------------------------------

    /** Manette, calibre : un seul calcul du réseau par changement réel, aucun au repos. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void breakerByHand(GameTestHelper helper) {
        source(helper, at(0), Direction.EAST, 12);
        GridTestKit.cableLine(helper, 1, 1, 1, 2);
        GridTestKit.cableLine(helper, 3, 3, 1, 2);
        CircuitBreakerBlockEntity breaker = breaker(helper, at(2));
        helper.setBlock(at(4), ModBlocks.LAMP.get());
        long[] count = new long[1];
        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, at(4), true);
                    helper.assertTrue(breaker.currentA() > 0.5, "courant " + breaker.currentA());
                    count[0] = solves(helper, at(1));
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "calculs au repos");
                    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                    player.setShiftKeyDown(true);
                    helper.useBlock(at(2), player);
                    helper.assertValueEqual(breaker.ratingA(), 32, "calibre");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 0L, "calibre : rien à recalculer");
                    helper.useBlock(at(2));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 1L, "ouverture");
                    GridTestKit.assertLit(helper, at(4), false);
                    helper.assertValueEqual(comparator(helper, at(2)), 0, "ouvert à la main");
                    helper.useBlock(at(2));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(solves(helper, at(1)) - count[0], 2L, "fermeture");
                    GridTestKit.assertLit(helper, at(4), true);
                })
                .thenSucceed();
    }

    /** Court-circuit (48 V contre 6 V) : déclenchement immédiat, câble intact, réarmement refusé à chaud. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void breakerCutsAShortCircuit(GameTestHelper helper) {
        GridTestKit.cableLine(helper, 1, 1, 1, 2);
        GridTestKit.cableLine(helper, 3, 3, 1, 2);
        CircuitBreakerBlockEntity breaker = breaker(helper, at(2));
        source(helper, at(4), Direction.WEST, 6);
        source(helper, at(0), Direction.EAST, 48);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(breaker.isTripped(), "pas déclenché"))
                .thenExecute(() -> {
                    helper.assertTrue(!closed(helper, at(2)), "manette levée");
                    helper.assertValueEqual(comparator(helper, at(2)), 15, "comparateur");
                    helper.useBlock(at(2));
                    helper.assertTrue(!closed(helper, at(2)) && breaker.isTripped(), "réarmé à chaud");
                    helper.setBlock(at(0), Blocks.AIR);
                })
                // Refroidissement : τ·ln(1,69) = 35 s.
                .thenIdle(720)
                .thenExecute(() -> {
                    helper.useBlock(at(2));
                    helper.assertTrue(closed(helper, at(2)) && !breaker.isTripped(), "réarmement refusé à froid");
                    helper.assertValueEqual(comparator(helper, at(2)), 0, "comparateur réarmé");
                    helper.assertBlockPresent(ModBlocks.COPPER_CABLE.get(), at(1));
                    helper.assertBlockPresent(ModBlocks.COPPER_CABLE.get(), at(3));
                })
                .thenSucceed();
    }

    /** Environ 1,5 I_n avec des lampes : le thermique déclenche avant que le câble de 1,5 mm² fonde. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 3000)
    public static void breakerProtectsTheThinCableFromOverload(GameTestHelper helper) {
        source(helper, at(0), Direction.EAST, 12);
        GridTestKit.cableLine(helper, 1, 1, 1, 2);
        GridTestKit.cableLine(helper, 3, 13, 1, 2);
        CircuitBreakerBlockEntity breaker = breaker(helper, at(2));
        List<BlockPos> cables = new ArrayList<>(List.of(at(1)));
        for (int x = 3; x <= 13; x++) {
            cables.add(at(x));
            helper.setBlock(at(x).north(), ModBlocks.LAMP.get());
            helper.setBlock(at(x).south(), ModBlocks.LAMP.get());
            helper.setBlock(at(x).above(), ModBlocks.LAMP.get());
        }
        helper.setBlock(at(14), ModBlocks.LAMP.get());
        long[] start = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(breaker.currentA() > 0, "hors tension"))
                .thenExecute(() -> {
                    double ratio = breaker.currentA() / breaker.ratingA();
                    helper.assertTrue(ratio > 1.4 && ratio < 1.65, "surcharge " + ratio);
                    start[0] = helper.getTick();
                })
                .thenWaitUntil(() -> helper.assertTrue(breaker.isTripped(), "pas déclenché"))
                .thenExecute(() -> {
                    double seconds = (helper.getTick() - start[0]) * GridManager.TICK_S;
                    helper.assertTrue(seconds > 60 && seconds < 150, "déclenché en " + seconds + " s");
                })
                .thenIdle(5)
                .thenExecute(() -> cables.forEach(pos ->
                        helper.assertBlockPresent(ModBlocks.COPPER_CABLE.get(), pos)))
                .thenSucceed();
    }

    // ---- Câble de puissance -------------------------------------------------------

    private static boolean arm(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getBlockState(pos).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    private static void mixedLine(GameTestHelper helper) {
        helper.setBlock(at(1), ModBlocks.COPPER_CABLE.get());
        helper.setBlock(at(2), ModBlocks.POWER_CABLE.get());
        helper.setBlock(at(3), ModBlocks.COPPER_CABLE.get());
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void powerCableJoinsTheThinCable(GameTestHelper helper) {
        source(helper, at(0), Direction.EAST, 12);
        mixedLine(helper);
        helper.setBlock(at(4), ModBlocks.LAMP.get());
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, at(4), true);
                    helper.assertTrue(arm(helper, at(1), Direction.EAST) && arm(helper, at(2), Direction.EAST),
                            "bras absents");
                    CableBlockEntity thin = helper.getBlockEntity(at(1));
                    CableBlockEntity thick = helper.getBlockEntity(at(2));
                    helper.assertTrue(thick.spec().maxCurrentA() == 40 && thin.spec().maxCurrentA() == 16, "sections");
                    helper.assertTrue(Math.abs(thin.currentA() - thick.currentA()) < 1e-9, "courants");
                    helper.assertTrue(thin.voltageV() > thick.voltageV(), "chute de tension");
                })
                .thenSucceed();
    }

    /**
     * Sections mélangées, toutes préchauffées à 460 J (limite : 466 J en 1,5 mm², 1 863 J en 6 mm²), puis un
     * court-circuit bref : seul un fil fin fond, et il protège le câble de puissance.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void thinCableMeltsBeforeThePowerCable(GameTestHelper helper) {
        mixedLine(helper);
        CompoundTag hot = new CompoundTag();
        hot.putDouble("heat_j", 460.0);
        for (int x = 1; x <= 3; x++) {
            GridTestKit.load(helper, helper.getBlockEntity(at(x)), hot);
        }
        source(helper, at(4), Direction.WEST, 6);
        source(helper, at(0), Direction.EAST, 48);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(at(1)).isAir()
                        || helper.getBlockState(at(3)).isAir(), "rien n'a fondu"))
                .thenIdle(40)
                .thenExecute(() -> helper.assertBlockPresent(ModBlocks.POWER_CABLE.get(), at(2)))
                .thenSucceed();
    }

    // ---- Tréfileuse ----------------------------------------------------------------

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void wireDrawerMakesWireAndPowerCable(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.WIRE_DRAWER.get(), 12);
        helper.startSequence()
                .thenExecute(() -> SiliconGameTests.fill(machine, new ItemStack(Items.COPPER_INGOT, 1),
                        new ItemStack(Items.PAPER)))
                .thenIdle(SiliconGameTests.REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.status(), MachineStatus.MISSING, "un seul lingot");
                    SiliconGameTests.fill(machine, new ItemStack(Items.COPPER_INGOT, 1));
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.COPPER_WIRE.get()))
                .thenExecute(() -> {
                    helper.assertValueEqual(output(machine).getCount(), 8, "fils par lingot");
                    SiliconGameTests.fill(machine, new ItemStack(Items.COPPER_INGOT, 3),
                            new ItemStack(Items.PAPER, 2));
                    machine.items().setStackInSlot(machine.kind().outputSlot(), ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.POWER_CABLE.get()))
                .thenExecute(() -> {
                    helper.assertValueEqual(output(machine).getCount(), 1, "câble");
                    helper.assertValueEqual(machine.items().getStackInSlot(0).getCount(), 1, "lingots restants");
                    helper.assertValueEqual(machine.items().getStackInSlot(1).getCount(), 1, "papier restant");
                    helper.assertTrue(!machine.automation()
                            .insertItem(1, new ItemStack(Items.STONE), true).isEmpty(), "pierre acceptée");
                })
                .thenSucceed();
    }
}
