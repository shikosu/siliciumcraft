package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.ENTRY;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.Z;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.place;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.power;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.put;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.HoistStatus;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/** Semi-conducteurs par lots ({@code docs/14-INDUSTRIE.md}) : boîtes, machines à lots, rail de plafond et chariot. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class LotGameTests {

    private static final int SUPPLY = AssemblyKind.FIRST_SUPPLY_SLOT;
    private static final int MASKS = AssemblyKind.SECOND_SUPPLY_SLOT;
    private static final int RESIST = MASKS + 4;
    private static final int PACKAGES = SUPPLY + 4;

    private static final long DELAY_PS = 10_000;
    private static final int NEW_DEFECTS = 50;
    /** Puces d'un wafer pour un inverseur, à la finesse T1. */
    private static final int DIES = 64;
    private static final int STEPS = Lithography.T1.steps().size();

    // Usine complète, d'ouest en est. Le rail passe deux blocs au-dessus des machines.
    private static final BlockPos LOADER = new BlockPos(1, 2, Z);
    private static final BlockPos PHOTO = new BlockPos(3, 2, Z);
    private static final BlockPos PROCESS = new BlockPos(6, 2, Z);
    private static final BlockPos PROBER = new BlockPos(9, 2, Z);
    private static final BlockPos STOCK = new BlockPos(12, 2, Z);
    private static final BlockPos DOCK = new BlockPos(13, 4, Z);

    private LotGameTests() {
    }

    // ---- Outils ----------------------------------------------------------------------------------

    private static MaskSet masks() {
        return new MaskSet(new DesignRef("INV", Fingerprint.silicon(SiliconGameTests.design(DELAY_PS))),
                Lithography.T1);
    }

    static ItemStack maskItem() {
        ItemStack stack = ModItems.MASK_SET.toStack();
        stack.set(ModDataComponents.MASKS, masks());
        return stack;
    }

    private static ItemStack blanks(int count, int defects) {
        ItemStack stack = ModItems.WAFER.toStack(count);
        stack.set(ModDataComponents.WAFER, WaferState.blank(defects));
        return stack;
    }

    private static ItemStack pod(WaferState wafer, int count) {
        ItemStack pod = WaferPodItem.empty();
        WaferPodItem.fill(pod, new PodContent(wafer, count));
        return pod;
    }

    static ItemStack pod(int steps, boolean exposed, int defects, int count) {
        return pod(new WaferState(Optional.of(masks()), steps, exposed, defects), count);
    }

    private static PodContent content(ItemStack pod) {
        return pod.get(ModDataComponents.POD);
    }

    private static ItemStack in(AssemblyMachineBlockEntity machine, int slot) {
        return machine.items().getStackInSlot(slot);
    }

    private static int addedDefects(GameTestHelper helper, AssemblyMachineBlockEntity machine) {
        return LotProcesses.addedDefects(Lithography.T1,
                CleanRooms.isoClass(helper.getLevel(), machine.getBlockPos()));
    }

    /** Un rail jusqu'à la station, tournée vers l'ouest, et sa source de courant. */
    private static HoistDockBlockEntity dock(GameTestHelper helper, int fromX) {
        for (int x = fromX; x < DOCK.getX(); x++) {
            helper.setBlock(new BlockPos(x, DOCK.getY(), Z), ModBlocks.CEILING_RAIL.get());
        }
        helper.setBlock(DOCK, GridTestKit.machine(ModBlocks.HOIST_DOCK.get(), Direction.WEST));
        power(helper, DOCK.east(), 24);
        return helper.getBlockEntity(DOCK);
    }

    private static ChestBlockEntity chest(GameTestHelper helper, BlockPos pos, ItemStack... pods) {
        helper.setBlock(pos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        for (int i = 0; i < pods.length; i++) {
            chest.setItem(i, pods[i]);
        }
        return chest;
    }

    /** Raccourcit chaque travail : les durées sont vérifiées ailleurs. */
    private static void hurry(GameTestHelper helper, AssemblyMachineBlockEntity... machines) {
        helper.onEachTick(() -> {
            for (AssemblyMachineBlockEntity machine : machines) {
                if (!machine.inside().isEmpty() && machine.progress(0) > 0 && machine.progress(0) < 0.9) {
                    CompoundTag tag = machine.saveCustomOnly(helper.getLevel().registryAccess());
                    tag.putDouble("progress_ticks", 0.95 * tag.getDouble("duration_ticks"));
                    GridTestKit.load(helper, machine, tag);
                }
            }
        });
    }

    // ---- Machines ----------------------------------------------------------------------------------

    /** À la main, il prend ce qu'il a de plus nombreux ; à distance, seulement des lots complets. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void theLoaderPacksIdenticalWafers(GameTestHelper helper) {
        AssemblyMachineBlockEntity loader = place(helper, AssemblyKind.POD_LOADER);
        put(loader, 0, ModItems.WAFER_POD.toStack(3));
        put(loader, SUPPLY, blanks(3, NEW_DEFECTS));
        put(loader, SUPPLY + 1, blanks(10, 20));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(loader.status(), AssemblyStatus.READY, "état");
                    loader.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(!output(loader).isEmpty(), "pas de lot"))
                .thenExecute(() -> {
                    helper.assertValueEqual(content(output(loader)), new PodContent(WaferState.blank(20), 10), "lot");
                    helper.assertValueEqual(in(loader, 0).getCount(), 2, "boîtes vides");
                    helper.assertValueEqual(in(loader, SUPPLY).getCount(), 3, "autres wafers");
                    helper.assertTrue(in(loader, SUPPLY + 1).isEmpty(), "wafers rangés");
                    helper.assertValueEqual(output(loader).getMaxStackSize(), 1, "une boîte pleine se porte seule");
                    loader.items().extractItem(loader.kind().outputSlot(), 1, false);
                    loader.toggleRemote();
                    put(loader, SUPPLY + 1, blanks(16, NEW_DEFECTS));
                    put(loader, SUPPLY + 2, blanks(5, NEW_DEFECTS));
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(loader.status(), AssemblyStatus.NO_WAFERS, "24 wafers");
                    put(loader, SUPPLY + 3, blanks(4, NEW_DEFECTS));
                })
                .thenIdle(10)
                .thenExecute(() -> helper.assertValueEqual(loader.status(), AssemblyStatus.READY, "28 wafers"))
                .thenSucceed();
    }

    /** Une couche complète d'un lot de dix : trois doses à chaque étape, et l'air compte pour une classe de mieux. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1400)
    public static void aLotGainsALayer(GameTestHelper helper) {
        AssemblyMachineBlockEntity photo = place(helper, AssemblyKind.PHOTO_CELL, ENTRY, 48);
        AssemblyMachineBlockEntity process = place(helper, AssemblyKind.PROCESS_CELL, ENTRY.west(4), 48);
        int added = addedDefects(helper, photo);
        put(photo, 0, pod(STEPS - 1, false, NEW_DEFECTS, 10));
        put(photo, RESIST, ModItems.PHOTORESIST.toStack(8));
        put(process, SUPPLY, ModItems.PROCESS_GAS.toStack(8));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(photo.status(), AssemblyStatus.NO_OPTICS, "sans machine");
                    put(photo, SUPPLY, ModItems.WAFER_STEPPER.toStack());
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(photo.status(), AssemblyStatus.WRONG_OPTICS, "autre finesse");
                    photo.items().setStackInSlot(SUPPLY, ModItems.CONTACT_ALIGNER.toStack());
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(photo.status(), AssemblyStatus.NO_MASKS, "sans masques");
                    put(photo, MASKS + 1, maskItem());
                    photo.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(photo.progress(0) > 0.1, "insolation en cours"))
                .thenExecute(() -> photo.items().setStackInSlot(SUPPLY, ItemStack.EMPTY))
                .thenIdle(2)
                .thenExecuteFor(10, () -> {
                    helper.assertValueEqual(photo.status(), AssemblyStatus.NO_OPTICS, "machine retirée en route");
                    helper.assertTrue(photo.progress(0) < 0.2, "rien n'avance sans elle");
                })
                .thenExecute(() -> put(photo, SUPPLY, ModItems.CONTACT_ALIGNER.toStack()))
                .thenWaitUntil(() -> helper.assertTrue(!output(photo).isEmpty(), "pas insolé"))
                .thenExecute(() -> {
                    helper.assertValueEqual(content(output(photo)), content(
                            pod(STEPS - 1, true, NEW_DEFECTS + added, 10)), "lot insolé");
                    helper.assertValueEqual(in(photo, RESIST).getCount(), 5, "résine");
                    helper.assertValueEqual(in(photo, MASKS + 1).getCount(), 1, "masques");
                    IItemHandler hopper = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                            photo.getBlockPos(), Direction.UP);
                    ItemStack lot = hopper.extractItem(photo.kind().outputSlot(), 1, false);
                    helper.assertTrue(content(lot) != null, "une boîte se retire par automatisation");
                    helper.assertTrue(hopper.extractItem(MASKS + 1, 1, true).isEmpty(), "les masques, non");
                    put(process, 0, lot);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(process.status(), AssemblyStatus.NO_METAL, "sans fil");
                    put(process, SUPPLY + 3, ModItems.COPPER_WIRE.toStack(8));
                    process.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(!output(process).isEmpty(), "pas de couche"))
                .thenExecute(() -> {
                    helper.assertValueEqual(content(output(process)), content(
                            pod(STEPS, false, NEW_DEFECTS + 2 * added, 10)), "lot terminé");
                    helper.assertValueEqual(in(process, SUPPLY + 3).getCount(), 5, "fil");
                    helper.assertValueEqual(in(process, SUPPLY).getCount(), 8, "gaz");
                })
                .thenSucceed();
    }

    /** Un boîtier par puce bonne, un rebut pour huit ratées, et la boîte vide à la fin. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 700)
    public static void theProberEmptiesALot(GameTestHelper helper) {
        AssemblyMachineBlockEntity prober = place(helper, AssemblyKind.WAFER_PROBER);
        put(prober, 0, pod(STEPS, false, 38_500, 3)); // environ une puce sur deux
        put(prober, PACKAGES, ModItems.DIP_PACKAGE.toStack(64));
        put(prober, PACKAGES + 1, ModItems.DIP_PACKAGE.toStack(64));
        put(prober, PACKAGES + 2, ModItems.DIP_PACKAGE.toStack(64));
        put(prober, SUPPLY, SiliconGameTests.plan(SiliconGameTests.design(2 * DELAY_PS)));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(prober.status(), AssemblyStatus.NO_DIE_PLAN, "autre plan");
                    put(prober, SUPPLY + 1, SiliconGameTests.plan(SiliconGameTests.design(DELAY_PS)));
                    prober.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(!output(prober).isEmpty(), "lot en cours : " + prober.status()))
                .thenExecute(() -> {
                    helper.assertTrue(ItemStack.matches(output(prober), WaferPodItem.empty()), "boîte vide");
                    int chips = IntStream.range(prober.kind().outputSlot() + 1, prober.kind().slotCount() - 1)
                            .map(slot -> in(prober, slot).getCount()).sum();
                    int boxes = IntStream.range(PACKAGES, prober.kind().outputSlot())
                            .map(slot -> in(prober, slot).getCount()).sum();
                    helper.assertTrue(chips > 0 && chips < 3 * DIES, "puces : " + chips);
                    helper.assertValueEqual(boxes, 3 * DIES - chips, "boîtiers restants");
                    int scrap = in(prober, prober.kind().slotCount() - 1).getCount();
                    int ideal = (3 * DIES - chips) / ChipYield.SCRAP_PER_WAFER;
                    helper.assertTrue(scrap <= ideal && scrap >= ideal - 3, "rebuts : " + scrap + " sur " + ideal);
                    helper.assertTrue(prober.inside().isEmpty(), "encore un wafer");
                })
                .thenSucceed();
    }

    /** À court de boîtiers au milieu d'un lot, il le dit sans clignoter, et reprend dès qu'il en a. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void theProberWaitsForPackages(GameTestHelper helper) {
        AssemblyMachineBlockEntity prober = place(helper, AssemblyKind.WAFER_PROBER);
        put(prober, 0, pod(STEPS, false, NEW_DEFECTS, 2));
        put(prober, PACKAGES, ModItems.DIP_PACKAGE.toStack(64));
        put(prober, SUPPLY, SiliconGameTests.plan(SiliconGameTests.design(DELAY_PS)));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(prober::requestCycle)
                .thenWaitUntil(() -> helper.assertValueEqual(prober.status(), AssemblyStatus.NO_PACKAGES, "état"))
                .thenExecuteFor(20, () -> helper.assertValueEqual(prober.status(), AssemblyStatus.NO_PACKAGES,
                        "l'état ne change pas"))
                .thenExecute(() -> put(prober, PACKAGES + 1, ModItems.DIP_PACKAGE.toStack(64)))
                .thenWaitUntil(() -> helper.assertTrue(!output(prober).isEmpty(), "lot fini : " + prober.status()))
                .thenSucceed();
    }

    // ---- Chariot -----------------------------------------------------------------------------------

    /** Un lot en réserve compte encore pour sa commande, et une lithographie sans îlot est servie sans limite. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aLotInStockStillCounts(GameTestHelper helper) {
        AssemblyMachineBlockEntity photo = place(helper, AssemblyKind.PHOTO_CELL, PHOTO, 48);
        put(photo, SUPPLY, ModItems.CONTACT_ALIGNER.toStack());
        put(photo, MASKS, maskItem());
        HoistDockBlockEntity dock = dock(helper, 1);
        for (int y = 1; y <= DOCK.getY(); y++) {
            helper.setBlock(new BlockPos(DOCK.getX(), y, Z + 1), ModBlocks.NETWORK_CABLE.get());
        }
        helper.setBlock(new BlockPos(DOCK.getX(), 1, Z), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, STOCK.below());
        station.items().setStackInSlot(0, maskItem());
        station.toggle(0);
        ItemStack finished = pod(STEPS, false, NEW_DEFECTS, PodContent.CAPACITY);
        finished.set(ModDataComponents.ORDER, station.order(0).id());
        ChestBlockEntity stock = chest(helper, STOCK, finished);
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(dock.isHoldingWork(), "le lot en réserve n'est pas perdu");
                    helper.assertValueEqual(dock.maxLots(), 0, "pas de boucle");
                    stock.setItem(0, pod(0, false, NEW_DEFECTS, PodContent.CAPACITY));
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertTrue(!dock.isHoldingWork(), "ce lot n'est pas d'une commande");
                    dock.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(!in(photo, 0).isEmpty(), "lithographie servie"))
                .thenSucceed();
    }

    /** Des wafers vierges aux puces : une commande de 25 wafers, sans toucher à rien. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 6000, batch = "lots")
    public static void theStationRunsAFab(GameTestHelper helper) {
        AssemblyMachineBlockEntity loader = place(helper, AssemblyKind.POD_LOADER, LOADER, 24);
        AssemblyMachineBlockEntity photo = place(helper, AssemblyKind.PHOTO_CELL, PHOTO, 48);
        AssemblyMachineBlockEntity process = place(helper, AssemblyKind.PROCESS_CELL, PROCESS, 48);
        AssemblyMachineBlockEntity prober = place(helper, AssemblyKind.WAFER_PROBER, PROBER, 24);
        ChestBlockEntity stock = chest(helper, STOCK);
        HoistDockBlockEntity dock = dock(helper, 1);
        for (int x = 1; x <= DOCK.getX(); x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        for (int y = 1; y <= DOCK.getY(); y++) {
            helper.setBlock(new BlockPos(DOCK.getX(), y, Z + 1), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, new BlockPos(0, 1, Z));
        List<AssemblyMachineBlockEntity> machines = List.of(loader, photo, process, prober);
        machines.forEach(AssemblyMachineBlockEntity::toggleRemote);
        dock.toggleRemote();
        hurry(helper, loader, photo, process, prober);

        put(loader, 0, ModItems.WAFER_POD.toStack(2));
        for (int slot = 0; slot < 4; slot++) {
            put(loader, SUPPLY + slot, blanks(16, NEW_DEFECTS));
        }
        put(photo, SUPPLY, ModItems.CONTACT_ALIGNER.toStack());
        put(photo, MASKS, maskItem());
        put(photo, RESIST, ModItems.PHOTORESIST.toStack(64));
        put(process, SUPPLY, ModItems.PROCESS_GAS.toStack(64));
        put(process, SUPPLY + 1, new ItemStack(Items.BONE_MEAL, 64));
        put(process, SUPPLY + 2, new ItemStack(Items.CLAY_BALL, 64));
        put(process, SUPPLY + 3, ModItems.COPPER_WIRE.toStack(64));
        put(prober, SUPPLY, SiliconGameTests.plan(SiliconGameTests.design(DELAY_PS)));
        helper.onEachTick(() -> {
            // Les boîtiers et la place pour les puces ne sont pas le sujet ici.
            prober.items().setStackInSlot(PACKAGES, ModItems.DIP_PACKAGE.toStack(64));
            prober.items().setStackInSlot(prober.kind().outputSlot() + 1, ItemStack.EMPTY);
        });
        station.items().setStackInSlot(0, maskItem());
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(loader.status(), AssemblyStatus.AWAITING_ORDER, "avant la commande");
                    helper.assertValueEqual(station.order(0).requested(), PodContent.CAPACITY, "un lot par défaut");
                    helper.assertValueEqual(dock.stops(), 7, "arrêts sous le rail");
                    station.toggle(0);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(station.order(0).finished(), PodContent.CAPACITY,
                        "wafers finis ; " + machines.stream().map(m -> m.kind() + " " + m.status()).toList()
                                + ", chariot " + dock.status()))
                .thenWaitUntil(() -> helper.assertValueEqual(in(loader, 0).getCount(), 2, "la boîte vide revient"))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(!station.order(0).active(), "commande finie");
                    helper.assertValueEqual(station.order(0).started(), PodContent.CAPACITY, "un seul lot lancé");
                    helper.assertValueEqual(IntStream.range(0, 4).map(slot -> in(loader, SUPPLY + slot).getCount())
                            .sum(), 64 - PodContent.CAPACITY, "wafers restants");
                    helper.assertValueEqual(in(photo, RESIST).getCount(), 64 - 7 * STEPS, "résine");
                    helper.assertTrue(stock.isEmpty(), "rien en réserve");
                    helper.assertTrue(output(loader).isEmpty() && dock.carried().isEmpty(), "aucun autre lot");
                })
                .thenSucceed();
    }

    /** Une réserve suffit : le chariot y prend les lots, et y range ceux qu'aucune machine n'attend. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void theHoistUsesTheStock(GameTestHelper helper) {
        AssemblyMachineBlockEntity process = place(helper, AssemblyKind.PROCESS_CELL, PROCESS, 48);
        put(process, SUPPLY, ModItems.COPPER_WIRE.toStack(64));
        ChestBlockEntity stock = chest(helper, STOCK, pod(STEPS - 1, true, NEW_DEFECTS, 4), WaferPodItem.empty(),
                pod(1, false, NEW_DEFECTS, 4));
        HoistDockBlockEntity dock = dock(helper, 1);
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(dock.status(), HoistStatus.READY, "à distance, il attend");
                    helper.assertValueEqual(dock.stops(), 3, "arrêts");
                    helper.assertValueEqual(dock.maxLots(), 3, "limite");
                    dock.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(process.status() == AssemblyStatus.READY, "lot livré"))
                .thenExecute(() -> {
                    process.requestCycle();
                    helper.assertValueEqual(stock.getItem(1).getCount(), 1, "la boîte vide reste");
                    helper.assertTrue(stock.getItem(0).isEmpty(), "le lot est parti");
                })
                .thenWaitUntil(() -> helper.assertTrue(!output(process).isEmpty(), "couche"))
                .thenWaitUntil(() -> helper.assertTrue(dock.status() == HoistStatus.READY, "un transport à faire"))
                .thenExecute(dock::requestCycle)
                .thenWaitUntil(() -> helper.assertTrue(IntStream.range(0, stock.getContainerSize())
                        .mapToObj(stock::getItem).anyMatch(pod -> content(pod) != null
                                && content(pod).stage() == PodContent.Stage.FINISHED), "lot fini en réserve"))
                .thenWaitUntil(() -> helper.assertTrue(dock.view(0).offset().lengthSqr() == 0
                        && dock.status() == HoistStatus.WAITING, "de retour au garage"))
                .thenSucceed();
    }

    /** Sauvegardé au milieu d'un trajet, il le finit ; le rail coupé, sa boîte tombe et il rentre. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 900)
    public static void aCutRailDropsThePod(GameTestHelper helper) {
        AssemblyMachineBlockEntity process = place(helper, AssemblyKind.PROCESS_CELL, PROCESS, 48);
        chest(helper, STOCK, pod(STEPS - 1, true, NEW_DEFECTS, 4), pod(STEPS - 1, true, NEW_DEFECTS, 5));
        HoistDockBlockEntity dock = dock(helper, 1);
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(dock::requestCycle)
                .thenWaitUntil(() -> helper.assertTrue(!dock.carried().isEmpty() && dock.view(0).offset().x < -2,
                        "en route"))
                .thenExecute(() -> {
                    GridTestKit.load(helper, dock, dock.saveCustomOnly(helper.getLevel().registryAccess()));
                    helper.assertValueEqual(content(dock.carried()).count(), 4, "boîte gardée");
                })
                .thenWaitUntil(() -> helper.assertTrue(!in(process, 0).isEmpty(), "livrée malgré le rechargement"))
                .thenExecute(() -> process.items().setStackInSlot(0, ItemStack.EMPTY))
                .thenWaitUntil(() -> helper.assertTrue(dock.status() == HoistStatus.READY, "prêt"))
                .thenExecute(dock::requestCycle)
                .thenWaitUntil(() -> helper.assertTrue(!dock.carried().isEmpty() && dock.view(0).offset().x < -1.6,
                        "deuxième boîte en route"))
                .thenExecute(() -> helper.setBlock(new BlockPos(9, DOCK.getY(), Z), Blocks.AIR))
                .thenWaitUntil(() -> helper.assertTrue(dock.carried().isEmpty(), "boîte lâchée"))
                .thenExecute(() -> {
                    helper.assertValueEqual(AssemblyGameTests.dropped(helper, new BlockPos(10, DOCK.getY(), Z),
                            ModItems.WAFER_POD.get()), 1, "boîte au sol");
                    helper.assertTrue(dock.view(0).offset().lengthSqr() == 0, "au garage");
                    helper.assertTrue(in(process, 0).isEmpty(), "rien livré");
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void oneHoistPerRail(GameTestHelper helper) {
        chest(helper, STOCK);
        HoistDockBlockEntity dock = dock(helper, 1);
        BlockPos other = new BlockPos(0, DOCK.getY(), Z);
        helper.setBlock(other, GridTestKit.machine(ModBlocks.HOIST_DOCK.get(), Direction.EAST));
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(dock.status(), HoistStatus.SHARED_RAIL, "deux stations");
                    // Tournée ailleurs, la seconde n'est plus sur ce rail.
                    helper.setBlock(other, GridTestKit.machine(ModBlocks.HOIST_DOCK.get(), Direction.NORTH));
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(dock.status(), HoistStatus.WAITING, "seule");
                    helper.setBlock(STOCK, Blocks.AIR);
                })
                .thenIdle(30)
                .thenExecute(() -> helper.assertValueEqual(dock.status(), HoistStatus.NO_STOP, "rien dessous"))
                .thenSucceed();
    }
}
