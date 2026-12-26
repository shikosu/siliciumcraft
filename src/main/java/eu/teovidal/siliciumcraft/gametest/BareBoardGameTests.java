package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.BOARDS;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.ENTRY;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.Z;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.assertOutput;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.marked;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.place;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.plan;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.put;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Livraison 4 de l'industrie : ligne de gravure, perceuse multibroche, et comptage des panneaux par le poste. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BareBoardGameTests {

    private BareBoardGameTests() {
    }

    /** Un appui, un panneau ; il en sort gravé au plan de l'emplacement, qui reste là. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void theEtchingLineDrawsThePlan(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.ETCHING_LINE);
        BoardDesign design = BoardTestKit.inverter();
        put(line, 0, ModItems.COPPER_CLAD_PANEL.toStack(3));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.PLAN_NEEDED, "sans plan");
                    put(line, 1, plan(design));
                    line.requestCycle(); // la vérification du plan prend un instant : l'appui l'attend
                })
                .thenWaitUntil(() -> helper.assertValueEqual(line.panels(0).size(), 1, "panneau entré"))
                .thenIdle(100)
                .thenExecute(() -> GridTestKit.load(helper, line,
                        line.saveCustomOnly(helper.getLevel().registryAccess()))) // en plein travail
                .thenWaitUntil(() -> assertOutput(helper, line, ModItems.ETCHED_PANEL, 1))
                .thenExecute(() -> {
                    helper.assertTrue(ItemStack.isSameItemSameComponents(output(line),
                            marked(ModItems.ETCHED_PANEL, design)), "panneau : " + output(line).getComponentsPatch());
                    helper.assertValueEqual(line.items().getStackInSlot(0).getCount(), 2, "un seul panneau par appui");
                    helper.assertTrue(!line.items().getStackInSlot(1).isEmpty(), "plan gardé");
                })
                .thenSucceed();
    }

    /** Cassée en plein travail, la ligne rend un panneau cuivré ordinaire. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aBrokenEtchingLineGivesThePanelBack(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.ETCHING_LINE);
        put(line, 0, ModItems.COPPER_CLAD_PANEL.toStack(3));
        put(line, 1, plan(BoardTestKit.inverter()));
        line.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(line.panels(0).size(), 1, "panneau entré"))
                .thenExecute(() -> helper.getLevel().destroyBlock(helper.absolutePos(ENTRY), true))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(AssemblyGameTests.dropped(helper, ENTRY, ModItems.COPPER_CLAD_PANEL.get()),
                            3, "panneaux rendus");
                    AssemblyGameTests.discardDrops(helper, ENTRY);
                })
                .thenSucceed();
    }

    /** Sans courant, le tapis s'arrête et le dit ; le courant revenu, il repart. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void theEtchingLineStopsWithoutPower(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.ETCHING_LINE);
        BlockPos cable = ENTRY.north();
        put(line, 0, ModItems.COPPER_CLAD_PANEL.toStack());
        put(line, 1, plan(BoardTestKit.inverter()));
        line.requestCycle();
        double[] position = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(line.progress(0) > 0.1, "en route"))
                .thenExecute(() -> helper.destroyBlock(cable))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.NO_POWER, "état");
                    position[0] = line.progress(0);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.progress(0), position[0], "tapis arrêté");
                    helper.setBlock(cable, ModBlocks.COPPER_CABLE.get());
                })
                .thenWaitUntil(() -> assertOutput(helper, line, ModItems.ETCHED_PANEL, 1))
                .thenSucceed();
    }

    /** Une pile de quatre panneaux d'un coup, jamais cinq, et jamais deux plans mélangés. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void theDrillTakesFourPanels(GameTestHelper helper) {
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL);
        put(drill, 0, marked(ModItems.ETCHED_PANEL, BoardTestKit.inverter()).copyWithCount(5));
        drill.requestCycle();
        helper.startSequence()
                .thenIdle(150)
                .thenExecute(() -> {
                    helper.assertValueEqual(drill.inside().getCount(), 4, "panneaux dans la pile");
                    GridTestKit.load(helper, drill, drill.saveCustomOnly(helper.getLevel().registryAccess()));
                })
                .thenWaitUntil(() -> assertOutput(helper, drill, ModItems.DRILLED_PANEL, 4))
                .thenExecute(() -> {
                    helper.assertTrue(ItemStack.isSameItemSameComponents(output(drill),
                            marked(ModItems.DRILLED_PANEL, BoardTestKit.inverter())), "plan des panneaux");
                    helper.assertValueEqual(drill.items().getStackInSlot(0).getCount(), 1, "panneau restant");
                })
                .thenSucceed();
    }

    /** Aux ordres du poste, elle ne perce pas plus de panneaux que la commande n'en demande. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void theDrillObeysTheOrder(GameTestHelper helper) {
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, ENTRY.below().west());
        BoardDesign design = BoardTestKit.inverter();
        put(drill, 0, marked(ModItems.ETCHED_PANEL, design).copyWithCount(8));
        drill.toggleRemote();
        station.items().setStackInSlot(0, plan(design));
        station.addRequested(0, 2); // dix cartes : deux panneaux
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, drill, ModItems.DRILLED_PANEL, 2))
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(station.order(0).started(), 2 * BOARDS, "cartes lancées");
                    helper.assertValueEqual(drill.items().getStackInSlot(0).getCount(), 6, "panneaux gardés");
                    helper.assertValueEqual(output(drill).get(ModDataComponents.ORDER), station.order(0).id(),
                            "marque");
                })
                .thenSucceed();
    }

    /** Des panneaux percés avant la commande attendent en sortie : ils ne prennent pas la marque des suivants. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 800)
    public static void olderPanelsAreNotCounted(GameTestHelper helper) {
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, ENTRY.below().west());
        BoardDesign design = BoardTestKit.inverter();
        int exit = drill.kind().outputSlot();
        put(drill, exit, marked(ModItems.DRILLED_PANEL, design).copyWithCount(3));
        ItemStack etched = marked(ModItems.ETCHED_PANEL, design).copyWithCount(4);
        put(drill, 0, etched);
        drill.toggleRemote();
        station.items().setStackInSlot(0, plan(design)); // une commande d'un panneau
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(drill.status(), AssemblyStatus.AWAITING_ORDER, "avant la commande");
                    station.toggle(0);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertValueEqual(drill.status(), AssemblyStatus.OUTPUT_FULL, "sortie à vider d'abord");
                    helper.assertValueEqual(station.order(0).started(), 0, "rien de compté");
                    ItemStack old = etched.copy();
                    old.set(ModDataComponents.ORDER, UUID.randomUUID()); // la marque d'une commande disparue
                    put(drill, 0, old);
                    put(drill, exit, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> assertOutput(helper, drill, ModItems.DRILLED_PANEL, 1))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(output(drill).get(ModDataComponents.ORDER), station.order(0).id(),
                            "marque");
                    helper.assertValueEqual(station.order(0).started(), BOARDS, "cartes lancées");
                    helper.assertValueEqual(drill.items().getStackInSlot(0).getCount(), 3, "panneaux gardés");
                })
                .thenSucceed();
    }

    /** Deux commandes du même plan : chacune compte ses panneaux, et les deux vont au bout. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void twinOrdersBothEnd(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL, new BlockPos(1, 2, Z), 24);
        for (int x = 1; x <= 2; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, new BlockPos(0, 1, Z));
        put(drill, 0, marked(ModItems.ETCHED_PANEL, design).copyWithCount(8));
        drill.toggleRemote();
        station.items().setStackInSlot(0, plan(design)); // un panneau
        station.items().setStackInSlot(1, plan(design));
        station.addRequested(1, 2 * BOARDS); // trois panneaux
        station.toggle(0);
        station.toggle(1);
        int[] panels = new int[2];
        helper.startSequence()
                .thenWaitUntil(() -> {
                    ItemStack drilled = output(drill);
                    for (int slot = 0; slot < 2; slot++) {
                        if (station.order(slot).id().equals(drilled.get(ModDataComponents.ORDER))) {
                            panels[slot] += drilled.getCount();
                            put(drill, drill.kind().outputSlot(), ItemStack.EMPTY);
                        }
                    }
                    helper.assertValueEqual(panels[0] + panels[1], 4, "panneaux percés");
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(panels[0], 1, "première commande");
                    helper.assertValueEqual(panels[1], 3, "seconde commande");
                    helper.assertValueEqual(station.order(0).started(), BOARDS, "cartes de la première");
                    helper.assertValueEqual(station.order(1).started(), 3 * BOARDS, "cartes de la seconde");
                    helper.assertValueEqual(drill.items().getStackInSlot(0).getCount(), 4, "panneaux gardés");
                })
                .thenSucceed();
    }

    /** Ligne de gravure cassée en plein travail : ses panneaux redeviennent du cuivre, et la commande les attend. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void aBrokenEtchingLineCorrectsTheOrder(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.ETCHING_LINE);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, ENTRY.below().west());
        put(line, 0, ModItems.COPPER_CLAD_PANEL.toStack(3));
        line.toggleRemote();
        station.items().setStackInSlot(0, plan(BoardTestKit.inverter()));
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(station.order(0).started(), BOARDS, "cartes lancées"))
                .thenExecute(() -> helper.getLevel().destroyBlock(helper.absolutePos(ENTRY), true))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(station.order(0).started(), 0, "cartes à relancer");
                    helper.assertTrue(station.order(0).mayStart(), "commande toujours en cours");
                    AssemblyGameTests.discardDrops(helper, ENTRY);
                })
                .thenSucceed();
    }

    /**
     * Du cuivre à la carte finie, sous les ordres du poste : deux plans se suivent sans rien changer aux machines.
     * Une commande dont le plan est refusé ne retient pas les autres.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void aLineStartsFromCopper(GameTestHelper helper) {
        BoardDesign first = BoardTestKit.inverter();
        BoardDesign second = BoardTestKit.analog(TechnologyGameTests.vibrator()); // un relais, un buzzer
        AssemblyMachineBlockEntity etcher = place(helper, AssemblyKind.ETCHING_LINE, new BlockPos(1, 2, Z), 24);
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL, new BlockPos(4, 2, Z), 24);
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER, new BlockPos(6, 2, Z), 24);
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(7, 2, Z), 24);
        AssemblyMachineBlockEntity oven = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(9, 2, Z), 48);
        ChestBlockEntity out = IndustryTestKit.chest(helper, new BlockPos(12, 2, Z));
        for (int x = 1; x <= 11; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, new BlockPos(0, 1, Z));
        AssemblyGameTests.preheat(helper, oven);
        put(etcher, 0, ModItems.COPPER_CLAD_PANEL.toStack(16));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack(16));
        put(printer, 2, marked(ModItems.STENCIL, first));
        put(printer, 3, marked(ModItems.STENCIL, second));
        put(placer, 2, AssemblyGameTests.reel(ModItems.NMOS, 100));
        put(placer, 3, AssemblyGameTests.reel(ModItems.PMOS, 100));
        put(placer, 4, AssemblyGameTests.reel(ModItems.BUZZER, 100));
        for (AssemblyMachineBlockEntity machine : List.of(etcher, drill, printer, placer, oven)) {
            machine.toggleRemote();
        }
        station.items().setStackInSlot(0, plan(BoardTestKit.analog(
                BoardTestKit.schematic("VIDE", "EMPTY", new ArrayList<>()))));
        station.items().setStackInSlot(1, plan(first));
        station.items().setStackInSlot(2, plan(second));
        station.addRequested(0, 1);
        station.addRequested(1, 2 * BOARDS); // trois panneaux
        station.toggle(0);
        station.toggle(1);
        station.toggle(2);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(out.countItem(ModItems.ASSEMBLED_PANEL.get()), 4,
                        "panneaux ; gravure " + etcher.status() + ", perceuse " + drill.status() + ", sérigraphe "
                                + printer.status() + ", placeuse " + placer.status() + ", four " + oven.status()))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(etcher.items().getStackInSlot(0).getCount(), 12, "panneaux cuivrés");
                    helper.assertValueEqual(station.order(1).started(), 3 * BOARDS, "première commande");
                    helper.assertValueEqual(station.order(2).started(), BOARDS, "seconde commande");
                    helper.assertValueEqual(etcher.status(), AssemblyStatus.REFUSED, "le plan refusé se voit");
                })
                .thenSucceed();
    }

    /** Une carte de relais seuls traverse le début de la ligne sans pâte, sans composant et sans chaleur. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void aRelayBoardCrossesTheWholeLine(GameTestHelper helper) {
        BoardDesign design = AssemblyGameTests.relayOnly();
        AssemblyMachineBlockEntity etcher = place(helper, AssemblyKind.ETCHING_LINE, new BlockPos(1, 2, Z), 24);
        AssemblyMachineBlockEntity drill = place(helper, AssemblyKind.SPINDLE_DRILL, new BlockPos(4, 2, Z), 24);
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER, new BlockPos(6, 2, Z), 24);
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(7, 2, Z), 24);
        AssemblyMachineBlockEntity oven = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(9, 2, Z), 48);
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER, new BlockPos(12, 2, Z), 24);
        for (int x = 1; x <= 13; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, new BlockPos(0, 1, Z));
        put(etcher, 0, ModItems.COPPER_CLAD_PANEL.toStack(4));
        put(inserter, 2, ModItems.RELAY.toStack(64));
        for (AssemblyMachineBlockEntity machine : List.of(etcher, drill, printer, placer, oven, inserter)) {
            machine.toggleRemote();
        }
        station.items().setStackInSlot(0, plan(design));
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.INSERTED_PANEL, 1))
                .thenExecute(() -> {
                    helper.assertTrue(oven.temperatureC() < 25, "four chauffé pour rien : " + oven.temperatureC());
                    helper.assertValueEqual(etcher.items().getStackInSlot(0).getCount(), 3, "panneaux cuivrés");
                    helper.assertValueEqual(station.order(0).started(), BOARDS, "compté une seule fois");
                })
                .thenSucceed();
    }
}
