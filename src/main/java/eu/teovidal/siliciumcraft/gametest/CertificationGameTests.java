package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.BenchStatus;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlock;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.certification.CertificateRegistry;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.menu.CertificationBenchMenu;
import eu.teovidal.siliciumcraft.network.CertificationVerdictPayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTiming;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.cpu.cert.Field;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * Banc de certification. Aucun essai complet ici : un processeur inerte échoue tout de suite, et les puces
 * certifiées reçoivent leur certificat du test.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class CertificationGameTests {

    private static final BlockPos BENCH = new BlockPos(3, 2, 4);
    /** Le serveur de test ne dort pas entre deux ticks : la marge couvre le temps réel d'un essai. */
    private static final int TRIAL_TICKS = 4_000;

    /** Pose un banc dont la prise regarde vers l'ouest, sans courant. */
    private static CertificationBenchBlockEntity place(GameTestHelper helper) {
        helper.setBlock(BENCH, GridTestKit.machine(ModBlocks.CERTIFICATION_BENCH.get(), Direction.EAST));
        return helper.getBlockEntity(BENCH);
    }

    /** Comme les cartes, mais avec le convertisseur réglé sur 24 V. */
    private static void power(GameTestHelper helper) {
        BlockPos source = new BlockPos(1, BENCH.getY(), BENCH.getZ());
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        helper.useBlock(source); // 12 V → 24 V
        GridTestKit.cableLine(helper, 2, BENCH.getX() - 1, BENCH.getY(), BENCH.getZ());
        GridTestKit.fill(GridTestKit.energy(helper, source));
    }

    private static void insert(GameTestHelper helper, CertificationBenchBlockEntity bench, ItemStack stack) {
        helper.assertTrue(bench.items().insertItem(0, stack.copy(), false).isEmpty(), "objet refusé");
    }

    private static int signal(GameTestHelper helper) {
        return helper.getBlockState(BENCH).getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(BENCH));
    }

    private static boolean lit(GameTestHelper helper) {
        return helper.getBlockState(BENCH).getValue(CertificationBenchBlock.LIT);
    }

    private static void awaitStatus(GameTestHelper helper, CertificationBenchBlockEntity bench, BenchStatus wanted) {
        helper.assertTrue(bench.status() == wanted, "banc " + bench.status() + " au lieu de " + wanted);
    }

    private static ItemStack chip(LogicDesign design) {
        ItemStack chip = ModItems.CHIP.toStack();
        chip.set(ModDataComponents.LOGIC, design);
        chip.set(ModDataComponents.SILICON_CHIP,
                new SiliconChip(new ChipKey(Fingerprint.silicon(design), Lithography.T1), 2, 4));
        return chip;
    }

    /**
     * Une puce à l'identité tirée au hasard : le registre des certificats est commun à tous les tests, et le
     * monde de test le garde d'un lancement à l'autre.
     */
    private static ItemStack uniqueChip() {
        ItemStack chip = chip(SiliconGameTests.design(10_000));
        chip.set(ModDataComponents.SILICON_CHIP,
                new SiliconChip(new ChipKey("test-" + UUID.randomUUID(), Lithography.T1), 2, 4));
        return chip;
    }

    private static void certify(GameTestHelper helper, ItemStack chip) {
        CpuSpec spec = new CpuSpec("Essai", new CpuTiming(100_000, 100_000, 100_000, 150_000),
                CycleCosts.uniform(1), 1.0e-10, 0.01);
        CertificateRegistry.get(helper.getLevel().getServer()).add(new CpuCertificate(
                chip.get(ModDataComponents.SILICON_CHIP).key(), spec, CertificationRun.SUITE_VERSION));
    }

    /** Un plan aux ports d'inverseur est refusé ; le spectateur voit le même écran. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = TRIAL_TICKS)
    public static void wrongPortsAreRefused(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        power(helper);
        insert(helper, bench, SiliconGameTests.plan(SiliconGameTests.design(10_000)));
        helper.startSequence()
                .thenWaitUntil(() -> awaitStatus(helper, bench, BenchStatus.REFUSED))
                .thenExecute(() -> {
                    CertificationReport.Refused refused = (CertificationReport.Refused) bench.verdict().orElseThrow();
                    helper.assertValueEqual(refused.issue().code(), ErcIssue.Code.CPU_PORTS, "code");
                    helper.assertTrue(refused.issue().detail().contains("clk"), "détail " + refused.issue().detail());
                    helper.assertValueEqual(signal(helper), 1, "comparateur");
                    helper.assertFalse(lit(helper), "allumé");

                    Inventory inventory = helper.makeMockPlayer(GameType.SPECTATOR).getInventory();
                    MenuProvider provider = helper.getBlockState(BENCH)
                            .getMenuProvider(helper.getLevel(), helper.absolutePos(BENCH));
                    helper.assertTrue(provider == bench, "pas de menu");
                    RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                            helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
                    AbstractContainerMenu server = provider.createMenu(1, inventory, inventory.player);
                    provider.writeClientSideData(server, buffer);
                    CertificationBenchMenu client = new CertificationBenchMenu(1, inventory, buffer);
                    helper.assertValueEqual(client.slots.size(), server.slots.size(), "emplacements");

                    CertificationVerdictPayload sent = new CertificationVerdictPayload(1, bench.verdict());
                    CertificationVerdictPayload.STREAM_CODEC.encode(buffer, sent);
                    helper.assertValueEqual(CertificationVerdictPayload.STREAM_CODEC.decode(buffer), sent, "paquet");
                })
                .thenSucceed();
    }

    /** Un circuit qui ne termine aucune instruction échoue au premier test. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = TRIAL_TICKS)
    public static void inertCircuitFails(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        power(helper);
        insert(helper, bench, chip(CertificationTestKit.inert("inerte")));
        helper.startSequence()
                .thenWaitUntil(() -> awaitStatus(helper, bench, BenchStatus.FAILED))
                .thenExecute(() -> {
                    CertificationReport.Failed failed = (CertificationReport.Failed) bench.verdict().orElseThrow();
                    helper.assertValueEqual(failed.test(), "simple", "test");
                    helper.assertValueEqual(failed.field(), Field.STUCK, "défaut");
                    helper.assertValueEqual(signal(helper), 1, "comparateur");
                })
                .thenSucceed();
    }

    /** Sans courant l'essai attend ; retirer l'objet l'abandonne ; casser le banc rend la puce. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void removingTheChipAbortsTheTrial(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        ItemStack chip = chip(CertificationTestKit.inert("retrait"));
        insert(helper, bench, chip);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    awaitStatus(helper, bench, BenchStatus.NO_POWER);
                    helper.assertTrue(bench.hasPendingTrial(), "pas d'essai demandé");
                    helper.assertValueEqual(signal(helper), 0, "comparateur");
                    helper.assertFalse(bench.items().extractItem(0, 1, false).isEmpty(), "puce non reprise");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    awaitStatus(helper, bench, BenchStatus.EMPTY);
                    helper.assertFalse(bench.hasPendingTrial(), "essai non abandonné");
                    insert(helper, bench, chip);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.setBlock(BENCH, Blocks.AIR);
                    helper.assertFalse(bench.hasPendingTrial(), "essai d'un banc cassé");
                    helper.assertItemEntityPresent(ModItems.CHIP.get(), BENCH, 2.0);
                })
                .thenSucceed();
    }

    /** Le courant revenu, l'essai se fait ; une coupure ensuite garde le verdict. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = TRIAL_TICKS)
    public static void powerResumesTheTrialAndKeepsTheVerdict(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        insert(helper, bench, chip(CertificationTestKit.inert("coupure")));
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    awaitStatus(helper, bench, BenchStatus.NO_POWER);
                    helper.assertTrue(bench.verdict().isEmpty(), "essai sans courant");
                    power(helper);
                })
                .thenWaitUntil(() -> awaitStatus(helper, bench, BenchStatus.FAILED))
                .thenExecute(() -> helper.setBlock(BENCH.west(), Blocks.AIR))
                .thenIdle(10)
                .thenExecute(() -> awaitStatus(helper, bench, BenchStatus.FAILED))
                .thenSucceed();
    }

    /** Rechargé pendant l'essai, le banc recommence ; rechargé après, il garde son verdict sans recalcul. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = TRIAL_TICKS)
    public static void savingAndReloading(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        insert(helper, bench, chip(CertificationTestKit.inert("sauvegarde")));
        List<Optional<CertificationReport>> found = new ArrayList<>();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    CompoundTag tag = bench.saveCustomOnly(helper.getLevel().registryAccess());
                    GridTestKit.load(helper, bench, tag);
                    helper.assertFalse(bench.hasPendingTrial(), "ancien essai gardé");
                    helper.assertTrue(bench.verdict().isEmpty(), "verdict inventé");
                    power(helper);
                })
                .thenWaitUntil(() -> awaitStatus(helper, bench, BenchStatus.FAILED))
                .thenExecute(() -> {
                    found.add(bench.verdict());
                    CompoundTag tag = bench.saveCustomOnly(helper.getLevel().registryAccess());
                    GridTestKit.load(helper, bench, tag);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    awaitStatus(helper, bench, BenchStatus.FAILED);
                    helper.assertFalse(bench.hasPendingTrial(), "essai refait");
                    helper.assertValueEqual(bench.verdict(), found.getFirst(), "verdict");
                    helper.assertValueEqual(signal(helper), 1, "comparateur");
                })
                .thenSucceed();
    }

    /** L'entonnoir du dessus pose le plan ; celui du dessous attend le verdict pour le reprendre. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = TRIAL_TICKS)
    public static void hoppersFeedAndEmptyTheBench(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        helper.setBlock(BENCH.below(), Blocks.HOPPER);
        helper.setBlock(BENCH.above(), Blocks.HOPPER);
        HopperBlockEntity top = helper.getBlockEntity(BENCH.above());
        HopperBlockEntity bottom = helper.getBlockEntity(BENCH.below());
        top.setItem(0, SiliconGameTests.plan(CertificationTestKit.inert("entonnoir")));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(bench.items().getStackInSlot(0).isEmpty(), "rien posé"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(bottom.isEmpty(), "repris avant le verdict");
                    power(helper);
                })
                .thenWaitUntil(() -> helper.assertTrue(bottom.getItem(0).is(ModItems.LOGIC_PLAN.get()), "pas repris"))
                .thenWaitUntil(() -> awaitStatus(helper, bench, BenchStatus.EMPTY))
                .thenSucceed();
    }

    /** Une puce déjà certifiée affiche son certificat sans essai, même sans courant. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void certifiedChipShowsAtOnce(GameTestHelper helper) {
        CertificationBenchBlockEntity bench = place(helper);
        ItemStack chip = uniqueChip();
        certify(helper, chip);
        insert(helper, bench, chip);
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    awaitStatus(helper, bench, BenchStatus.CERTIFIED);
                    helper.assertFalse(bench.hasPendingTrial(), "essai inutile");
                    helper.assertValueEqual(signal(helper), 15, "comparateur");
                    helper.assertTrue(lit(helper), "éteint");
                    helper.assertTrue(bench.automation(Direction.NORTH).extractItem(0, 1, false).isEmpty(),
                            "repris par le côté");
                    helper.assertFalse(bench.automation(Direction.DOWN).extractItem(0, 1, false).isEmpty(),
                            "pas repris par le bas");
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertValueEqual(signal(helper), 0, "comparateur vide"))
                .thenSucceed();
    }

    /** Le certificat arrive alors que la carte est déjà dans le châssis : il démarre. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void certificateStartsAWaitingChassis(GameTestHelper helper) {
        ChassisBlockEntity chassis = ComputerTestKit.place(helper, BENCH);
        BoardTestKit.power(helper, BENCH);
        ComputerTestKit.fill(helper, chassis, ComputerTestKit.loop(0));
        ItemStack chip = uniqueChip();
        ItemStack card = ComputerTestKit.craft(helper, List.of(ModItems.CPU_CARD.toStack(), chip.copy()));
        helper.assertFalse(card.isEmpty(), "carte non assemblée");
        chassis.items().setStackInSlot(1, card);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(chassis.status() == ChassisStatus.INCOMPLETE, "état " + chassis.status());
                    helper.assertTrue(chassis.assembly().issues().contains(ComputerAssembler.Issue.NOT_CERTIFIED),
                            "défauts " + chassis.assembly().issues());
                    certify(helper, chip);
                })
                .thenWaitUntil(() -> helper.assertTrue(chassis.status() == ChassisStatus.RUNNING,
                        "état " + chassis.status()))
                .thenSucceed();
    }
}
