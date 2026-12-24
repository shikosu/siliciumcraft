package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.ENTRY;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.Z;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.place;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.plan;
import static eu.teovidal.siliciumcraft.gametest.AssemblyGameTests.put;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.SeriesRecipe;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Lignes de composants en série ({@code docs/14-INDUSTRIE.md}). */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SeriesGameTests {

    private static final int BASE = AssemblyKind.FIRST_SUPPLY_SLOT;
    private static final int MODEL = AssemblyKind.SECOND_SUPPLY_SLOT;
    private static final int MATERIAL = AssemblyKind.FIRST_MATERIAL_SLOT;

    private SeriesGameTests() {
    }

    private static ItemStack reel(AssemblyMachineBlockEntity line, int column) {
        return line.items().getStackInSlot(line.kind().outputSlot() + column);
    }

    private static void assertReel(GameTestHelper helper, AssemblyMachineBlockEntity line, int column, ItemLike part) {
        ReelContent content = reel(line, column).get(ModDataComponents.REEL);
        helper.assertTrue(content != null && content.isFull() && content.item() == part.asItem(),
                "bobine " + column + " : " + content + ", état " + line.status());
    }

    /** De quoi faire plusieurs bobines de résistances et de condensateurs. */
    private static AssemblyMachineBlockEntity passives(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.PASSIVES_LINE);
        put(line, 0, ModItems.EMPTY_REEL.toStack(8));
        put(line, BASE, new ItemStack(Items.CLAY_BALL, 64));
        put(line, MATERIAL, new ItemStack(Items.COAL, 16));
        put(line, MATERIAL + 1, new ItemStack(Items.COPPER_INGOT, 32));
        return line;
    }

    /** {@code RUN} = 1 et {@code SEL}, donnés par une carte posée au-dessus du câble électrique. */
    private static void run(GameTestHelper helper, int select) {
        BlockPos board = ENTRY.above().north();
        helper.setBlock(ENTRY.above(), ModBlocks.BUS_CABLE_8.get());
        BoardTestKit.place(helper, board, Direction.WEST,
                BoardTestKit.constant(1 << ControlPins.RUN | select << ControlPins.SELECT));
        BoardTestKit.powerFromEast(helper, board);
    }

    /** Un appui, une bobine ; le modèle reste, et les matières sont comptées juste, même après un rechargement. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 700)
    public static void onePressMakesOneReel(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.NO_MODEL, "sans modèle");
                    put(line, MODEL, ModItems.RESISTOR.toStack());
                    line.requestCycle();
                })
                .thenWaitUntil(() -> helper.assertTrue(line.progress(0) > 0.3, "en route"))
                .thenExecute(() -> GridTestKit.load(helper, line,
                        line.saveCustomOnly(helper.getLevel().registryAccess())))
                .thenWaitUntil(() -> assertReel(helper, line, 0, ModItems.RESISTOR))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(line.inside().isEmpty(), "un seul appui, une seule bobine");
                    helper.assertValueEqual(line.items().getStackInSlot(0).getCount(), 7, "bobines vides");
                    helper.assertValueEqual(line.items().getStackInSlot(BASE).getCount(), 60, "argile");
                    helper.assertValueEqual(line.items().getStackInSlot(MATERIAL).getCount(), 14, "charbon");
                    helper.assertValueEqual(line.items().getStackInSlot(MATERIAL + 1).getCount(), 30, "cuivre");
                    helper.assertValueEqual(line.items().getStackInSlot(MODEL).getCount(), 1, "modèle");
                    helper.assertValueEqual(line.status(), AssemblyStatus.STOCKED, "stock prêt");
                })
                .thenSucceed();
    }

    /** Flux tiré : une bobine de chaque modèle, puis plus rien ; en prendre une en relance une, de la même sorte. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2000)
    public static void takingAReelMakesAnother(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        put(line, MODEL, ModItems.RESISTOR.toStack());
        put(line, MODEL + 4, ModItems.CAPACITOR.toStack());
        line.toggleRemote();
        run(helper, 0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(line.status(), AssemblyStatus.STOCKED, "état"))
                .thenExecute(() -> {
                    assertReel(helper, line, 0, ModItems.RESISTOR);
                    assertReel(helper, line, 4, ModItems.CAPACITOR);
                    helper.assertValueEqual(line.items().getStackInSlot(0).getCount(), 6, "bobines vides");
                    put(line, line.kind().outputSlot() + 4, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> assertReel(helper, line, 4, ModItems.CAPACITOR))
                .thenIdle(40)
                .thenExecute(() -> helper.assertValueEqual(line.items().getStackInSlot(0).getCount(), 5, "une de plus"))
                .thenSucceed();
    }

    /** {@code SEL} = 5 : le cinquième modèle, et lui seul. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 700)
    public static void selectPicksTheModel(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        put(line, MODEL, ModItems.RESISTOR.toStack());
        put(line, MODEL + 4, ModItems.CAPACITOR.toStack());
        line.toggleRemote();
        run(helper, 5);
        helper.startSequence()
                .thenWaitUntil(() -> assertReel(helper, line, 4, ModItems.CAPACITOR))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(line.inside().isEmpty() && reel(line, 0).isEmpty(), "pas de résistance");
                    helper.assertValueEqual(line.status(), AssemblyStatus.STOCKED, "état");
                })
                .thenSucceed();
    }

    /** Une bobine d'un autre composant sous le modèle, ou une colonne vide choisie par {@code SEL} : on le dit. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void theLineTellsWhyItWaits(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        put(line, MODEL, ModItems.RESISTOR.toStack());
        put(line, line.kind().outputSlot(),
                ComponentReelItem.of(new ReelContent(ModItems.CAPACITOR.get(), ReelContent.CAPACITY)));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.OTHER_REEL, "bobine d'un autre modèle");
                    line.toggleRemote();
                    run(helper, 3);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(line.status(), AssemblyStatus.EMPTY_COLUMN, "SEL"))
                .thenSucceed();
    }

    /** Il manque une matière : elle le dit, ne prend rien, et sert les autres modèles en attendant. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 700)
    public static void aMissingMaterialStopsOnlyItsModel(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        put(line, MODEL, ModItems.BUZZER.toStack()); // il lui faut du quartz
        line.requestCycle();
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.MISSING_MATERIALS, "état");
                    helper.assertValueEqual(line.items().getStackInSlot(BASE).getCount(), 64, "argile");
                    put(line, MODEL + 1, ModItems.CAPACITOR.toStack());
                    line.requestCycle();
                })
                .thenWaitUntil(() -> assertReel(helper, line, 1, ModItems.CAPACITOR))
                .thenExecute(() -> helper.assertTrue(reel(line, 0).isEmpty(), "rien sans quartz"))
                .thenSucceed();
    }

    /** Une tranche vierge suffit ; une tranche entamée n'est pas une matière. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 900)
    public static void aWaferMakesTransistors(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.DISCRETES_LINE);
        ItemStack started = ModItems.WAFER.toStack();
        started.set(ModDataComponents.WAFER, new WaferState(Optional.of(
                new MaskSet(new DesignRef("puce", "0"), Lithography.values()[0])), 1, false, 0));
        helper.assertTrue(!line.items().isItemValid(BASE, started), "tranche entamée refusée");
        put(line, 0, ModItems.EMPTY_REEL.toStack());
        put(line, BASE, ModItems.WAFER.toStack(2));
        put(line, MODEL, ModItems.NMOS.toStack());
        List<ItemStack> materials = List.of(new ItemStack(Items.BONE_MEAL, 4), new ItemStack(Items.CLAY_BALL, 2),
                new ItemStack(Items.GLASS_PANE, 2), new ItemStack(Items.COPPER_INGOT, 4),
                new ItemStack(Items.DRIED_KELP, 4));
        for (int i = 0; i < materials.size(); i++) {
            helper.assertTrue(line.items().isItemValid(MATERIAL + i, materials.get(i)), "matière " + materials.get(i));
            put(line, MATERIAL + i, materials.get(i));
        }
        line.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> assertReel(helper, line, 0, ModItems.NMOS))
                .thenExecute(() -> {
                    helper.assertValueEqual(line.items().getStackInSlot(BASE).getCount(), 1, "tranches");
                    for (int i = 0; i < materials.size(); i++) {
                        helper.assertTrue(line.items().getStackInSlot(MATERIAL + i).isEmpty(), "matière en trop");
                    }
                })
                .thenSucceed();
    }

    /** Entonnoirs et bras : pas de modèle, une matière par emplacement, et seules les bobines finies sortent. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void automationKeepsTheModels(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.PASSIVES_LINE);
        IItemHandler ports = line.automation();
        helper.assertValueEqual(ItemHandlerHelper.insertItemStacked(ports, ModItems.RESISTOR.toStack(4), false)
                .getCount(), 4, "résistances refusées");
        helper.assertValueEqual(ItemHandlerHelper.insertItemStacked(ports, new ItemStack(Items.COAL, 64), false)
                .getCount(), 0, "charbon");
        helper.assertValueEqual(ItemHandlerHelper.insertItemStacked(ports, new ItemStack(Items.COAL, 64), false)
                .getCount(), 64, "un seul emplacement de charbon");
        helper.assertValueEqual(ItemHandlerHelper.insertItemStacked(ports, new ItemStack(Items.CLAY_BALL, 64), false)
                .getCount(), 0, "argile");
        helper.assertTrue(!line.items().getStackInSlot(BASE).isEmpty(), "l'argile a sa place");
        put(line, MODEL, ModItems.RESISTOR.toStack());
        helper.assertTrue(!line.items().isItemValid(MODEL + 1, ModItems.RESISTOR.toStack()), "modèle en double");
        helper.assertValueEqual(line.items().insertItem(MODEL + 1, ModItems.CAPACITOR.toStack(5), false).getCount(), 4,
                "un seul exemplaire par modèle");
        for (int slot = 0; slot < line.kind().outputSlot(); slot++) {
            helper.assertTrue(ports.extractItem(slot, 1, true).isEmpty(), "l'emplacement " + slot + " ne sort pas");
        }
        put(line, line.kind().outputSlot() + 8, AssemblyGameTests.reel(ModItems.RESISTOR, 256));
        helper.assertValueEqual(ports.extractItem(line.kind().outputSlot() + 8, 1, true).getCount(), 1, "bobine finie");
        helper.succeed();
    }

    /** Cassée en plein travail, elle rend la bobine vide et les matières, pas la bobine pleine. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aBrokenLineGivesTheMaterialsBack(GameTestHelper helper) {
        AssemblyMachineBlockEntity line = passives(helper);
        put(line, MODEL, ModItems.RESISTOR.toStack());
        // Du charbon de bois : c'est lui qui doit revenir, pas du charbon.
        put(line, MATERIAL, new ItemStack(Items.CHARCOAL, 16));
        line.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(line.progress(0) > 0.1, "en route"))
                .thenExecute(() -> GridTestKit.load(helper, line,
                        line.saveCustomOnly(helper.getLevel().registryAccess())))
                .thenExecute(() -> helper.getLevel().destroyBlock(helper.absolutePos(ENTRY), true))
                .thenIdle(2)
                .thenExecute(() -> {
                    assertDropped(helper, ModItems.EMPTY_REEL, 8);
                    assertDropped(helper, Items.CLAY_BALL, 64);
                    assertDropped(helper, Items.CHARCOAL, 16);
                    assertDropped(helper, Items.COPPER_INGOT, 32);
                    assertDropped(helper, ModItems.RESISTOR, 1);
                    assertDropped(helper, ModItems.COMPONENT_REEL, 0);
                    AssemblyGameTests.discardDrops(helper, ENTRY);
                })
                .thenSucceed();
    }

    private static void assertDropped(GameTestHelper helper, ItemLike item, int count) {
        helper.assertValueEqual(AssemblyGameTests.dropped(helper, ENTRY, item.asItem()), count, "rendu : " + item);
    }

    /**
     * Du silicium à la carte garnie : sous les ordres du poste, la ligne ne fait que les transistors du plan, un bras
     * porte les bobines à la placeuse, et la commande s'arrête quand la ligne de cartes est vide.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 3200)
    public static void theStationOrdersTheReelsItNeeds(GameTestHelper helper) {
        BlockPos linePos = new BlockPos(1, 2, Z);
        BlockPos armPos = new BlockPos(4, 2, Z);
        BlockPos placerPos = new BlockPos(6, 2, Z);
        AssemblyMachineBlockEntity line = place(helper, AssemblyKind.DISCRETES_LINE, linePos, 48);
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, placerPos, 24);
        helper.setBlock(armPos, GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), AssemblyGameTests.FRONT));
        AssemblyGameTests.power(helper, armPos.north(), 24);
        for (int x = 1; x <= 7; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = AssemblyGameTests.station(helper, new BlockPos(0, 1, Z));
        RoboticArmBlockEntity arm = helper.getBlockEntity(armPos);
        arm.teach(helper.absolutePos(linePos.east(2)), helper.absolutePos(placerPos));
        arm.toggleRemote();
        put(line, 0, ModItems.EMPTY_REEL.toStack(16));
        put(line, BASE, ModItems.WAFER.toStack(16));
        put(line, MODEL, ModItems.LED.toStack()); // pas dans ce plan
        put(line, MODEL + 1, ModItems.NMOS.toStack());
        put(line, MODEL + 2, ModItems.PMOS.toStack());
        put(line, MATERIAL, new ItemStack(Items.BONE_MEAL, 64));
        put(line, MATERIAL + 1, new ItemStack(Items.CLAY_BALL, 64));
        put(line, MATERIAL + 2, new ItemStack(Items.GLASS_PANE, 64));
        put(line, MATERIAL + 3, new ItemStack(Items.COPPER_INGOT, 64));
        put(line, MATERIAL + 4, new ItemStack(Items.DRIED_KELP, 64));
        put(line, MATERIAL + 5, new ItemStack(Items.GLOWSTONE_DUST, 64));
        put(placer, 0, AssemblyGameTests.marked(ModItems.PASTED_PANEL, BoardTestKit.inverter()));
        line.toggleRemote();
        placer.toggleRemote();
        station.items().setStackInSlot(0, plan(BoardTestKit.inverter()));
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(line.status(), AssemblyStatus.AWAITING_ORDER, "avant la commande");
                    station.toggle(0);
                })
                .thenWaitUntil(() -> helper.assertTrue(placer.items().getStackInSlot(placer.kind().outputSlot())
                        .is(ModItems.POPULATED_PANEL.get()), "placeuse " + placer.status() + ", ligne "
                        + line.status() + ", bras " + arm.status()))
                .thenExecute(() -> {
                    helper.assertTrue(reel(line, 0).isEmpty(), "aucune DEL : le plan n'en a pas");
                    helper.assertTrue(station.order(0).active(), "commande en cours");
                    helper.assertTrue(!line.isHoldingWork(), "ses bobines ne retiennent pas la commande");
                })
                .thenSucceed();
    }

    /** Aucun composant oublié : tout ce que pose la placeuse sort d'une ligne, sauf les circuits intégrés. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everySurfacePartHasItsLine(GameTestHelper helper) {
        Set<Item> made = SeriesRecipe.all().stream().map(SeriesRecipe::product).collect(Collectors.toSet());
        Set<Item> integrated = Set.of(ModItems.REGULATOR.get(), ModItems.OP_AMP.get(),
                ModItems.OP_AMP_AUDIO.get(), ModItems.OTA.get());
        ModItems.components().stream().filter(item -> !Mounting.isThroughHole(item.getId().getPath()))
                .filter(item -> !integrated.contains(item.get()))
                .forEach(item -> helper.assertTrue(made.contains(item.get()), "sans ligne : " + item.getId()));
        for (SeriesRecipe recipe : SeriesRecipe.all()) {
            helper.assertTrue(recipe.materials().size() <= SeriesRecipe.COLUMNS, "trop de matières");
            for (SeriesRecipe.Material material : recipe.materials()) {
                ItemStack shown = material.choices().get().getFirst();
                helper.assertTrue(material.test().test(shown) && shown.getCount() == material.count()
                        && SeriesRecipe.isMaterial(recipe.line(), shown), "matière affichée : " + shown);
            }
        }
        helper.succeed();
    }
}
