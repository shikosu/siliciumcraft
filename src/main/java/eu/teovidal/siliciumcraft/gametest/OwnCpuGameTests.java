package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.MACHINE;
import static eu.teovidal.siliciumcraft.gametest.SiliconGameTests.fill;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.BenchStatus;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Le but du mod, de bout en bout : un processeur RV32I dessiné porte par porte est gravé, certifié, monté
 * sur sa carte, et exécute un programme.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class OwnCpuGameTests {

    /** Le photorépéteur : 113 000 transistors ne tiendraient pas sur une puce de tier 1. */
    private static final Lithography TIER = Lithography.T2;
    /** L'essai dure plusieurs secondes réelles, et le serveur de test ne dort pas entre deux ticks. */
    private static final int TRIAL_TICKS = 200_000;

    private OwnCpuGameTests() {
    }

    /**
     * Le plan de {@code CpuDesign.buildCompact()}, tel qu'un item le porterait ; {@code OwnCpuPlanTest} vérifie
     * qu'il est à jour. L'énergie d'une porte change à chaque fois : le monde de test garde les certificats
     * d'un lancement à l'autre, et le même processeur ne serait jamais réessayé.
     */
    private static LogicDesign plan() {
        LogicDesign saved;
        try (InputStream file = OwnCpuGameTests.class.getResourceAsStream("cpu.nbt")) {
            saved = LogicCodecs.CODEC.parse(NbtOps.INSTANCE,
                    NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).get("d")).getOrThrow();
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
        double unique = 1.0 + (UUID.randomUUID().getLeastSignificantBits() >>> 40) * 1.0e-9;
        List<GateModel> gates = saved.gateModels().stream().map(gate -> {
            GateSpecs specs = gate.specs();
            return new GateModel(gate.id(), gate.name(), gate.type(), gate.inputCount(), new GateSpecs(
                    specs.propagationDelayPs(), specs.setupTimePs(), specs.clockToOutputPs(),
                    specs.switchingEnergyJ() * unique, specs.staticPowerW(), specs.fanOut()), gate.bom());
        }).toList();
        return new LogicDesign(saved.sheet(), saved.chips(), gates, saved.silicon());
    }

    /** Seul dans son lot : un banc voisin donnerait le même progrès. */
    @GameTest(template = GridTestKit.EMPTY, batch = "own_cpu", timeoutTicks = TRIAL_TICKS)
    public static void drawnCpuRunsAProgram(GameTestHelper helper) {
        ServerPlayer player = MilestoneGameTests.playerAt(helper, MACHINE.above(3).getCenter());
        player.setNoGravity(true);
        ItemStack plan = SiliconGameTests.plan(plan());
        SiliconChainGameTests.Chain chain = new SiliconChainGameTests.Chain(helper);

        chain.step(ModBlocks.WAFER_STEPPER.get(), 24, ModItems.MASK_SET.get(), machine -> fill(machine,
                ModItems.MASK_BLANK.toStack(TIER.steps().size()), plan.copy()));
        chain.sequence.thenExecute(() -> {
            chain.masks = chain.carried;
            chain.carried = ModItems.WAFER.toStack();
        });
        for (ProcessStep step : TIER.steps()) {
            chain.step(ModBlocks.WAFER_STEPPER.get(), 24, ModItems.WAFER.get(), machine -> fill(machine,
                    chain.carried, chain.masks.copy(), ModItems.PHOTORESIST.toStack()));
            chain.step(ModBlocks.PROCESS_STATION.get(), 24, ModItems.WAFER.get(),
                    machine -> fill(machine, chain.carried, SiliconChainGameTests.material(step)));
        }
        chain.sequence.thenExecute(() -> {
            // Sans salle blanche, presque aucune puce de cette taille ne serait bonne : on retire les défauts.
            WaferState state = chain.carried.get(ModDataComponents.WAFER);
            helper.assertTrue(state.isFinished(), "wafer inachevé");
            chain.carried.set(ModDataComponents.WAFER,
                    new WaferState(state.masks(), state.stepsDone(), false, 0));
        });
        chain.step(ModBlocks.CHIP_TESTER.get(), 24, ModItems.CHIP.get(), machine -> fill(machine, chain.carried,
                plan.copy(), ModItems.QFP_PACKAGE.toStack(64)));

        ItemStack[] chip = new ItemStack[1];
        chain.sequence.thenExecute(() -> {
                    chip[0] = chain.carried.copyWithCount(1);
                    helper.setBlock(MACHINE, Blocks.AIR);
                    helper.setBlock(MACHINE, GridTestKit.machine(ModBlocks.CERTIFICATION_BENCH.get(), Direction.EAST));
                    CertificationBenchBlockEntity bench = helper.getBlockEntity(MACHINE);
                    helper.assertTrue(bench.items().insertItem(0, chip[0].copy(), false).isEmpty(), "puce refusée");
                })
                .thenWaitUntil(() -> {
                    GridTestKit.fill(GridTestKit.energy(helper, MachineGameTests.SOURCE));
                    CertificationBenchBlockEntity bench = helper.getBlockEntity(MACHINE);
                    helper.assertTrue(bench.status() == BenchStatus.CERTIFIED,
                            bench.status() + " " + bench.verdict());
                })
                .thenExecute(() -> {
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "cpu_certified"), "progrès du certificat");
                    ItemStack card = ComputerTestKit.craft(helper, List.of(ModItems.CPU_CARD.toStack(), chip[0]));
                    helper.assertTrue(!card.isEmpty(), "carte processeur non assemblée");
                    helper.setBlock(MACHINE, Blocks.AIR);
                    ChassisBlockEntity chassis = ComputerTestKit.place(helper, MACHINE);
                    ComputerTestKit.fill(helper, chassis, ComputerTestKit.addi(5, 0, 40),
                            ComputerTestKit.addi(5, 5, 2), ComputerTestKit.loop(0));
                    chassis.items().setStackInSlot(1, card);
                })
                .thenWaitUntil(() -> {
                    ChassisBlockEntity chassis = helper.getBlockEntity(MACHINE);
                    helper.assertTrue(chassis.status() == ChassisStatus.RUNNING,
                            chassis.status() + " " + chassis.assembly().issues());
                    helper.assertValueEqual(chassis.monitor().orElseThrow().registers().get(5), 42, "x5");
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "own_cpu"), "dernier progrès");
                })
                .thenExecute(() -> helper.getLevel().getServer().getPlayerList().remove(player))
                .thenSucceed();
    }
}
