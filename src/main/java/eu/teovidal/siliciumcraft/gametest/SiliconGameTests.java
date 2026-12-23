package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.THIRD_SLOT;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.assertOutput;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.place;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.put;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Four à diffusion et chaîne du silicium. Les emplacements sont préremplis, et l'avancement poussé au
 * bout : les durées réelles (jusqu'à trois minutes) ne sont pas attendues.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SiliconGameTests {

    /** Ticks laissés à la machine pour réagir à un changement de contenu. */
    private static final int REACT_TICKS = 2;

    private static LogicDesign design(long delayPs, Map<String, Integer> bom) {
        return LogicPlanGameTests.inverter(new GateModel(new UUID(0, 10), "NOT", GateType.NOT, 1,
                GateSpecs.combinational(delayPs, 0, 0, 50), new Bom(bom)));
    }

    private static LogicDesign design(long delayPs) {
        return design(delayPs, Map.of("nmos", 1, "pmos", 1));
    }

    private static ItemStack plan(LogicDesign design) {
        ItemStack stack = ModItems.LOGIC_PLAN.toStack();
        stack.set(ModDataComponents.LOGIC, design);
        return stack;
    }

    private static MaskSet masks(String name, long delayPs, Lithography tier) {
        return new MaskSet(new DesignRef(name, Fingerprint.silicon(design(delayPs))), tier);
    }

    private static ItemStack maskSet(MaskSet masks) {
        ItemStack stack = ModItems.MASK_SET.toStack();
        stack.set(ModDataComponents.MASKS, masks);
        return stack;
    }

    private static ItemStack wafer(WaferState state) {
        ItemStack stack = ModItems.WAFER.toStack();
        stack.set(ModDataComponents.WAFER, state);
        return stack;
    }

    private static ItemStack wafer(MaskSet masks, int steps, boolean exposed, int defects) {
        return wafer(new WaferState(Optional.of(masks), steps, exposed, defects));
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack in(MachineBlockEntity machine, int slot) {
        return machine.items().getStackInSlot(slot);
    }

    /** Vide la machine, puis pose ces piles dans les premiers emplacements. */
    private static void fill(MachineBlockEntity machine, ItemStack... stacks) {
        for (int slot = 0; slot < machine.items().getSlots(); slot++) {
            put(machine, slot, slot < stacks.length ? stacks[slot] : ItemStack.EMPTY);
        }
    }

    private static void setProgress(GameTestHelper helper, MachineBlockEntity machine, double ticks) {
        CompoundTag tag = machine.saveWithFullMetadata(helper.getLevel().registryAccess());
        tag.putDouble("progress_ticks", ticks);
        GridTestKit.load(helper, machine, tag);
    }

    /** Vérifie que la machine s'arrête dans cet état, sans rien produire. */
    private static GameTestSequence stops(GameTestSequence sequence, GameTestHelper helper,
            MachineBlockEntity machine, MachineStatus status, Runnable setup) {
        return sequence.thenExecute(setup).thenIdle(REACT_TICKS).thenExecute(() -> {
            helper.assertValueEqual(machine.status(), status, "état");
            helper.assertTrue(output(machine).isEmpty(), "sortie produite : " + output(machine));
        });
    }

    /** Remplit la machine, pousse l'opération au bout et vérifie le résultat. */
    private static GameTestSequence produces(GameTestSequence sequence, GameTestHelper helper,
            MachineBlockEntity machine, Item item, Runnable setup, Runnable check) {
        return sequence.thenExecute(setup).thenIdle(REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(output(machine).isEmpty(), "trop tôt");
                    setProgress(helper, machine, 1.0e9);
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, item))
                .thenExecute(check);
    }

    private static void diffusion(MachineBlockEntity machine, ItemStack top, ItemStack middle, ItemStack bottom) {
        // Fils sur deux emplacements : la machine doit les réunir.
        fill(machine, top, middle, bottom, ModItems.RAW_SILICON.toStack(2), ModItems.COPPER_WIRE.toStack(1),
                ModItems.COPPER_WIRE.toStack(4));
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void diffusionFurnaceMakesSemiconductors(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.DIFFUSION_FURNACE.get(), 24);
        ItemStack n = new ItemStack(Items.BONE_MEAL);
        ItemStack p = new ItemStack(Items.CLAY_BALL);
        ItemStack oxide = new ItemStack(Items.GLASS_PANE);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.UNKNOWN_STACK,
                () -> diffusion(machine, n.copy(), n.copy(), n.copy()));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> diffusion(machine, n.copy(), p.copy(), ItemStack.EMPTY));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, n.copy(), p.copy(), n.copy(), ModItems.RAW_SILICON.toStack(),
                        ModItems.COPPER_WIRE.toStack(2)));
        stops(sequence, helper, machine, MachineStatus.IDLE, () -> fill(machine));
        // Une opération entière à la durée réelle, pour les autres on la pousse au bout.
        sequence.thenExecute(() -> diffusion(machine, n.copy(), p.copy(), n.copy()))
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.NPN.get()))
                .thenExecute(() -> {
                    helper.assertValueEqual(output(machine).getCount(), 4, "transistors");
                    helper.assertValueEqual(in(machine, 3).getCount(), 1, "silicium restant");
                    helper.assertValueEqual(in(machine, 4).getCount() + in(machine, 5).getCount(), 2, "fils");
                    helper.assertTrue(in(machine, BOARD_SLOT).isEmpty(), "couche non consommée");
                });
        produces(sequence, helper, machine, ModItems.PNP.get(),
                () -> diffusion(machine, p.copy(), n.copy(), p.copy()), () -> { });
        produces(sequence, helper, machine, ModItems.NMOS.get(),
                () -> diffusion(machine, n.copy(), oxide.copy(), n.copy()), () -> { });
        produces(sequence, helper, machine, ModItems.PMOS.get(),
                () -> diffusion(machine, p.copy(), oxide.copy(), p.copy()), () -> { });
        produces(sequence, helper, machine, ModItems.DIODE.get(),
                () -> diffusion(machine, p.copy(), n.copy(), ItemStack.EMPTY),
                () -> helper.assertValueEqual(in(machine, 4).getCount() + in(machine, 5).getCount(), 3, "fils"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void arcFurnaceReducesQuartz(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.ARC_FURNACE.get(), 24);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, stack(Items.QUARTZ, 1), stack(Items.COAL, 1)));
        produces(sequence, helper, machine, ModItems.RAW_SILICON.get(),
                () -> fill(machine, stack(Items.QUARTZ, 2), stack(Items.CHARCOAL, 3)), () -> {
                    helper.assertValueEqual(output(machine).getCount(), 1, "silicium");
                    helper.assertValueEqual(in(machine, BOARD_SLOT).getCount(), 1, "quartz");
                    helper.assertValueEqual(in(machine, SECOND_SLOT).getCount(), 1, "charbon");
                }).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void crystalPullerGrowsIngots(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CRYSTAL_PULLER.get(), 24);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, ModItems.RAW_SILICON.toStack(7), stack(Items.CLAY_BALL, 1)));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, ModItems.RAW_SILICON.toStack(8)));
        produces(sequence, helper, machine, ModItems.SILICON_INGOT.get(),
                () -> fill(machine, ModItems.RAW_SILICON.toStack(9), stack(Items.CLAY_BALL, 2)), () -> {
                    helper.assertValueEqual(in(machine, BOARD_SLOT).getCount(), 1, "silicium");
                    helper.assertValueEqual(in(machine, SECOND_SLOT).getCount(), 1, "dopant");
                });
        produces(sequence, helper, machine, ModItems.REFINED_SILICON_INGOT.get(),
                () -> fill(machine, ModItems.SILICON_INGOT.toStack()),
                () -> helper.assertTrue(in(machine, BOARD_SLOT).isEmpty(), "lingot gardé"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void waferSawCutsBlankWafers(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.WAFER_SAW.get(), 24);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.IDLE, () -> fill(machine));
        for (boolean refined : new boolean[] {false, true}) {
            int defects = refined ? ChipYield.REFINED_WAFER_DEFECTS : ChipYield.NEW_WAFER_DEFECTS;
            produces(sequence, helper, machine, ModItems.WAFER.get(),
                    () -> fill(machine, (refined ? ModItems.REFINED_SILICON_INGOT : ModItems.SILICON_INGOT).toStack()),
                    () -> {
                        helper.assertValueEqual(output(machine).getCount(), 8, "wafers");
                        helper.assertValueEqual(output(machine).get(ModDataComponents.WAFER),
                                WaferState.blank(defects), "wafer");
                    });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void contactAlignerWritesMasks(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CONTACT_ALIGNER.get(), 24);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.BLANK_PLAN,
                () -> fill(machine, ModItems.MASK_BLANK.toStack(7), ModItems.LOGIC_PLAN.toStack()));
        stops(sequence, helper, machine, MachineStatus.REFUSED, () -> fill(machine,
                ModItems.MASK_BLANK.toStack(7), plan(design(10_000, Map.of("nmos", 1, "resistor", 1)))));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, ModItems.MASK_BLANK.toStack(6), plan(design(10_000))));
        // Sept couches : sept fois la durée d'une insolation.
        double duration = 7 * machine.kind().durationTicks();
        sequence.thenExecute(() -> fill(machine, ModItems.MASK_BLANK.toStack(9), plan(design(10_000))))
                .thenIdle(REACT_TICKS)
                .thenExecute(() -> setProgress(helper, machine, duration - 20))
                .thenIdle(REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(output(machine).isEmpty(), "masques finis trop tôt");
                    setProgress(helper, machine, duration);
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.MASK_SET.get()))
                .thenExecute(() -> {
                    helper.assertValueEqual(output(machine).get(ModDataComponents.MASKS),
                            masks("INV", 10_000, Lithography.T1), "masques");
                    helper.assertValueEqual(in(machine, BOARD_SLOT).getCount(), 2, "masques vierges");
                    helper.assertTrue(!in(machine, SECOND_SLOT).isEmpty(), "plan consommé");
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void contactAlignerExposesWafers(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CONTACT_ALIGNER.get(), 24);
        MaskSet masks = masks("INV", 10_000, Lithography.T1);
        ItemStack blank = wafer(WaferState.blank(50));
        ItemStack resist = ModItems.PHOTORESIST.toStack();
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, blank.copy(), maskSet(masks)));
        stops(sequence, helper, machine, MachineStatus.WRONG_TIER, () -> fill(machine, blank.copy(),
                maskSet(masks("INV", 10_000, Lithography.T2)), resist.copy()));
        stops(sequence, helper, machine, MachineStatus.ALREADY_EXPOSED,
                () -> fill(machine, wafer(masks, 2, true, 50), maskSet(masks), resist.copy()));
        stops(sequence, helper, machine, MachineStatus.FINISHED_WAFER,
                () -> fill(machine, wafer(masks, 7, false, 50), maskSet(masks), resist.copy()));
        produces(sequence, helper, machine, ModItems.WAFER.get(),
                () -> fill(machine, blank.copyWithCount(2), maskSet(masks), resist.copyWithCount(2)), () -> {
                    int defects = 50 + ChipYield.addedDefects(Lithography.T1, machine.isoClass());
                    helper.assertValueEqual(output(machine).get(ModDataComponents.WAFER),
                            new WaferState(Optional.of(masks), 0, true, defects), "wafer");
                    helper.assertValueEqual(in(machine, BOARD_SLOT).getCount(), 1, "wafers");
                    helper.assertValueEqual(in(machine, THIRD_SLOT).getCount(), 1, "résine");
                    helper.assertValueEqual(in(machine, SECOND_SLOT).getCount(), 1, "masques");
                }).thenSucceed();
    }

    /** Un wafer entamé ne reprend qu'avec le même dessin ; le nom du plan ne compte pas. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void startedWaferRefusesOtherMasks(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CONTACT_ALIGNER.get(), 24);
        MaskSet first = masks("INV", 10_000, Lithography.T1);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.MISMATCH, () -> fill(machine, wafer(first, 3, false, 50),
                maskSet(masks("INV", 20_000, Lithography.T1)), ModItems.PHOTORESIST.toStack()));
        produces(sequence, helper, machine, ModItems.WAFER.get(),
                () -> fill(machine, wafer(first, 3, false, 50),
                        maskSet(masks("renommé", 10_000, Lithography.T1)), ModItems.PHOTORESIST.toStack()),
                () -> helper.assertValueEqual(output(machine).get(ModDataComponents.WAFER).masks(),
                        Optional.of(first), "masques d'origine")).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void waferStepperWorksAtTierTwo(GameTestHelper helper) {
        fineLithography(helper, place(helper, ModBlocks.WAFER_STEPPER.get(), 24), Lithography.T2);
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void excimerScannerWorksAtTierThree(GameTestHelper helper) {
        fineLithography(helper, place(helper, ModBlocks.EXCIMER_SCANNER.get(), 24), Lithography.T3);
    }

    private static void fineLithography(GameTestHelper helper, MachineBlockEntity machine, Lithography tier) {
        int layers = tier.steps().size();
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.WRONG_TIER, () -> fill(machine,
                wafer(WaferState.blank(50)), maskSet(masks("INV", 10_000, Lithography.T1)),
                ModItems.PHOTORESIST.toStack()));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, ModItems.MASK_BLANK.toStack(layers - 1), plan(design(10_000))));
        produces(sequence, helper, machine, ModItems.MASK_SET.get(),
                () -> fill(machine, ModItems.MASK_BLANK.toStack(layers), plan(design(10_000))),
                () -> helper.assertValueEqual(output(machine).get(ModDataComponents.MASKS),
                        masks("INV", 10_000, tier), "masques")).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void processStationAddsLayers(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.PROCESS_STATION.get(), 24);
        MaskSet masks = masks("INV", 10_000, Lithography.T1);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.NOT_EXPOSED,
                () -> fill(machine, wafer(masks, 0, false, 50), ModItems.PROCESS_GAS.toStack()));
        stops(sequence, helper, machine, MachineStatus.NOT_EXPOSED,
                () -> fill(machine, wafer(WaferState.blank(50)), ModItems.PROCESS_GAS.toStack()));
        // Deuxième couche : le caisson N, qui veut un dopant N et rien d'autre.
        stops(sequence, helper, machine, MachineStatus.MISSING, () -> fill(machine, wafer(masks, 1, true, 50),
                ModItems.PROCESS_GAS.toStack(), stack(Items.CLAY_BALL, 1), ModItems.COPPER_WIRE.toStack()));
        produces(sequence, helper, machine, ModItems.WAFER.get(),
                () -> fill(machine, wafer(masks, 1, true, 50), ModItems.PROCESS_GAS.toStack(),
                        stack(Items.BONE_MEAL, 3)), () -> {
                    int defects = 50 + ChipYield.addedDefects(Lithography.T1, machine.isoClass());
                    helper.assertValueEqual(output(machine).get(ModDataComponents.WAFER),
                            new WaferState(Optional.of(masks), 2, false, defects), "wafer");
                    helper.assertValueEqual(in(machine, 1).getCount(), 1, "gaz consommé à tort");
                    helper.assertValueEqual(in(machine, 2).getCount(), 2, "dopant");
                });
        // Dernière couche : le métal.
        produces(sequence, helper, machine, ModItems.WAFER.get(),
                () -> fill(machine, wafer(masks, 6, true, 50), ModItems.COPPER_WIRE.toStack(2)), () -> {
                    helper.assertTrue(output(machine).get(ModDataComponents.WAFER).isFinished(), "inachevé");
                    helper.assertValueEqual(in(machine, 1).getCount(), 1, "fil");
                }).thenSucceed();
    }

    /** Puces + rebuts = puces du wafer ; boîtiers consommés = puces bonnes. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void chipTesterSortsDies(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CHIP_TESTER.get(), 24);
        LogicDesign design = design(10_000);
        MaskSet masks = masks("INV", 10_000, Lithography.T1);
        // Une puce de deux transistors est minuscule : 64 par wafer. Avec 385 défauts par cm², environ une
        // sur deux est bonne ; qu'elles le soient toutes, ou aucune, a une probabilité de l'ordre de 2^-64.
        ItemStack dirty = wafer(masks, 7, false, 38_500);
        int scrapSlot = machine.kind().outputSlot() + 1;
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.UNFINISHED_WAFER, () -> fill(machine,
                wafer(masks, 6, false, 50), plan(design), ModItems.DIP_PACKAGE.toStack(64)));
        stops(sequence, helper, machine, MachineStatus.MISMATCH, () -> fill(machine,
                dirty.copy(), plan(design(20_000)), ModItems.DIP_PACKAGE.toStack(64)));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, dirty.copy(), plan(design), ModItems.DIP_PACKAGE.toStack(63)));
        stops(sequence, helper, machine, MachineStatus.MISSING,
                () -> fill(machine, dirty.copy(), plan(design), ModItems.QFP_PACKAGE.toStack(64)));
        produces(sequence, helper, machine, ModItems.CHIP.get(),
                () -> fill(machine, dirty.copy(), plan(design), ModItems.DIP_PACKAGE.toStack(64)), () -> {
                    ItemStack chips = output(machine);
                    int good = chips.getCount();
                    helper.assertTrue(good > 0 && good < 64, "puces bonnes : " + good);
                    helper.assertValueEqual(good + in(machine, scrapSlot).getCount(), 64, "total");
                    helper.assertTrue(in(machine, scrapSlot).is(ModItems.SILICON_SCRAP.get()), "rebuts");
                    helper.assertValueEqual(in(machine, THIRD_SLOT).getCount(), 64 - good, "boîtiers restants");
                    helper.assertTrue(in(machine, BOARD_SLOT).isEmpty(), "wafer gardé");
                    helper.assertTrue(!in(machine, SECOND_SLOT).isEmpty(), "plan consommé");
                    helper.assertValueEqual(chips.get(ModDataComponents.LOGIC), design, "circuit");
                    helper.assertValueEqual(chips.get(ModDataComponents.SILICON_CHIP), new SiliconChip(
                            new ChipKey(masks.design().fingerprint(), Lithography.T1), 2, 4), "puce");
                    helper.assertValueEqual(chips.getHoverName().getString(), "INV", "nom");
                });
        // Wafer parfait : aucune puce perdue, donc aucun rebut.
        produces(sequence, helper, machine, ModItems.CHIP.get(),
                () -> fill(machine, wafer(masks, 7, false, 0), plan(design), ModItems.DIP_PACKAGE.toStack(64)),
                () -> {
                    helper.assertValueEqual(output(machine).getCount(), 64, "puces");
                    helper.assertTrue(in(machine, scrapSlot).isEmpty(), "rebuts d'un wafer parfait");
                    helper.assertTrue(in(machine, THIRD_SLOT).isEmpty(), "boîtiers");
                }).thenSucceed();
    }

    /** Ce que les emplacements acceptent : {@code setStackInSlot}, dans les autres tests, ne le vérifie pas. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void siliconMachinesFilterTheirSlots(GameTestHelper helper) {
        accepts(helper, MachineKind.DIFFUSION_FURNACE, Items.BONE_MEAL, Items.CLAY_BALL, Items.GLASS_PANE,
                ModItems.RAW_SILICON.get());
        accepts(helper, MachineKind.ARC_FURNACE, Items.QUARTZ, Items.CHARCOAL);
        accepts(helper, MachineKind.CRYSTAL_PULLER, ModItems.RAW_SILICON.get(), Items.CLAY_BALL);
        accepts(helper, MachineKind.WAFER_SAW, ModItems.REFINED_SILICON_INGOT.get());
        for (MachineKind kind : List.of(MachineKind.CONTACT_ALIGNER, MachineKind.WAFER_STEPPER,
                MachineKind.EXCIMER_SCANNER)) {
            accepts(helper, kind, ModItems.MASK_BLANK.get(), ModItems.MASK_SET.get(), ModItems.PHOTORESIST.get());
        }
        accepts(helper, MachineKind.PROCESS_STATION, ModItems.WAFER.get(), ModItems.PROCESS_GAS.get());
        accepts(helper, MachineKind.CHIP_TESTER, ModItems.WAFER.get(), ModItems.LOGIC_PLAN.get(),
                ModItems.QFP_PACKAGE.get());
        helper.succeed();
    }

    /**
     * @param items pour chacun des premiers emplacements, un item qu'il doit accepter ; aucun ne doit
     *              accepter de terre, ni les sorties quoi que ce soit
     */
    private static void accepts(GameTestHelper helper, MachineKind kind, Item... items) {
        for (int slot = 0; slot < items.length; slot++) {
            helper.assertTrue(kind.accepts(slot, new ItemStack(items[slot])), kind + " refuse " + items[slot]);
            helper.assertTrue(!kind.accepts(slot, new ItemStack(Items.DIRT)), kind + " accepte de la terre");
        }
        helper.assertTrue(!kind.accepts(kind.outputSlot(), new ItemStack(items[0])), kind + " : sortie");
    }

}
