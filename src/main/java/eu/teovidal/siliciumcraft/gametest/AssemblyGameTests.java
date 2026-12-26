package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.ArmStatus;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.menu.AssemblyMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Ligne de montage : panneaux, sérigraphe, placeuse, four, dépaneleuse et poste de supervision. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class AssemblyGameTests {

    /** Façade au sud : les panneaux vont vers l'est, et la prise de courant est au nord. */
    static final Direction FRONT = Direction.SOUTH;
    static final int Z = 4;
    static final BlockPos ENTRY = new BlockPos(5, 2, Z);
    /** Cartes d'un panneau pour un petit plan. */
    static final int BOARDS = 8;
    /** Hauteur que le jeu garantit à une fenêtre, à la plus grande échelle d'interface, en pixels. */
    private static final int SCREEN_HEIGHT = 240;
    /** Four prêt à l'emploi : le chauffer prendrait une minute à chaque test. */
    private static final double HOT_C = 245;

    private AssemblyGameTests() {
    }

    // ---- Outils ----------------------------------------------------------------------------------

    /** Pose une machine, avec un câble dans sa prise et une source toujours pleine au bout. */
    static AssemblyMachineBlockEntity place(GameTestHelper helper, AssemblyKind kind, BlockPos entry, int volts) {
        for (int part = 0; part < kind.cells(); part++) {
            helper.setBlock(entry.east(part), GridTestKit.machine(ModBlocks.assemblyOf(kind), FRONT)
                    .setValue(AssemblyMachineBlock.PART, part));
        }
        power(helper, entry.north(), volts);
        return helper.getBlockEntity(entry);
    }

    static AssemblyMachineBlockEntity place(GameTestHelper helper, AssemblyKind kind) {
        return place(helper, kind, ENTRY, (int) kind.nominalV());
    }

    static void power(GameTestHelper helper, BlockPos cable, int volts) {
        power(helper, cable, FRONT, volts);
    }

    /** @param toward sens du courant : la source est de l'autre côté du câble */
    static void power(GameTestHelper helper, BlockPos cable, Direction toward, int volts) {
        BlockPos source = cable.relative(toward.getOpposite());
        helper.setBlock(cable, ModBlocks.COPPER_CABLE.get());
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), toward));
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", volts);
        GridTestKit.load(helper, helper.getBlockEntity(source), tag);
        helper.onEachTick(() -> {
            if (helper.getBlockState(source).is(ModBlocks.FE_TO_GRID_CONVERTER.get())) {
                GridTestKit.fill(GridTestKit.energy(helper, source));
            }
        });
    }

    static void preheat(GameTestHelper helper, AssemblyMachineBlockEntity oven) {
        CompoundTag tag = oven.saveCustomOnly(helper.getLevel().registryAccess());
        tag.putDouble("temperature_c", HOT_C);
        GridTestKit.load(helper, oven, tag);
    }

    static ItemStack plan(BoardDesign design) {
        ItemStack plan = design instanceof BoardDesign.Logic ? ModItems.LOGIC_PLAN.toStack()
                : ModItems.SCHEMATIC_PLAN.toStack();
        BoardStacks.write(plan, design);
        return plan;
    }

    /** Panneau ou pochoir de ce plan. */
    static ItemStack marked(ItemLike item, BoardDesign design) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.DESIGN_REF, new DesignRef(design.name(), design.fingerprint()));
        if (!stack.is(ModItems.STENCIL.get())) {
            stack.set(ModDataComponents.BOARDS, BOARDS);
        }
        return stack;
    }

    static ItemStack reel(ItemLike item, int count) {
        return ComponentReelItem.of(new ReelContent(item.asItem(), count));
    }

    static void put(AssemblyMachineBlockEntity machine, int slot, ItemStack stack) {
        machine.items().setStackInSlot(slot, stack);
    }

    static ItemStack output(AssemblyMachineBlockEntity machine) {
        return machine.items().getStackInSlot(machine.kind().outputSlot());
    }

    static void assertOutput(GameTestHelper helper, AssemblyMachineBlockEntity machine, ItemLike item, int count) {
        helper.assertTrue(output(machine).is(item.asItem()) && output(machine).getCount() == count,
                "sortie attendue " + count + " " + item.asItem() + ", trouvé " + output(machine) + ", état "
                        + machine.status());
    }

    private static IItemHandler inventory(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
    }

    static int dropped(GameTestHelper helper, BlockPos around, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(around)).inflate(4))
                .stream().filter(drop -> drop.getItem().is(item)).mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    static void discardDrops(GameTestHelper helper, BlockPos around) {
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(around)).inflate(4))
                .forEach(ItemEntity::discard);
    }

    // ---- Atelier ---------------------------------------------------------------------------------

    /** Un panneau suit le même chemin qu'une plaque, et le plan décide du nombre de cartes. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void theWorkshopMakesPanels(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        MachineBlockEntity[] machine = {MachineGameTests.place(helper, ModBlocks.LAMINATING_PRESS.get(), 24)};
        MachineGameTests.put(machine[0], 0, ModItems.LAMINATE_PANEL.toStack());
        MachineGameTests.put(machine[0], 1, new ItemStack(Items.COPPER_INGOT, 2));
        helper.startSequence()
                .thenWaitUntil(() ->
                        MachineGameTests.assertOutput(helper, machine[0], ModItems.COPPER_CLAD_PANEL.get()))
                .thenExecute(() -> {
                    helper.assertTrue(machine[0].items().getStackInSlot(1).isEmpty(), "deux lingots par panneau");
                    machine[0] = MachineGameTests.swap(helper, ModBlocks.ETCHING_STATION.get());
                    MachineGameTests.put(machine[0], 0, ModItems.COPPER_CLAD_PANEL.toStack());
                    MachineGameTests.put(machine[0], 1, plan(design));
                })
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, machine[0], ModItems.ETCHED_PANEL.get()))
                .thenExecute(() -> {
                    ItemStack etched = MachineGameTests.output(machine[0]).copy();
                    helper.assertTrue(ItemStack.isSameItemSameComponents(etched, marked(ModItems.ETCHED_PANEL, design)),
                            "panneau gravé : " + etched.getComponentsPatch());
                    machine[0] = MachineGameTests.swap(helper, ModBlocks.CNC_DRILL.get());
                    MachineGameTests.put(machine[0], 0, etched);
                })
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, machine[0], ModItems.DRILLED_PANEL.get()))
                .thenExecute(() -> helper.assertTrue(ItemStack.isSameItemSameComponents(
                        MachineGameTests.output(machine[0]), marked(ModItems.DRILLED_PANEL, design)), "panneau percé"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void anIronIngotBecomesAStencil(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        MachineBlockEntity machine = MachineGameTests.place(helper, ModBlocks.ETCHING_STATION.get(), 24);
        MachineGameTests.put(machine, 0, new ItemStack(Items.IRON_INGOT));
        MachineGameTests.put(machine, 1, plan(design));
        helper.succeedWhen(() -> helper.assertTrue(ItemStack.isSameItemSameComponents(
                MachineGameTests.output(machine), marked(ModItems.STENCIL, design)), "pochoir"));
    }

    /** Elle remplit la bobine sous les yeux du joueur, et une bobine entamée se finit plus tard. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void theWinderFillsReels(GameTestHelper helper) {
        MachineBlockEntity machine = MachineGameTests.place(helper, ModBlocks.REEL_WINDER.get(), 24);
        int current = MachineKind.REEL_WINDER.outputSlot();
        MachineGameTests.put(machine, 0, ModItems.EMPTY_REEL.toStack());
        MachineGameTests.put(machine, 1, ModItems.RESISTOR.toStack(20));
        MachineGameTests.put(machine, 2, ModItems.CAPACITOR.toStack(20)); // jamais mélangés
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ItemStack.matches(machine.items().getStackInSlot(current),
                        reel(ModItems.RESISTOR, 20)), "vingt résistances"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.items().getStackInSlot(2).getCount(), 20, "condensateurs");
                    helper.assertTrue(machine.items().getStackInSlot(0).isEmpty(), "bobine vide prise");
                    MachineGameTests.put(machine, current, ItemStack.EMPTY);
                    MachineGameTests.put(machine, 0, reel(ModItems.RESISTOR, 250));
                    MachineGameTests.put(machine, 1, ModItems.RESISTOR.toStack(20));
                })
                .thenWaitUntil(() -> helper.assertTrue(ItemStack.matches(
                        machine.items().getStackInSlot(current + 1), reel(ModItems.RESISTOR, 256)), "bobine pleine"))
                .thenExecute(() -> helper.assertValueEqual(machine.items().getStackInSlot(1).getCount(), 14, "reste"))
                .thenSucceed();
    }

    // ---- Machines --------------------------------------------------------------------------------

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void thePrinterNeedsTheRightStencil(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER);
        put(printer, 0, marked(ModItems.DRILLED_PANEL, design).copyWithCount(2));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack(3));
        put(printer, 2, marked(ModItems.STENCIL, BoardTestKit.flipFlop()));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(printer.status(), AssemblyStatus.NO_STENCIL, "état");
                    put(printer, 3, marked(ModItems.STENCIL, design));
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(printer.status(), AssemblyStatus.READY, "rien ne démarre seul");
                    printer.requestCycle();
                })
                .thenWaitUntil(() -> assertOutput(helper, printer, ModItems.PASTED_PANEL, 1))
                .thenIdle(80)
                .thenExecute(() -> {
                    assertOutput(helper, printer, ModItems.PASTED_PANEL, 1);
                    helper.assertValueEqual(printer.items().getStackInSlot(1).getCount(), 2, "un pot par panneau");
                    helper.assertTrue(ItemStack.isSameItemSameComponents(output(printer),
                            marked(ModItems.PASTED_PANEL, design)), "plan gardé");
                })
                .thenSucceed();
    }

    /** Huit inverseurs : huit NMOS et huit PMOS. À court, elle attend ; retirer le plan ne change rien. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void thePlacerWaitsForParts(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        put(placer, 0, marked(ModItems.PASTED_PANEL, design));
        put(placer, 1, plan(design));
        put(placer, 2, reel(ModItems.NMOS, 100));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(placer.status(), AssemblyStatus.MISSING_PARTS, "état");
                    helper.assertValueEqual(placer.requiredComponents().get("pmos"), BOARDS, "besoin");
                    put(placer, 3, reel(ModItems.PMOS, 3));
                })
                .thenIdle(10)
                .thenExecute(placer::requestCycle)
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertValueEqual(placer.status(), AssemblyStatus.MISSING_PARTS, "état");
                    helper.assertValueEqual(placer.ownedComponents("pmos"), 3, "posés");
                    helper.assertTrue(placer.items().getStackInSlot(3).isEmpty(), "chargeur libéré");
                    helper.assertTrue(placer.items().getStackInSlot(placer.kind().wasteSlot())
                            .is(ModItems.EMPTY_REEL.get()), "bobine vide");
                    put(placer, 1, ItemStack.EMPTY);
                    CompoundTag saved = placer.saveCustomOnly(helper.getLevel().registryAccess());
                    GridTestKit.load(helper, placer, saved); // comme après un redémarrage
                    put(placer, 5, reel(ModItems.PMOS, 6));
                })
                .thenWaitUntil(() -> assertOutput(helper, placer, ModItems.POPULATED_PANEL, 1))
                .thenExecute(() -> {
                    helper.assertValueEqual(placer.items().getStackInSlot(2).get(ModDataComponents.REEL).count(), 92,
                            "NMOS restants");
                    helper.assertValueEqual(placer.items().getStackInSlot(5).get(ModDataComponents.REEL).count(), 1,
                            "PMOS restants");
                    helper.assertValueEqual(BoardStacks.read(output(placer)).orElseThrow().fingerprint(),
                            design.fingerprint(), "le panneau porte son plan");
                })
                .thenSucceed();
    }

    /** À la souris comme par un bras, un chargeur ne tient qu'une bobine : empilées, elles se videraient ensemble. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aFeederHoldsOneReel(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        AbstractContainerMenu menu = placer.createMenu(1, player.getInventory(), player);
        Slot inventory = menu.slots.get(placer.kind().slotCount());
        inventory.set(reel(ModItems.NMOS, 256).copyWithCount(16));
        menu.quickMoveStack(player, inventory.index);
        int loaded = 0;
        for (int slot = 0; slot < placer.items().getSlots(); slot++) {
            helper.assertTrue(placer.items().getStackInSlot(slot).getCount() <= 1, "bobines empilées en " + slot);
            loaded += placer.items().getStackInSlot(slot).getCount();
        }
        helper.assertValueEqual(loaded + inventory.getItem().getCount(), 16, "bobines");
        menu.setCarried(reel(ModItems.PMOS, 256).copyWithCount(16));
        put(placer, 2, ItemStack.EMPTY);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        helper.assertValueEqual(placer.items().getStackInSlot(2).getCount(), 1, "bobine posée à la main");
        helper.assertValueEqual(menu.getCarried().getCount(), 15, "bobines gardées en main");
        helper.succeed();
    }

    /** Seize bobines dans un coffre : le bras en charge deux, puis reste libre pour les autres composants. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void theArmLoadsReelsOneByOne(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        put(placer, 1, plan(BoardTestKit.inverter()));
        BlockPos armPos = ENTRY.south(2);
        BlockPos chest = armPos.west(2);
        ChestBlockEntity from = IndustryTestKit.chest(helper, chest, reel(ModItems.NMOS, 256).copyWithCount(16),
                reel(ModItems.PMOS, 256).copyWithCount(16));
        helper.setBlock(armPos, GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), Direction.NORTH));
        // La prise du bras est au sud : son câble rejoint une source posée plus loin.
        helper.setBlock(armPos.south(), ModBlocks.COPPER_CABLE.get());
        helper.setBlock(armPos.south().east(), ModBlocks.COPPER_CABLE.get());
        power(helper, armPos.south().east(2), 24);
        RoboticArmBlockEntity arm = helper.getBlockEntity(armPos);
        helper.assertTrue(arm.teach(helper.absolutePos(chest), helper.absolutePos(ENTRY)), "mouvement");
        helper.onEachTick(() -> {
            if (arm.status() == ArmStatus.READY) {
                arm.requestCycle();
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(from.countItem(ModItems.COMPONENT_REEL.get()), 28,
                        "bobines au coffre"))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(from.countItem(ModItems.COMPONENT_REEL.get()), 28, "bobines au coffre");
                    helper.assertValueEqual(placer.ownedComponents("nmos"), 512, "NMOS");
                    helper.assertValueEqual(placer.ownedComponents("pmos"), 512, "PMOS");
                    helper.assertValueEqual(arm.status(), ArmStatus.WAITING, "bras");
                })
                .thenSucceed();
    }

    /** Machine cassée en plein travail : le panneau et la pâte reviennent. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aBrokenPrinterGivesThePasteBack(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER);
        put(printer, 0, marked(ModItems.DRILLED_PANEL, design));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack());
        put(printer, 2, marked(ModItems.STENCIL, design));
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(printer::requestCycle)
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(!printer.inside().isEmpty(), "pas en marche : " + printer.status());
                    helper.setBlock(ENTRY, Blocks.AIR);
                    for (ItemLike item : List.of(ModItems.DRILLED_PANEL, ModItems.SOLDER_PASTE, ModItems.STENCIL)) {
                        helper.assertValueEqual(dropped(helper, ENTRY, item.asItem()), 1, "tombés : " + item.asItem());
                    }
                    discardDrops(helper, ENTRY);
                })
                .thenSucceed();
    }

    // ---- Composants traversants ------------------------------------------------------------------

    /** Un relais et un buzzer : une pièce traversante, une pièce de surface. */
    private static BoardDesign mixed() {
        return BoardTestKit.analog(TechnologyGameTests.vibrator());
    }

    /** Un relais seul : rien à monter en surface. */
    static BoardDesign relayOnly() {
        return BoardTestKit.analog(BoardTestKit.schematic("RELAIS", "RELAY", BoardTestKit.wired(new ArrayList<>(),
                "relay", "K1", Map.of(), "B", "0", "VCC", "B", "-")));
    }

    /** Panneau garni : il porte son plan entier, comme à la sortie de la placeuse. */
    private static ItemStack carrying(ItemLike item, BoardDesign design) {
        ItemStack stack = marked(item, design);
        BoardStacks.write(stack, design);
        return stack;
    }

    /** La placeuse ne pose que sa part ; le panneau, soudé en surface, doit passer par l'inséreuse et la vague. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void thePlacerLeavesThroughHoleParts(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(3, 2, Z), 24);
        AssemblyMachineBlockEntity depaneler = place(helper, AssemblyKind.DEPANELER, new BlockPos(9, 2, Z), 24);
        put(placer, 0, marked(ModItems.PASTED_PANEL, mixed()));
        put(placer, 1, plan(mixed()));
        put(placer, 2, reel(ModItems.BUZZER, 10));
        put(depaneler, 0, carrying(ModItems.ASSEMBLED_PANEL, mixed()));
        helper.assertValueEqual(placer.requiredComponents(), Map.of("buzzer", BOARDS), "part de la placeuse");
        helper.assertTrue(!AssemblyKind.PICK_AND_PLACE.accepts(2, ModItems.RELAY.toStack()), "relais refusé");
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(depaneler.status(), AssemblyStatus.THROUGH_HOLE, "dépaneleuse");
                    placer.requestCycle();
                })
                .thenWaitUntil(() -> assertOutput(helper, placer, ModItems.POPULATED_PANEL, 1))
                .thenSucceed();
    }

    /** Elle lit le plan sur le panneau, prend ses pièces en vrac, et attend celles qui manquent. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void theInserterTakesLooseParts(GameTestHelper helper) {
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER);
        put(inserter, 0, carrying(ModItems.ASSEMBLED_PANEL, mixed()));
        put(inserter, 3, ModItems.RELAY.toStack(5));
        inserter.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(inserter.status(), AssemblyStatus.MISSING_PARTS, "état"))
                .thenExecute(() -> {
                    helper.assertValueEqual(inserter.requiredComponents(), Map.of("relay", BOARDS), "besoins");
                    helper.assertValueEqual(inserter.ownedComponents("relay"), 5, "relais posés");
                    GridTestKit.load(helper, inserter,
                            inserter.saveCustomOnly(helper.getLevel().registryAccess())); // en plein travail
                    put(inserter, 5, ModItems.RELAY.toStack(5));
                })
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.INSERTED_PANEL, 1))
                .thenExecute(() -> {
                    helper.assertValueEqual(inserter.items().getStackInSlot(5).getCount(), 2, "relais restants");
                    helper.assertTrue(BoardStacks.read(output(inserter)).isPresent(), "plan du panneau");
                })
                .thenSucceed();
    }

    /** Une carte de relais seuls saute la pâte et le four ; les autres panneaux percés sont refusés. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void aRelayBoardSkipsTheOven(GameTestHelper helper) {
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER);
        put(inserter, 0, marked(ModItems.DRILLED_PANEL, mixed()));
        put(inserter, 1, plan(mixed()));
        put(inserter, 2, ModItems.RELAY.toStack(BOARDS));
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(inserter.status(), AssemblyStatus.SURFACE_PARTS, "état");
                    put(inserter, 0, marked(ModItems.DRILLED_PANEL, relayOnly()));
                    put(inserter, 1, plan(relayOnly()));
                    inserter.requestCycle();
                })
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.INSERTED_PANEL, 1))
                .thenExecute(() -> helper.assertTrue(BoardStacks.read(output(inserter)).isPresent(), "plan écrit"))
                .thenSucceed();
    }

    /** Une petite puce va à la placeuse en QFP, ou à l'inséreuse en DIP, selon le réglage de la placeuse. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void smallChipsGoWhereThePlacerSays(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(2, 2, Z), 24);
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER, new BlockPos(8, 2, Z), 24);
        BoardDesign board = BoardTestKit.chipBoard(SiliconGameTests.NOT, Lithography.T1);
        ItemStack dip = SiliconGameTests.chip(10_000, Lithography.T1).copyWithCount(2 * BOARDS);
        SiliconChip chip = dip.get(ModDataComponents.SILICON_CHIP);
        ItemStack qfp = dip.copy();
        qfp.set(ModDataComponents.SILICON_CHIP,
                new SiliconChip(chip.key(), chip.transistors(), chip.pins(), ChipPackage.QFP));
        helper.assertTrue(AssemblyKind.INSERTER.accepts(2, dip) && !AssemblyKind.INSERTER.accepts(2, qfp)
                && AssemblyKind.PICK_AND_PLACE.accepts(2, qfp) && !AssemblyKind.PICK_AND_PLACE.accepts(2, dip),
                "boîtiers acceptés");
        put(placer, 0, marked(ModItems.PASTED_PANEL, board));
        put(placer, 1, plan(board));
        put(inserter, 2, dip);
        helper.assertValueEqual(placer.requiredChips().size(), 1, "en QFP");
        placer.toggleSmallChips();
        helper.assertValueEqual(placer.requiredChips().size(), 0, "en DIP");
        assertTakes(helper, placer, qfp, false);
        placer.toggleSmallChips();
        assertTakes(helper, placer, qfp, true);
        placer.toggleSmallChips();
        placer.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, placer, ModItems.POPULATED_PANEL, 1))
                .thenExecute(() -> {
                    put(inserter, 0, output(placer).transmuteCopy(ModItems.ASSEMBLED_PANEL, 1));
                    placer.toggleSmallChips(); // ne change rien aux panneaux déjà faits
                    inserter.requestCycle();
                })
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.INSERTED_PANEL, 1))
                .thenExecute(() -> {
                    helper.assertValueEqual(inserter.items().getStackInSlot(2).getCount(), BOARDS, "puces restantes");
                    put(inserter, inserter.kind().outputSlot(), ItemStack.EMPTY);
                    put(inserter, 0, carrying(ModItems.ASSEMBLED_PANEL, board)); // ses puces sont déjà en QFP
                    inserter.requestCycle();
                })
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.ASSEMBLED_PANEL, 1))
                .thenExecute(() -> helper.assertValueEqual(inserter.items().getStackInSlot(2).getCount(), BOARDS,
                        "puces montées deux fois"))
                .thenSucceed();
    }

    /** Le bras recharge le panneau en cours dans son boîtier, même si le réglage a changé depuis. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void theCurrentPanelKeepsItsChipPackage(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        BoardDesign board = BoardTestKit.chipBoard(SiliconGameTests.NOT, Lithography.T1);
        ItemStack qfp = SiliconGameTests.chip(10_000, Lithography.T1).copyWithCount(1);
        SiliconChip chip = qfp.get(ModDataComponents.SILICON_CHIP);
        qfp.set(ModDataComponents.SILICON_CHIP,
                new SiliconChip(chip.key(), chip.transistors(), chip.pins(), ChipPackage.QFP));
        put(placer, 0, marked(ModItems.PASTED_PANEL, board));
        put(placer, 1, plan(board));
        put(placer, 2, qfp);
        placer.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(placer.ownedChips(chip.key())
                        - placer.items().getStackInSlot(2).getCount(), 1, "puce posée"))
                .thenExecute(() -> {
                    placer.toggleSmallChips();
                    assertTakes(helper, placer, qfp, true);
                })
                .thenSucceed();
    }

    private static void assertTakes(GameTestHelper helper, AssemblyMachineBlockEntity machine, ItemStack stack,
                                    boolean expected) {
        boolean taken = ItemHandlerHelper.insertItem(machine.automation(), stack.copy(), true).isEmpty();
        helper.assertValueEqual(taken, expected, "prise automatique");
    }

    /** Un panneau à souder d'une commande arrêtée ne bouche pas la ligne : le bain chauffe pour lui. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void theWaveHeatsForAForgottenPanel(GameTestHelper helper) {
        AssemblyMachineBlockEntity wave = place(helper, AssemblyKind.WAVE_SOLDERER);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = station(helper, ENTRY.below().west());
        wave.toggleRemote();
        station.items().setStackInSlot(0, plan(BoardTestKit.inverter()));
        station.toggle(0);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(wave.temperatureC() < 25, "chauffe pour rien : " + wave.temperatureC());
                    put(wave, 0, carrying(ModItems.INSERTED_PANEL, mixed()));
                    put(wave, 1, ModItems.SOLDER_BAR.toStack());
                })
                .thenWaitUntil(() -> helper.assertTrue(wave.temperatureC() > 30, "reste froide"))
                .thenExecute(() -> helper.assertValueEqual(wave.status(), AssemblyStatus.HEATING, "état"))
                .thenSucceed();
    }

    /** Une barre par panneau à souder ; sans soudure, il attend ; sans pattes, il passe même à froid. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 900)
    public static void theWaveUsesOneBarPerPanel(GameTestHelper helper) {
        AssemblyMachineBlockEntity cold = place(helper, AssemblyKind.WAVE_SOLDERER, new BlockPos(2, 2, Z), 48);
        AssemblyMachineBlockEntity hot = place(helper, AssemblyKind.WAVE_SOLDERER, new BlockPos(9, 2, Z), 48);
        put(cold, 0, carrying(ModItems.ASSEMBLED_PANEL, BoardTestKit.inverter()));
        put(cold, 1, ModItems.SOLDER_BAR.toStack());
        put(hot, 0, carrying(ModItems.INSERTED_PANEL, mixed()).copyWithCount(3));
        put(hot, 1, ModItems.SOLDER_BAR.toStack(2));
        preheat(helper, hot);
        cold.requestCycle();
        hot.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, hot, ModItems.WAVE_SOLDERED_PANEL, 2))
                .thenExecute(() -> {
                    helper.assertValueEqual(hot.status(), AssemblyStatus.NO_SOLDER, "état");
                    helper.assertValueEqual(hot.items().getStackInSlot(0).getCount(), 1, "panneau en attente");
                    helper.assertValueEqual(cold.items().getStackInSlot(1).getCount(), 1, "barre gâchée");
                    assertOutput(helper, cold, ModItems.ASSEMBLED_PANEL, 1);
                })
                .thenSucceed();
    }

    /** Cassée en plein travail, la machine à vague rend le panneau et la barre qu'il avait prise. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aBrokenWaveGivesTheBarBack(GameTestHelper helper) {
        AssemblyMachineBlockEntity wave = place(helper, AssemblyKind.WAVE_SOLDERER);
        put(wave, 0, carrying(ModItems.INSERTED_PANEL, mixed()));
        put(wave, 1, ModItems.SOLDER_BAR.toStack(3));
        preheat(helper, wave);
        wave.requestCycle();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(wave.panels(0).size(), 1, "panneau dans le bain"))
                .thenExecute(() -> {
                    helper.assertValueEqual(wave.items().getStackInSlot(1).getCount(), 2, "barre prise");
                    helper.getLevel().destroyBlock(helper.absolutePos(ENTRY), true);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(dropped(helper, ENTRY, ModItems.SOLDER_BAR.get()), 3, "barres rendues");
                    helper.assertValueEqual(dropped(helper, ENTRY, ModItems.INSERTED_PANEL.get()), 1, "panneaux");
                    discardDrops(helper, ENTRY);
                })
                .thenSucceed();
    }

    /** Ligne complète sous les ordres du poste : la même fait une carte à relais, puis une carte sans pattes. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 3000)
    public static void oneLineMakesBothKindsOfBoards(GameTestHelper helper) {
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER, new BlockPos(1, 2, Z), 24);
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(2, 2, Z), 24);
        AssemblyMachineBlockEntity oven = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(4, 2, Z), 48);
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER, new BlockPos(7, 2, Z), 24);
        AssemblyMachineBlockEntity wave = place(helper, AssemblyKind.WAVE_SOLDERER, new BlockPos(9, 2, Z), 48);
        AssemblyMachineBlockEntity depaneler = place(helper, AssemblyKind.DEPANELER, new BlockPos(12, 2, Z), 24);
        ChestBlockEntity out = IndustryTestKit.chest(helper, new BlockPos(13, 2, Z));
        for (int x = 1; x <= 12; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = station(helper, new BlockPos(0, 1, Z));
        preheat(helper, oven);
        preheat(helper, wave);
        put(printer, 0, marked(ModItems.DRILLED_PANEL, mixed()));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack(6));
        put(printer, 2, marked(ModItems.STENCIL, mixed()));
        put(printer, 3, marked(ModItems.STENCIL, BoardTestKit.inverter()));
        put(placer, 2, reel(ModItems.BUZZER, 100));
        put(placer, 3, reel(ModItems.NMOS, 100));
        put(placer, 4, reel(ModItems.PMOS, 100));
        put(inserter, 2, ModItems.RELAY.toStack(20));
        put(wave, 1, ModItems.SOLDER_BAR.toStack(4));
        for (AssemblyMachineBlockEntity machine : List.of(printer, placer, oven, inserter, wave, depaneler)) {
            machine.toggleRemote();
        }
        station.items().setStackInSlot(0, plan(mixed()));
        station.items().setStackInSlot(1, plan(BoardTestKit.inverter()));
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(out.countItem(ModItems.PCB.get()), BOARDS,
                        "cartes à relais, inséreuse " + inserter.status() + ", vague " + wave.status()
                                + ", dépaneleuse " + depaneler.status()))
                .thenExecute(() -> {
                    helper.assertValueEqual(wave.items().getStackInSlot(1).getCount(), 3, "barres");
                    helper.assertValueEqual(inserter.items().getStackInSlot(2).getCount(), 12, "relais");
                    put(printer, 0, marked(ModItems.DRILLED_PANEL, BoardTestKit.inverter()));
                    station.toggle(1);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(out.countItem(ModItems.PCB.get()), 2 * BOARDS,
                        "cartes sans pattes, vague " + wave.status()))
                .thenExecute(() -> {
                    helper.assertValueEqual(wave.items().getStackInSlot(1).getCount(), 3, "barre pour rien");
                    helper.assertTrue(station.order(0).isDone() && station.order(1).isDone(), "commandes finies");
                })
                .thenSucceed();
    }

    /** Pour une carte de relais seuls, la ligne commence à l'inséreuse : c'est elle que le poste arrête. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 500)
    public static void theStationCountsFromTheInserter(GameTestHelper helper) {
        AssemblyMachineBlockEntity inserter = place(helper, AssemblyKind.INSERTER);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = station(helper, ENTRY.below().west());
        put(inserter, 0, marked(ModItems.DRILLED_PANEL, relayOnly()).copyWithCount(3));
        put(inserter, 2, ModItems.RELAY.toStack(64));
        inserter.toggleRemote();
        station.items().setStackInSlot(0, plan(relayOnly()));
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, inserter, ModItems.INSERTED_PANEL, 1))
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertValueEqual(station.order(0).started(), BOARDS, "cartes lancées");
                    helper.assertValueEqual(inserter.items().getStackInSlot(0).getCount(), 2, "panneaux gardés");
                })
                .thenSucceed();
    }

    // ---- Suite de la ligne -----------------------------------------------------------------------

    /** Un bras ne charge que ce que demandent les plans, et laisse de la place à chaque composant. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void automationLoadsOnlyUsefulReels(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        put(placer, 1, plan(BoardTestKit.inverter()));
        IItemHandler top = inventory(helper, ENTRY.east(), Direction.UP);
        helper.assertTrue(insert(top, reel(ModItems.RESISTOR, 256)) == 0, "résistances inutiles");
        helper.assertTrue(insert(top, ModItems.NMOS.toStack()) == 0, "en vrac");
        for (int i = 0; i < 2; i++) {
            helper.assertTrue(insert(top, reel(ModItems.NMOS, 256)) == 1, "bobine NMOS " + i);
        }
        helper.assertTrue(insert(top, reel(ModItems.NMOS, 256)) == 0, "troisième bobine NMOS");
        helper.assertTrue(insert(top, reel(ModItems.PMOS, 256)) == 1, "bobine PMOS");
        helper.succeed();
    }

    /** @return le nombre d'objets acceptés */
    private static int insert(IItemHandler target, ItemStack stack) {
        ItemStack rest = stack;
        for (int slot = 0; slot < target.getSlots() && !rest.isEmpty(); slot++) {
            rest = target.insertItem(slot, rest, false);
        }
        return stack.getCount() - rest.getCount();
    }

    /** Il chauffe à la vitesse de son équation, et 24 V ne lui suffisent pas. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void theOvenNeeds48Volts(GameTestHelper helper) {
        AssemblyMachineBlockEntity good = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(2, 2, Z), 48);
        AssemblyMachineBlockEntity weak = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(9, 2, Z), 24);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertValueEqual(good.status(), AssemblyStatus.OFF, "éteint");
                    helper.assertValueEqual(good.currentA(), 0.0, "courant à l'arrêt");
                    good.requestCycle();
                    weak.requestCycle();
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertValueEqual(good.status(), AssemblyStatus.HEATING, "état");
                    // 10 s à 600 W : 20 + 500·(1 − e^(−0,1)) = 67,6 °C, moins la chute de tension de la source.
                    helper.assertTrue(good.temperatureC() > 55 && good.temperatureC() < 69,
                            good.temperatureC() + " °C");
                    helper.assertValueEqual(weak.status(), AssemblyStatus.NO_POWER, "sous 24 V");
                })
                .thenSucceed();
    }

    /** Trois panneaux se suivent dans le tunnel ; éteint, il finit ceux qui y sont tant qu'il est chaud. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 700)
    public static void theOvenSoldersThreePanelsAtOnce(GameTestHelper helper) {
        AssemblyMachineBlockEntity oven = place(helper, AssemblyKind.REFLOW_OVEN);
        ItemStack panel = marked(ModItems.POPULATED_PANEL, BoardTestKit.inverter());
        put(oven, 0, panel.copyWithCount(5));
        preheat(helper, oven);
        oven.requestCycle();
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertValueEqual(oven.panels(0).size(), 3, "panneaux dans le tunnel");
                    helper.assertTrue(output(oven).isEmpty(), "12 s de traversée");
                    oven.requestCycle(); // éteint
                })
                .thenIdle(230)
                .thenExecute(() -> {
                    assertOutput(helper, oven, ModItems.ASSEMBLED_PANEL, 3);
                    helper.assertValueEqual(oven.items().getStackInSlot(0).getCount(), 2, "panneaux en attente");
                    helper.assertValueEqual(oven.status(), AssemblyStatus.OFF, "état");
                })
                .thenSucceed();
    }

    /** La chaîne entière sous les ordres du poste : dix cartes demandées, deux panneaux, seize cartes. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1600)
    public static void theStationRunsAWholeLine(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER, new BlockPos(3, 2, Z), 24);
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE, new BlockPos(4, 2, Z), 24);
        AssemblyMachineBlockEntity oven = place(helper, AssemblyKind.REFLOW_OVEN, new BlockPos(6, 2, Z), 48);
        AssemblyMachineBlockEntity depaneler = place(helper, AssemblyKind.DEPANELER, new BlockPos(9, 2, Z), 24);
        ChestBlockEntity out = IndustryTestKit.chest(helper, new BlockPos(10, 2, Z));
        for (int x = 2; x <= 9; x++) {
            helper.setBlock(new BlockPos(x, 1, Z), ModBlocks.NETWORK_CABLE.get());
        }
        SupervisionStationBlockEntity station = station(helper, new BlockPos(1, 1, Z));
        preheat(helper, oven);
        put(printer, 0, marked(ModItems.DRILLED_PANEL, design).copyWithCount(6));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack(6));
        put(printer, 2, marked(ModItems.STENCIL, design));
        put(placer, 2, reel(ModItems.NMOS, 100));
        put(placer, 3, reel(ModItems.PMOS, 100));
        for (AssemblyMachineBlockEntity machine : List.of(printer, placer, oven, depaneler)) {
            machine.toggleRemote();
        }
        station.items().setStackInSlot(1, plan(design)); // la placeuse n'a pas le plan : le poste le prête
        helper.assertValueEqual(station.order(1).requested(), BOARDS, "un panneau proposé d'office");
        station.addRequested(1, 2);
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertValueEqual(station.machines().size(), 4, "machines trouvées");
                    helper.assertValueEqual(printer.status(), AssemblyStatus.AWAITING_ORDER, "pas encore d'ordre");
                    station.toggle(1);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(out.countItem(ModItems.PCB.get()), 16, "cartes, four "
                        + oven.status() + " " + oven.temperatureC() + ", " + station.order(1)))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertValueEqual(printer.items().getStackInSlot(0).getCount(), 4, "panneaux restants");
                    helper.assertTrue(station.order(1).isDone() && !station.order(1).active(), "commande finie");
                    helper.assertValueEqual(BoardStacks.read(out.getItem(0)).orElseThrow().fingerprint(),
                            design.fingerprint(), "plan des cartes");
                    helper.assertValueEqual(oven.status(), AssemblyStatus.OFF, "four");
                })
                .thenSucceed();
    }

    static SupervisionStationBlockEntity station(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.SUPERVISION_STATION.get(), FRONT));
        power(helper, pos.north(), 24);
        return helper.getBlockEntity(pos);
    }

    /** Un panneau retiré à la main : la commande s'arrête au lieu d'attendre pour toujours. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1900)
    public static void anEmptyLineEndsItsOrder(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.inverter();
        AssemblyMachineBlockEntity printer = place(helper, AssemblyKind.SCREEN_PRINTER);
        helper.setBlock(ENTRY.below(), ModBlocks.NETWORK_CABLE.get());
        SupervisionStationBlockEntity station = station(helper, ENTRY.below().west());
        put(printer, 0, marked(ModItems.DRILLED_PANEL, design).copyWithCount(4));
        put(printer, 1, ModItems.SOLDER_PASTE.toStack(4));
        put(printer, 2, marked(ModItems.STENCIL, design));
        printer.toggleRemote();
        station.items().setStackInSlot(0, plan(design));
        station.toggle(0);
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, printer, ModItems.PASTED_PANEL, 1))
                .thenIdle(400) // panneau en sortie : ce temps-là ne compte pas dans la minute
                .thenExecute(() -> {
                    helper.assertTrue(station.order(0).active(), "le panneau attend toujours en sortie");
                    put(printer, printer.kind().outputSlot(), ItemStack.EMPTY);
                })
                .thenIdle(1000)
                .thenExecute(() -> helper.assertTrue(station.order(0).active(), "arrêtée trop tôt"))
                .thenWaitUntil(() -> helper.assertTrue(!station.order(0).active(), "commande sans fin"))
                .thenExecute(() -> {
                    helper.assertValueEqual(printer.items().getStackInSlot(0).getCount(), 3, "rien relancé seul");
                    station.toggle(0);
                    helper.assertTrue(station.order(0).mayStart(), "relance complète");
                })
                .thenSucceed();
    }

    /** Un bras sur Distance obéit au poste ; le câble coupé, il s'arrête. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aCutCableStopsTheArm(GameTestHelper helper) {
        BlockPos armPos = new BlockPos(6, 2, Z);
        BlockPos cable = new BlockPos(5, 1, Z);
        SupervisionStationBlockEntity station = station(helper, new BlockPos(4, 1, Z));
        helper.setBlock(cable, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(cable.east(), ModBlocks.NETWORK_CABLE.get());
        ChestBlockEntity from = IndustryTestKit.chest(helper, new BlockPos(6, 2, Z + 2),
                new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.IRON_INGOT, 64));
        IndustryTestKit.chest(helper, new BlockPos(8, 2, Z));
        helper.setBlock(armPos, GridTestKit.machine(ModBlocks.ROBOTIC_ARM.get(), FRONT));
        power(helper, armPos.north(), 24);
        RoboticArmBlockEntity arm = helper.getBlockEntity(armPos);
        arm.teach(helper.absolutePos(new BlockPos(6, 2, Z + 2)), helper.absolutePos(new BlockPos(8, 2, Z)));
        arm.toggleRemote();
        station.items().setStackInSlot(0, plan(BoardTestKit.inverter()));
        int[] left = new int[1];
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    IndustryTestKit.assertCount(helper, from, Items.IRON_INGOT, 128);
                    station.toggle(0);
                })
                .thenWaitUntil(() -> helper.assertTrue(from.countItem(Items.IRON_INGOT) < 128, "le bras travaille"))
                .thenExecute(() -> helper.setBlock(cable, Blocks.AIR))
                .thenIdle(150)
                .thenExecute(() -> left[0] = from.countItem(Items.IRON_INGOT))
                .thenIdle(80)
                .thenExecute(() -> IndustryTestKit.assertCount(helper, from, Items.IRON_INGOT, left[0]))
                .thenSucceed();
    }

    // ---- Blocs -----------------------------------------------------------------------------------

    /** Une machine de trois cases se pose, se refuse sans place, et se récupère une seule fois. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aLongMachineIsOneBlock(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new BlockPos(7, 1, 6).getBottomCenter()));
        player.setYRot(180); // regarde au nord : la façade est donc au sud
        BlockPos floor = new BlockPos(6, 1, Z);
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.above().east(2), Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.REFLOW_OVEN.toStack(2));
        IndustryTestKit.click(helper, player, floor, Direction.UP);
        helper.assertBlockPresent(Blocks.AIR, floor.above());
        helper.setBlock(floor.above().east(2), Blocks.AIR);
        IndustryTestKit.click(helper, player, floor, Direction.UP);
        Block oven = ModBlocks.REFLOW_OVEN.get();
        for (int part = 0; part < 3; part++) {
            helper.assertBlockPresent(oven, floor.above().east(part));
            helper.assertBlockProperty(floor.above().east(part), AssemblyMachineBlock.PART, part);
        }
        AssemblyMachineBlockEntity machine = helper.getBlockEntity(floor.above());
        put(machine, 0, marked(ModItems.POPULATED_PANEL, BoardTestKit.inverter()));
        helper.getLevel().destroyBlock(helper.absolutePos(floor.above().east(2)), true);
        helper.runAfterDelay(3, () -> {
            for (int part = 0; part < 3; part++) {
                helper.assertBlockPresent(Blocks.AIR, floor.above().east(part));
            }
            helper.assertValueEqual(dropped(helper, floor, oven.asItem()), 1, "fours tombés");
            helper.assertValueEqual(dropped(helper, floor, ModItems.POPULATED_PANEL.get()), 1, "panneaux tombés");
            discardDrops(helper, floor);
            helper.succeed();
        });
    }

    /** Chaque face a son rôle : rien dessous, la sortie seule au bout, tout le reste ailleurs. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyFaceHasItsRole(GameTestHelper helper) {
        AssemblyMachineBlockEntity placer = place(helper, AssemblyKind.PICK_AND_PLACE);
        put(placer, placer.kind().outputSlot(), marked(ModItems.POPULATED_PANEL, BoardTestKit.inverter()));
        put(placer, placer.kind().wasteSlot(), ModItems.EMPTY_REEL.toStack(4));
        BlockPos last = ENTRY.east();
        helper.assertTrue(inventory(helper, last, Direction.DOWN) == null, "le dessous est au réseau");
        IItemHandler exit = inventory(helper, last, Direction.EAST);
        IItemHandler top = inventory(helper, last, Direction.UP);
        helper.assertTrue(exit.extractItem(placer.kind().wasteSlot(), 1, true).isEmpty(), "bobine sur la ligne");
        helper.assertTrue(insert(exit, marked(ModItems.PASTED_PANEL, BoardTestKit.inverter())) == 0, "à contresens");
        helper.assertValueEqual(top.extractItem(placer.kind().wasteSlot(), 4, true).getCount(), 4, "bobines vides");
        helper.assertTrue(insert(inventory(helper, ENTRY, Direction.WEST),
                marked(ModItems.PASTED_PANEL, BoardTestKit.inverter())) == 1, "entrée");
        helper.assertTrue(top.extractItem(0, 1, true).isEmpty(), "un panneau posé ne ressort pas");
        helper.assertTrue(exit.extractItem(placer.kind().outputSlot(), 1, true).is(ModItems.POPULATED_PANEL.get()),
                "sortie");
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void clientBuildsTheSameMenu(GameTestHelper helper) {
        Inventory inventory = helper.makeMockPlayer(GameType.SURVIVAL).getInventory();
        for (AssemblyKind kind : AssemblyKind.values()) {
            AssemblyMachineBlockEntity machine = place(helper, kind);
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                    helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
            AbstractContainerMenu server = machine.createMenu(1, inventory, inventory.player);
            machine.writeClientSideData(server, buffer);
            AssemblyMenu client = new AssemblyMenu(1, inventory, buffer);
            helper.assertValueEqual(client.slots.size(), server.slots.size(), "emplacements de " + kind);
            helper.assertValueEqual(client.kind(), kind, "machine");
            helper.assertTrue(client.height() <= SCREEN_HEIGHT, "fenêtre trop haute : " + kind);
            for (int part = 0; part < kind.cells(); part++) {
                helper.setBlock(ENTRY.east(part), Blocks.AIR);
            }
        }
        helper.succeed();
    }
}
