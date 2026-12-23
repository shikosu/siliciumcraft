package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.block.SolderingStationBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Chaîne de fabrication des PCB : convertisseur FE → réseau, câble, machine. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class MachineGameTests {

    private static final BlockPos SOURCE = new BlockPos(1, 1, 2);
    private static final BlockPos MACHINE = new BlockPos(3, 1, 2);

    private static final UUID MODEL = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private static LogicDesign design(long delayPs) {
        return LogicPlanGameTests.inverter(new GateModel(MODEL, "NOT", GateType.NOT, 1,
                GateSpecs.combinational(delayPs, 0, 0, 50), new Bom(Map.of("nmos", 1, "pmos", 1))));
    }

    private static ItemStack plan(long delayPs) {
        ItemStack stack = ModItems.LOGIC_PLAN.toStack();
        stack.set(ModDataComponents.LOGIC, design(delayPs));
        return stack;
    }

    private static DesignRef ref(ItemStack plan) {
        BoardDesign design = BoardStacks.read(plan).orElseThrow();
        return new DesignRef(design.name(), design.fingerprint());
    }

    private static ItemStack drilled(ItemStack plan) {
        ItemStack board = ModItems.DRILLED_BOARD.toStack();
        board.set(ModDataComponents.DESIGN_REF, ref(plan));
        return board;
    }

    /** Pose une source réglée à {@code volts}, un câble et la machine, prise tournée vers le câble. */
    static <T extends MachineBlockEntity> T place(GameTestHelper helper, Block block, int volts) {
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        CompoundTag tag = new CompoundTag();
        tag.putInt("setpoint_v", volts);
        GridTestKit.load(helper, helper.getBlockEntity(SOURCE), tag);
        GridTestKit.fill(GridTestKit.energy(helper, SOURCE));
        GridTestKit.cableLine(helper, 2, 2, 1, 2);
        helper.setBlock(MACHINE, GridTestKit.machine(block, Direction.EAST));
        return helper.getBlockEntity(MACHINE);
    }

    static void put(MachineBlockEntity machine, int slot, ItemStack stack) {
        machine.items().setStackInSlot(slot, stack);
    }

    static ItemStack output(MachineBlockEntity machine) {
        return machine.items().getStackInSlot(machine.kind().outputSlot());
    }

    static void assertOutput(GameTestHelper helper, MachineBlockEntity machine, Item item) {
        helper.assertTrue(output(machine).is(item), "sortie attendue " + item + ", état " + machine.status()
                + ", avancement " + machine.progressTicks() + ", " + machine.voltageV() + " V");
    }

    /** Chaîne complète, chaque machine prenant la sortie de la précédente. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void planBecomesPcb(GameTestHelper helper) {
        ItemStack plan = plan(10_000);
        MachineBlockEntity[] machine = {place(helper, ModBlocks.LAMINATING_PRESS.get(), 24)};
        put(machine[0], BOARD_SLOT, ModItems.LAMINATE.toStack());
        put(machine[0], SECOND_SLOT, new ItemStack(Items.COPPER_INGOT));
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, machine[0], ModItems.COPPER_CLAD.get()))
                .thenExecute(() -> {
                    ItemStack clad = output(machine[0]).copy();
                    machine[0] = swap(helper, ModBlocks.ETCHING_STATION.get());
                    put(machine[0], BOARD_SLOT, clad);
                    put(machine[0], SECOND_SLOT, plan.copy());
                })
                .thenWaitUntil(() -> assertOutput(helper, machine[0], ModItems.ETCHED_BOARD.get()))
                .thenExecute(() -> {
                    ItemStack etched = output(machine[0]).copy();
                    helper.assertValueEqual(etched.get(ModDataComponents.DESIGN_REF), ref(plan), "référence");
                    helper.assertTrue(!machine[0].items().getStackInSlot(SECOND_SLOT).isEmpty(), "plan consommé");
                    machine[0] = swap(helper, ModBlocks.CNC_DRILL.get());
                    put(machine[0], BOARD_SLOT, etched);
                })
                .thenWaitUntil(() -> assertOutput(helper, machine[0], ModItems.DRILLED_BOARD.get()))
                .thenExecute(() -> {
                    ItemStack board = output(machine[0]).copy();
                    helper.assertValueEqual(board.get(ModDataComponents.DESIGN_REF), ref(plan), "référence");
                    machine[0] = swap(helper, ModBlocks.SOLDERING_STATION.get());
                    put(machine[0], BOARD_SLOT, board);
                    put(machine[0], SECOND_SLOT, plan.copy());
                    put(machine[0], 2, ModItems.NMOS.toStack());
                    put(machine[0], 3, ModItems.PMOS.toStack());
                })
                .thenWaitUntil(() -> assertOutput(helper, machine[0], ModItems.PCB.get()))
                .thenExecute(() -> {
                    ItemStack pcb = output(machine[0]);
                    helper.assertValueEqual(ref(pcb), ref(plan), "plan de la carte");
                    helper.assertValueEqual(pcb.getHoverName().getString(), "INV", "nom");
                    helper.assertTrue(machine[0].items().getStackInSlot(2).isEmpty()
                            && machine[0].items().getStackInSlot(3).isEmpty(), "composants non consommés");
                })
                .thenSucceed();
    }

    /** Remplace la machine par la suivante ; ce qu'on voulait garder a été copié avant. */
    static MachineBlockEntity swap(GameTestHelper helper, Block block) {
        helper.setBlock(MACHINE, Blocks.AIR);
        discardDrops(helper);
        helper.setBlock(MACHINE, GridTestKit.machine(block, Direction.EAST));
        return helper.getBlockEntity(MACHINE);
    }

    private static List<ItemEntity> drops(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(MACHINE)).inflate(2.0));
    }

    private static void discardDrops(GameTestHelper helper) {
        drops(helper).forEach(ItemEntity::discard);
    }

    /** Le client reconstruit le bon menu, même ouvert par un spectateur, qui ne passe pas par le bloc. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void clientBuildsTheSameMenu(GameTestHelper helper) {
        Inventory inventory = helper.makeMockPlayer(GameType.SPECTATOR).getInventory();
        for (MachineKind kind : MachineKind.values()) {
            Block block = BuiltInRegistries.BLOCK.get(
                    ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, kind.getSerializedName()));
            helper.setBlock(MACHINE, block);
            MachineBlockEntity machine = helper.getBlockEntity(MACHINE);
            MenuProvider provider = helper.getBlockState(MACHINE)
                    .getMenuProvider(helper.getLevel(), helper.absolutePos(MACHINE));
            helper.assertTrue(provider == machine, "pas de menu pour " + kind);
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                    helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
            AbstractContainerMenu server = provider.createMenu(1, inventory, inventory.player);
            provider.writeClientSideData(server, buffer);
            MachineMenu client = new MachineMenu(1, inventory, buffer);
            helper.assertValueEqual(client.slots.size(), server.slots.size(), "emplacements de " + kind);
            helper.assertValueEqual(client.kind(), kind, "machine");
        }
        helper.succeed();
    }

    /** Plan modifié entre gravure et soudure : la plaque ne lui correspond plus. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void modifiedPlanIsRefused(GameTestHelper helper) {
        SolderingStationBlockEntity machine = place(helper, ModBlocks.SOLDERING_STATION.get(), 24);
        put(machine, BOARD_SLOT, drilled(plan(10_000)));
        put(machine, SECOND_SLOT, plan(20_000));
        put(machine, 2, ModItems.NMOS.toStack());
        put(machine, 3, ModItems.PMOS.toStack());
        helper.runAfterDelay(80, () -> {
            helper.assertValueEqual(machine.status(), MachineStatus.MISMATCH, "état");
            helper.assertTrue(output(machine).isEmpty(), "carte soudée avec un autre plan");
            helper.assertValueEqual(machine.items().getStackInSlot(2).getCount(), 1, "composant consommé");
            helper.assertValueEqual(machine.currentA(), 0.0, "courant à l'arrêt");
            helper.succeed();
        });
    }

    /** Il attend le composant manquant, puis finit. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void waitsForMissingComponents(GameTestHelper helper) {
        SolderingStationBlockEntity machine = place(helper, ModBlocks.SOLDERING_STATION.get(), 24);
        ItemStack plan = plan(10_000);
        put(machine, BOARD_SLOT, drilled(plan));
        put(machine, SECOND_SLOT, plan);
        put(machine, 2, ModItems.NMOS.toStack());
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.status(), MachineStatus.MISSING, "état");
                    helper.assertValueEqual(machine.soldered("nmos"), 1, "nmos soudés");
                    helper.assertTrue(output(machine).isEmpty(), "carte incomplète produite");
                    helper.assertValueEqual(machine.ownedComponents("pmos"), 0, "pmos détenus");
                    put(machine, 4, ModItems.PMOS.toStack());
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.PCB.get()))
                .thenSucceed();
    }

    /** Retirer la plaque rend les composants soudés ; casser la machine ne perd rien. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void interruptedSolderingLosesNothing(GameTestHelper helper) {
        SolderingStationBlockEntity machine = place(helper, ModBlocks.SOLDERING_STATION.get(), 24);
        ItemStack plan = plan(10_000);
        put(machine, BOARD_SLOT, drilled(plan));
        put(machine, SECOND_SLOT, plan);
        put(machine, 2, ModItems.NMOS.toStack());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(machine.soldered("nmos"), 1, "nmos soudés"))
                .thenExecute(() -> put(machine, BOARD_SLOT, ItemStack.EMPTY))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.soldered("nmos"), 0, "compteur");
                    helper.assertValueEqual(machine.ownedComponents("nmos"), 1, "nmos rendu");
                    put(machine, BOARD_SLOT, drilled(plan));
                })
                .thenWaitUntil(() -> helper.assertValueEqual(machine.soldered("nmos"), 1, "nmos ressoudé"))
                .thenExecute(() -> {
                    helper.setBlock(MACHINE, Blocks.AIR);
                    List<ItemEntity> drops = drops(helper);
                    for (Item item : List.of(ModItems.NMOS.get(), ModItems.DRILLED_BOARD.get(),
                            ModItems.LOGIC_PLAN.get())) {
                        int count = drops.stream().filter(drop -> drop.getItem().is(item))
                                .mapToInt(drop -> drop.getItem().getCount()).sum();
                        helper.assertValueEqual(count, 1, "items tombés : " + item);
                    }
                    discardDrops(helper);
                })
                .thenSucceed();
    }

    /** À 12 V au lieu de 24 V, la puissance est divisée par quatre : la machine avance au ralenti. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void underpoweredMachineIsSlower(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.CNC_DRILL.get(), 12);
        ItemStack board = ModItems.ETCHED_BOARD.toStack();
        board.set(ModDataComponents.DESIGN_REF, ref(plan(10_000)));
        put(machine, BOARD_SLOT, board);
        helper.runAfterDelay(100, () -> {
            double progress = machine.progressTicks();
            helper.assertTrue(progress > 15 && progress < 30, "avancement après 100 ticks : " + progress);
            helper.assertTrue(output(machine).isEmpty(), "trop rapide");
            helper.succeed();
        });
    }

    /** Sauvegarde complète, et entonnoirs : entrées en insertion, sortie seule en extraction. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void machineSavesAndRestrictsAutomation(GameTestHelper helper) {
        helper.setBlock(MACHINE, ModBlocks.SOLDERING_STATION.get());
        MachineBlockEntity machine = helper.getBlockEntity(MACHINE);
        CompoundTag data = new CompoundTag();
        data.putDouble("progress_ticks", 12.5);
        data.putString("job", "abc");
        CompoundTag soldered = new CompoundTag();
        soldered.putInt("nmos", 34);
        data.put("soldered", soldered);
        GridTestKit.load(helper, machine, data);
        CompoundTag saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess());
        for (String key : data.getAllKeys()) {
            helper.assertTrue(data.get(key).equals(saved.get(key)), key + " : " + saved.get(key));
        }

        IItemHandler handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(MACHINE), Direction.UP);
        helper.assertTrue(handler != null, "pas d'inventaire");
        helper.assertTrue(handler.insertItem(2, ModItems.NMOS.toStack(), false).isEmpty(), "composant refusé");
        helper.assertTrue(!handler.insertItem(BOARD_SLOT, ModItems.NMOS.toStack(), false).isEmpty(),
                "composant à la place de la plaque");
        int out = machine.kind().outputSlot();
        helper.assertTrue(!handler.insertItem(out, ModItems.PCB.toStack(), false).isEmpty(), "insertion en sortie");
        helper.assertTrue(handler.extractItem(2, 1, false).isEmpty(), "entrée extraite");
        put(machine, out, ModItems.PCB.toStack());
        helper.assertTrue(handler.extractItem(out, 1, false).is(ModItems.PCB.get()), "sortie non extraite");
        helper.setBlock(MACHINE, Blocks.AIR);
        discardDrops(helper);
        helper.succeed();
    }
}
