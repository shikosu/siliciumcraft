package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.assertOutput;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.SiliconGameTests.fill;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Toute la chaîne, du quartz à une carte à puce qui fonctionne : chaque machine reçoit ce que la
 * précédente a produit. Une opération par machine, poussée au bout ; quand il en faudrait plusieurs, la
 * pile obtenue est agrandie.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SiliconChainGameTests {

    private static final Lithography TIER = Lithography.T1;
    /** Demi-période du quartz de la carte finale : 5 ticks, lisible à la redstone. */
    private static final long HALF_PERIOD_PS = 5 * Board.TICK_PS;

    /** La chaîne en cours : la machine posée et ce qui passe de l'une à l'autre. */
    static final class Chain {
        final GameTestHelper helper;
        final GameTestSequence sequence;
        MachineBlockEntity machine;
        ItemStack carried = ItemStack.EMPTY;
        ItemStack masks = ItemStack.EMPTY;

        Chain(GameTestHelper helper) {
            this.helper = helper;
            this.sequence = helper.startSequence();
        }

        /** Remplace la machine par celle-ci, la remplit, attend sa sortie et la prend. */
        void step(Block block, int volts, Item product, Consumer<MachineBlockEntity> setup) {
            sequence.thenExecute(() -> {
                        MachineGameTests.swap(helper, block);
                        machine = MachineGameTests.place(helper, block, volts);
                        setup.accept(machine);
                    })
                    .thenIdle(SiliconGameTests.REACT_TICKS)
                    // La soudure avance pièce par pièce : elle garde sa durée réelle.
                    .thenExecute(() -> {
                        if (machine.kind().process() != null) {
                            SiliconGameTests.setProgress(helper, machine, 1.0e9);
                        }
                    })
                    .thenWaitUntil(() -> assertOutput(helper, machine, product))
                    .thenExecute(() -> carried = output(machine).copy());
        }
    }

    static ItemStack material(ProcessStep step) {
        return switch (step.material()) {
            case GAS -> ModItems.PROCESS_GAS.toStack();
            case N_DOPANT -> new ItemStack(Items.BONE_MEAL);
            case P_DOPANT -> new ItemStack(Items.CLAY_BALL);
            case METAL -> ModItems.COPPER_WIRE.toStack();
        };
    }

    /** Une puce analogique est minuscule : le wafer entier doit tenir dans le testeur, et rend des composants. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void analogWafersBecomeComponents(GameTestHelper helper) {
        Chain chain = new Chain(helper);
        for (MacroKind kind : List.of(MacroKind.REGULATOR, MacroKind.OP_AMP, MacroKind.OP_AMP_AUDIO,
                MacroKind.OTA)) {
            Item product = ModItems.forComponent(kind.name().toLowerCase(Locale.ROOT)).orElseThrow();
            ItemStack plan = ModItems.MACRO_PLAN.toStack();
            plan.set(ModDataComponents.MACRO, MacroSpec.fixed(kind));
            for (Lithography tier : Lithography.values()) {
                Block machine = switch (tier) {
                    case T1 -> ModBlocks.CONTACT_ALIGNER.get();
                    case T2 -> ModBlocks.WAFER_STEPPER.get();
                    case T3 -> ModBlocks.EXCIMER_SCANNER.get();
                };
                chain.step(machine, tier == Lithography.T3 ? 48 : 24, ModItems.MASK_SET.get(), aligner -> fill(aligner,
                        ModItems.MASK_BLANK.toStack(tier.steps().size()), plan.copy()));
                chain.step(ModBlocks.CHIP_TESTER.get(), 24, product, tester -> {
                    ItemStack wafer = ModItems.WAFER.toStack();
                    wafer.set(ModDataComponents.WAFER, new WaferState(Optional.of(
                            chain.carried.get(ModDataComponents.MASKS)), tier.steps().size(), false, 0));
                    fill(tester, wafer, plan.copy(), ModItems.DIP_PACKAGE.toStack(64));
                });
                chain.sequence.thenExecute(() -> helper.assertValueEqual(chain.carried.getCount(),
                        MacroSpec.fixed(kind).die(tier).diesPerWafer(tier), kind + " " + tier));
            }
        }
        chain.sequence.thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void quartzBecomesARunningChipBoard(GameTestHelper helper) {
        Chain chain = new Chain(helper);
        ItemStack chipPlan = SiliconGameTests.plan(SiliconGameTests.design(10_000));

        chain.step(ModBlocks.ARC_FURNACE.get(), 24, ModItems.RAW_SILICON.get(),
                machine -> fill(machine, new ItemStack(Items.QUARTZ), new ItemStack(Items.COAL, 2)));
        chain.step(ModBlocks.CRYSTAL_PULLER.get(), 48, ModItems.SILICON_INGOT.get(),
                machine -> fill(machine, chain.carried.copyWithCount(8), new ItemStack(Items.CLAY_BALL)));
        chain.step(ModBlocks.WAFER_SAW.get(), 24, ModItems.WAFER.get(), machine -> fill(machine, chain.carried));
        ItemStack[] wafers = new ItemStack[1];
        chain.sequence.thenExecute(() -> wafers[0] = chain.carried);
        chain.step(ModBlocks.CONTACT_ALIGNER.get(), 24, ModItems.MASK_SET.get(), machine -> fill(machine,
                ModItems.MASK_BLANK.toStack(TIER.steps().size()), chipPlan.copy()));
        chain.sequence.thenExecute(() -> {
            chain.masks = chain.carried;
            chain.carried = wafers[0];
        });
        for (ProcessStep step : TIER.steps()) {
            chain.step(ModBlocks.CONTACT_ALIGNER.get(), 24, ModItems.WAFER.get(), machine -> fill(machine,
                    chain.carried, chain.masks.copy(), ModItems.PHOTORESIST.toStack()));
            chain.step(ModBlocks.PROCESS_STATION.get(), 24, ModItems.WAFER.get(),
                    machine -> fill(machine, chain.carried, material(step)));
        }
        chain.step(ModBlocks.CHIP_TESTER.get(), 24, ModItems.CHIP.get(), machine -> fill(machine, chain.carried,
                chipPlan.copy(), ModItems.DIP_PACKAGE.toStack(64)));

        // La carte : un quartz, la puce, une sortie. Son plan part du circuit que porte la puce.
        ItemStack[] chip = new ItemStack[1];
        ItemStack boardPlan = ModItems.LOGIC_PLAN.toStack();
        chain.sequence.thenExecute(() -> {
            chip[0] = chain.carried;
            BoardStacks.write(boardPlan, BoardTestKit.chipBoard(chip[0].get(ModDataComponents.LOGIC), TIER,
                    new LogicElement.Clock(HALF_PERIOD_PS, true)));
        });
        chain.step(ModBlocks.LAMINATING_PRESS.get(), 24, ModItems.COPPER_CLAD.get(),
                machine -> fill(machine, ModItems.LAMINATE.toStack(), new ItemStack(Items.COPPER_INGOT)));
        chain.step(ModBlocks.ETCHING_STATION.get(), 24, ModItems.ETCHED_BOARD.get(),
                machine -> fill(machine, chain.carried, boardPlan.copy()));
        chain.step(ModBlocks.CNC_DRILL.get(), 24, ModItems.DRILLED_BOARD.get(),
                machine -> fill(machine, chain.carried));
        chain.step(ModBlocks.SOLDERING_STATION.get(), 24, ModItems.PCB.get(), machine -> fill(machine,
                chain.carried, boardPlan.copy(), chip[0].copyWithCount(1), ModItems.QUARTZ_CRYSTAL.toStack()));

        BlockPos pos = new BlockPos(3, 1, 4);
        chain.sequence.thenExecute(() -> {
                    helper.assertTrue(chain.machine.items().getStackInSlot(3).isEmpty(), "quartz non consommé");
                    BoardDesign design = BoardStacks.read(chain.carried).orElseThrow();
                    PcbBlockEntity pcb = BoardTestKit.place(helper, pos, Direction.EAST, design);
                    BoardTestKit.power(helper, pos);
                    helper.assertTrue(pcb.design().isPresent(), "carte sans plan");
                })
                // Le quartz bat : la sortie change d'elle-même, dans les deux sens.
                .thenWaitUntil(() -> assertOut(helper, pos, 15))
                .thenWaitUntil(() -> assertOut(helper, pos, 0))
                .thenWaitUntil(() -> assertOut(helper, pos, 15))
                .thenSucceed();
    }

    private static void assertOut(GameTestHelper helper, BlockPos board, int level) {
        helper.assertValueEqual(BoardTestKit.rightSignal(helper, board), level, "Y");
    }
}
