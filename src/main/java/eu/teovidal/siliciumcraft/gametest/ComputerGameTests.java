package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;
import static eu.teovidal.siliciumcraft.gametest.ComputerTestKit.addi;
import static eu.teovidal.siliciumcraft.gametest.ComputerTestKit.loop;
import static eu.teovidal.siliciumcraft.gametest.ComputerTestKit.lui;
import static eu.teovidal.siliciumcraft.gametest.ComputerTestKit.lw;
import static eu.teovidal.siliciumcraft.gametest.ComputerTestKit.sw;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.block.ProgramState;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.menu.ChassisMenu;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.MacroPlans;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Châssis, cartes, puces à structure régulière et graveur de ROM. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ComputerGameTests {

    private static final BlockPos CHASSIS = new BlockPos(3, 2, 4);
    /** Face droite d'un châssis tourné vers l'est. */
    private static final BlockPos RIGHT_OF_CHASSIS = CHASSIS.north();
    private static final BlockPos BURNER = new BlockPos(3, 1, 2);

    /** x8 = périphériques, x9 = RAM. Allume la redstone et la broche 0 à droite, puis recopie RX dans x7. */
    private static final int[] BLINK = {
            lui(8, 0xF000_0000), addi(5, 0, 15), sw(5, 0xC, 8), addi(6, 0, 1), sw(6, 8, 8), sw(6, 0, 8),
            lw(7, 0x14, 8), loop(-1)};

    /** Allume la redstone à droite, puis compte sans fin dans x6, recopié en RAM. */
    private static final int[] COUNTER = {
            lui(8, 0xF000_0000), addi(5, 0, 15), sw(5, 0xC, 8), lui(9, 0x1000_0000),
            addi(6, 6, 1), sw(6, 0, 9), loop(-2)};

    private static ChassisBlockEntity powered(GameTestHelper helper, int... program) {
        ChassisBlockEntity chassis = ComputerTestKit.place(helper, CHASSIS);
        BoardTestKit.power(helper, CHASSIS);
        ComputerTestKit.fill(helper, chassis, program);
        return chassis;
    }

    private static int register(ChassisBlockEntity chassis, int index) {
        return chassis.monitor().map(monitor -> monitor.registers().get(index)).orElse(-1);
    }

    private static boolean lampLit(GameTestHelper helper) {
        return helper.getBlockState(RIGHT_OF_CHASSIS).getValue(RedstoneLampBlock.LIT);
    }

    private static void assertStatus(GameTestHelper helper, ChassisBlockEntity chassis, ChassisStatus status) {
        helper.assertTrue(chassis.status() == status, "état " + chassis.status() + " au lieu de " + status
                + " (" + chassis.assembly().issues() + ", " + chassis.voltageV() + " V)");
    }

    /** Puces, cartes assemblées à l'établi, ROM gravée à la main : la sortie allume une lampe. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void chassisRunsAProgram(GameTestHelper helper) {
        helper.setBlock(RIGHT_OF_CHASSIS, Blocks.REDSTONE_LAMP);
        ChassisBlockEntity chassis = powered(helper, BLINK);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(lampLit(helper), "lampe éteinte : " + chassis.status()))
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenExecute(() -> {
                    helper.assertValueEqual(chassis.redstoneOut(BoardFace.RIGHT), 15, "redstone");
                    helper.assertValueEqual(chassis.busOut(BoardFace.RIGHT).high() & 1, 1, "broche 0");
                    helper.assertValueEqual(chassis.program(), ProgramState.LOADED, "programme");
                    helper.assertValueEqual(chassis.assembly().ramBytes(), 4 * 1024, "RAM");
                    helper.assertValueEqual(chassis.assembly().romBytes(), 16 * 1024, "ROM");
                    chassis.type(new byte[] {'A'});
                })
                .thenWaitUntil(() -> helper.assertValueEqual(register(chassis, 7), 0x100 | 'A', "octet reçu"))
                .thenExecute(() -> chassis.control(Computer.Control.PAUSE))
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.PAUSED))
                .thenExecute(() -> chassis.control(Computer.Control.RUN))
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenSucceed();
    }

    /** Tirer une carte arrête tout et vide la mémoire ; la remettre redémarre à zéro. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void pullingACardStopsTheComputer(GameTestHelper helper) {
        helper.setBlock(RIGHT_OF_CHASSIS, Blocks.REDSTONE_LAMP);
        ChassisBlockEntity chassis = powered(helper, COUNTER);
        ItemStack[] pulled = new ItemStack[1];
        int[] before = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(lampLit(helper) && register(chassis, 6) > 20_000, "démarrage"))
                .thenExecute(() -> {
                    before[0] = register(chassis, 6);
                    pulled[0] = chassis.items().extractItem(4, 1, false).copy(); // la carte d'entrées-sorties
                    helper.assertTrue(chassis.monitor().isEmpty(), "moniteur gardé");
                })
                // Sans carte d'E/S, le premier accès aux périphériques arrête le processeur.
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.STOPPED))
                .thenWaitUntil(() -> helper.assertTrue(!lampLit(helper), "lampe restée allumée"))
                .thenExecute(() -> {
                    ItemStack cpu = chassis.items().extractItem(1, 1, false);
                    assertStatus(helper, chassis, ChassisStatus.INCOMPLETE);
                    helper.assertTrue(chassis.monitor().isEmpty(), "moniteur d'un ordinateur sans processeur");
                    helper.assertValueEqual(chassis.assembly().issues(),
                            List.of(ComputerAssembler.Issue.NO_CPU_CARD), "défauts");
                    chassis.items().setStackInSlot(4, pulled[0]);
                    chassis.items().setStackInSlot(1, cpu);
                })
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenExecute(() -> helper.assertTrue(register(chassis, 6) < before[0],
                        "compteur conservé : " + register(chassis, 6)))
                .thenWaitUntil(() -> helper.assertTrue(lampLit(helper), "lampe éteinte après redémarrage"))
                .thenSucceed();
    }

    /**
     * Sauvegarde pendant que le programme est calculé sur l'autre fil (un calcul est lancé à la fin de chaque
     * tick et publié au suivant), puis rechargement : le programme reprend où il en était.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void savedProgramResumes(GameTestHelper helper) {
        ChassisBlockEntity chassis = powered(helper, COUNTER);
        int[] saved = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(register(chassis, 6) > 100_000, "démarrage"))
                .thenExecute(() -> {
                    CompoundTag tag = chassis.saveWithFullMetadata(helper.getLevel().registryAccess());
                    CompoundTag state = tag.getCompound("state");
                    saved[0] = state.getIntArray("registers")[6];
                    helper.assertTrue(saved[0] > 50_000, "état non sauvegardé : " + saved[0]);
                    GridTestKit.load(helper, chassis, tag);
                    helper.assertTrue(chassis.monitor().isEmpty(), "photo gardée au rechargement");
                })
                .thenWaitUntil(() -> helper.assertTrue(chassis.monitor().isPresent(), "pas redémarré"))
                .thenExecute(() -> helper.assertTrue(register(chassis, 6) >= saved[0]
                        && register(chassis, 6) < saved[0] + 100_000,
                        "reprise à " + register(chassis, 6) + " au lieu de " + saved[0]))
                .thenWaitUntil(() -> helper.assertTrue(register(chassis, 6) > saved[0] + 50_000, "figé"))
                .thenExecute(() -> {
                    // Un état d'une autre taille de mémoire : l'ordinateur redémarre, sans plantage.
                    CompoundTag tag = chassis.saveWithFullMetadata(helper.getLevel().registryAccess());
                    tag.getCompound("state").put("ram", new net.minecraft.nbt.ListTag());
                    GridTestKit.load(helper, chassis, tag);
                })
                .thenWaitUntil(() -> helper.assertTrue(chassis.monitor().isPresent(), "pas redémarré"))
                .thenExecute(() -> helper.assertTrue(register(chassis, 6) < saved[0], "état impossible repris"))
                .thenSucceed();
    }

    /** Un programme absent du monde donne une mémoire effacée, et l'écran le dit. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void missingProgramIsReported(GameTestHelper helper) {
        ChassisBlockEntity chassis = powered(helper, BLINK);
        ItemStack rom = chassis.items().extractItem(3, 1, false).copy();
        rom.set(ModDataComponents.PROGRAM, new BlobRef("0".repeat(64), 16, "perdu"));
        chassis.items().setStackInSlot(3, rom);
        helper.startSequence()
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.STOPPED))
                .thenExecute(() -> helper.assertValueEqual(chassis.program(), ProgramState.MISSING, "programme"))
                .thenSucceed();
    }

    /** Sans courant, le terminal garde les registres : c'est l'état du châssis qui dit que rien ne tourne. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void terminalKnowsThePowerIsOut(GameTestHelper helper) {
        ChassisBlockEntity chassis = powered(helper, COUNTER);
        BlockPos cable = CHASSIS.west();
        helper.startSequence()
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenExecute(() -> helper.setBlock(cable, Blocks.AIR))
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.NO_POWER))
                .thenExecute(() -> {
                    helper.assertTrue(chassis.monitor().isPresent(), "registres perdus");
                    helper.setBlock(cable, ModBlocks.COPPER_CABLE.get());
                })
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenSucceed();
    }

    /** Une carte de chaque sorte ; les entonnoirs montent et démontent, ce qui arrête l'ordinateur. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void hoppersMoveCards(GameTestHelper helper) {
        ChassisBlockEntity chassis = powered(helper, COUNTER);
        ItemStack io = chassis.items().extractItem(4, 1, false).copy();
        helper.assertTrue(!chassis.items().insertItem(4, ModItems.POWER_CARD.toStack(), false).isEmpty(),
                "deux cartes d'alimentation");
        helper.assertTrue(!chassis.items().insertItem(4, new ItemStack(Items.STICK), false).isEmpty(), "bâton");
        helper.setBlock(CHASSIS.above(), Blocks.HOPPER.defaultBlockState()
                .setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity above = helper.getBlockEntity(CHASSIS.above());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(register(chassis, 6) != 0, "démarrage"))
                .thenExecute(() -> above.setItem(0, io))
                .thenWaitUntil(() -> helper.assertTrue(chassis.assembly().io(), "carte non insérée"))
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.RUNNING))
                .thenExecute(() -> {
                    helper.setBlock(CHASSIS.above(), Blocks.AIR);
                    helper.setBlock(CHASSIS.below(), Blocks.HOPPER);
                })
                .thenWaitUntil(() -> assertStatus(helper, chassis, ChassisStatus.INCOMPLETE))
                .thenExecute(() -> helper.assertTrue(chassis.monitor().isEmpty(), "mémoire gardée"))
                .thenSucceed();
    }

    /** Le graveur copie le programme sans consommer la bande, regrave, et refuse ce qui ne tient pas. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void burnerCopiesTheTape(GameTestHelper helper) {
        MachineBlockEntity burner = MachineGameTests.place(helper, ModBlocks.ROM_BURNER.get(), 24);
        ItemStack card = ComputerTestKit.memoryCard(helper, ModItems.ROM_CARD.toStack(), MacroKind.ROM);
        BlobRef small = ComputerTestKit.store(helper, ComputerTestKit.bytes(BLINK), "petit");
        BlobRef exact = ComputerTestKit.store(helper, new byte[16 * 1024], "plein");
        BlobRef large = ComputerTestKit.store(helper, new byte[16 * 1024 + 4], "trop gros");
        ItemStack tape = ModItems.PROGRAM_TAPE.toStack();
        tape.set(ModDataComponents.PROGRAM, large);
        SiliconGameTests.fill(burner, card, tape);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.PROGRAM_TOO_LARGE, "état"))
                .thenExecute(() -> {
                    helper.assertTrue(MachineGameTests.output(burner).isEmpty(), "gravé quand même");
                    burner.items().getStackInSlot(SECOND_SLOT).set(ModDataComponents.PROGRAM, exact);
                    burner.contentsChanged();
                })
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.WORKING, "état"))
                .thenExecute(() -> SiliconGameTests.setProgress(helper, burner, 1.0e9))
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, burner, ModItems.ROM_CARD.get()))
                .thenExecute(() -> {
                    ItemStack burnt = MachineGameTests.output(burner).copy();
                    helper.assertValueEqual(burnt.get(ModDataComponents.PROGRAM), exact, "programme");
                    helper.assertValueEqual(CardStacks.chips(burnt).size(), 4, "puces");
                    helper.assertTrue(burner.items().getStackInSlot(BOARD_SLOT).isEmpty(), "carte non consommée");
                    helper.assertValueEqual(burner.items().getStackInSlot(SECOND_SLOT).getCount(), 1, "bande");
                    // EPROM : la même carte se regrave.
                    burner.items().setStackInSlot(2, ItemStack.EMPTY);
                    tape.set(ModDataComponents.PROGRAM, small);
                    SiliconGameTests.fill(burner, burnt, tape);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.WORKING, "état"))
                .thenExecute(() -> SiliconGameTests.setProgress(helper, burner, 1.0e9))
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, burner, ModItems.ROM_CARD.get()))
                .thenExecute(() -> helper.assertValueEqual(
                        MachineGameTests.output(burner).get(ModDataComponents.PROGRAM), small, "regravée"))
                .thenSucceed();
    }

    /** Casser le châssis en marche rend les cinq cartes, et son signal disparaît. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void brokenChassisDropsItsCards(GameTestHelper helper) {
        helper.setBlock(RIGHT_OF_CHASSIS, Blocks.REDSTONE_LAMP);
        powered(helper, BLINK);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(lampLit(helper), "lampe éteinte"))
                .thenExecute(() -> helper.setBlock(CHASSIS, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertTrue(!lampLit(helper), "lampe restée allumée"))
                .thenExecute(() -> {
                    long cards = helper.getLevel()
                            .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(CHASSIS)).inflate(2.0))
                            .stream().filter(drop -> CardStacks.kind(drop.getItem()).isPresent()).count();
                    helper.assertValueEqual(cards, 5L, "cartes au sol");
                })
                .thenSucceed();
    }

    /** Montage et démontage des puces à l'établi. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void chipsMountAndComeOff(GameTestHelper helper) {
        ItemStack ram = ComputerTestKit.memoryCard(helper, ModItems.RAM_CARD.toStack(), MacroKind.RAM);
        helper.assertValueEqual(CardStacks.chips(ram).size(), 4, "puces montées");
        ItemStack rom = ComputerTestKit.chip(MacroSpec.memory(MacroKind.ROM));
        ItemStack chip = ComputerTestKit.chip(MacroSpec.memory(MacroKind.RAM));
        helper.assertTrue(ComputerTestKit.craft(helper, List.of(ModItems.RAM_CARD.toStack(), chip.copy(), chip.copy(),
                chip.copy(), rom)).isEmpty(), "puce ROM sur une carte RAM");
        helper.assertTrue(ComputerTestKit.craft(helper, List.of(ModItems.RAM_CARD.toStack(), chip.copy(), chip.copy(),
                chip.copy())).isEmpty(), "carte à trois puces");
        helper.assertTrue(ComputerTestKit.craft(helper, List.of(ModItems.RAM_CARD.toStack(), chip.copyWithCount(4)))
                .isEmpty(), "quatre puces dans une seule case");
        helper.assertValueEqual(chip.getDescriptionId(), "item.siliciumcraft.chip.ram", "nom de la puce RAM");
        helper.assertValueEqual(rom.getDescriptionId(), "item.siliciumcraft.chip.rom", "nom de la puce ROM");
        ItemStack blank = ComputerTestKit.craft(helper, List.of(ram.copy()));
        helper.assertTrue(blank.is(ModItems.RAM_CARD.get()) && CardStacks.chips(blank).isEmpty(), "démontage");
        var input = net.minecraft.world.item.crafting.CraftingInput.of(1, 1, List.of(ram.copy()));
        var remaining = helper.getLevel().getRecipeManager().getRemainingItemsFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(remaining.getFirst().getCount() == 4
                && ItemStack.isSameItemSameComponents(remaining.getFirst(), chip), "puces rendues");
        helper.succeed();
    }

    private static Invention invention(GateType type, GateSpecs specs, Map<String, Integer> bom) {
        return new Invention(UUID.randomUUID(), type.name(), "test",
                new InventionReport.Accepted(type, type.minInputs(), LogicFamily.CMOS_5V, specs, 1, 1), new Bom(bom));
    }

    /**
     * Chaîne silicium d'une puce RAM : plan écrit d'après une mémoire inventée, masques, sept couches, test,
     * puis quatre puces montées sur une carte.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void waferBecomesARamCard(GameTestHelper helper) {
        @SuppressWarnings("removal") // seul moyen d'avoir un ServerPlayer connu du serveur
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        // Sans cela, la synchronisation des inventions est refusée sur la connexion factice.
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        ItemStack plan = ModItems.MACRO_PLAN.toStack();
        MacroPlans.write(player, plan);
        helper.assertTrue(!plan.has(ModDataComponents.MACRO), "plan écrit sans invention");
        // Une bascule bipolaire ne donne que les circuits analogiques : une mémoire veut du CMOS.
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(invention(GateType.D_LATCH,
                GateSpecs.clocked(1, 1, 0, 0, 1), Map.of("npn", 4, "resistor", 4))));
        MacroPlans.write(player, plan);
        helper.assertValueEqual(plan.get(ModDataComponents.MACRO), MacroSpec.fixed(MacroKind.REGULATOR),
                "plan d'une bascule RTL");
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(invention(GateType.D_LATCH,
                GateSpecs.clocked(1, 1, 0, 0, 1), Map.of("nmos", 8, "pmos", 8))));
        MacroPlans.write(player, plan);
        helper.assertValueEqual(plan.get(ModDataComponents.MACRO), MacroSpec.memory(MacroKind.RAM), "plan");

        Lithography tier = Lithography.T1;
        int dies = MacroSpec.memory(MacroKind.RAM).die(tier).diesPerWafer(tier);
        ItemStack[] carried = new ItemStack[2]; // wafer, masques
        ItemStack blankWafer = ModItems.WAFER.toStack();
        GameTestSequence sequence = helper.startSequence();
        MachineBlockEntity[] machine = new MachineBlockEntity[1];
        sequence.thenExecute(() -> {
            machine[0] = MachineGameTests.place(helper, ModBlocks.CONTACT_ALIGNER.get(), 24);
            SiliconGameTests.fill(machine[0], ModItems.MASK_BLANK.toStack(tier.steps().size()), plan.copy());
        });
        finish(helper, sequence, machine, ModItems.MASK_SET.get(), () -> {
            carried[1] = MachineGameTests.output(machine[0]).copy();
            MaskSet masks = carried[1].get(ModDataComponents.MASKS);
            helper.assertValueEqual(masks.design().name(), "RAM", "nom des masques");
            carried[0] = blankWafer;
        });
        for (ProcessStep step : tier.steps()) {
            sequence.thenExecute(() -> {
                machine[0] = MachineGameTests.swap(helper, ModBlocks.CONTACT_ALIGNER.get());
                SiliconGameTests.fill(machine[0], carried[0], carried[1].copy(), ModItems.PHOTORESIST.toStack());
            });
            finish(helper, sequence, machine, ModItems.WAFER.get(),
                    () -> carried[0] = MachineGameTests.output(machine[0]).copy());
            sequence.thenExecute(() -> {
                machine[0] = MachineGameTests.swap(helper, ModBlocks.PROCESS_STATION.get());
                SiliconGameTests.fill(machine[0], carried[0], switch (step.material()) {
                    case GAS -> ModItems.PROCESS_GAS.toStack();
                    case N_DOPANT -> new ItemStack(Items.BONE_MEAL);
                    case P_DOPANT -> new ItemStack(Items.CLAY_BALL);
                    case METAL -> ModItems.COPPER_WIRE.toStack();
                });
            });
            finish(helper, sequence, machine, ModItems.WAFER.get(),
                    () -> carried[0] = MachineGameTests.output(machine[0]).copy());
        }
        sequence.thenExecute(() -> {
            // Sans salle blanche, presque aucune puce de 1,2 cm² ne serait bonne : on retire les défauts.
            WaferState state = carried[0].get(ModDataComponents.WAFER);
            helper.assertTrue(state.isFinished(), "wafer inachevé");
            carried[0].set(ModDataComponents.WAFER,
                    new WaferState(state.masks(), state.stepsDone(), false, 0));
            machine[0] = MachineGameTests.swap(helper, ModBlocks.CHIP_TESTER.get());
            SiliconGameTests.fill(machine[0], carried[0], plan.copy(), ModItems.DIP_PACKAGE.toStack(64));
        });
        finish(helper, sequence, machine, ModItems.CHIP.get(), () -> {
            ItemStack chips = MachineGameTests.output(machine[0]);
            helper.assertValueEqual(chips.getCount(), dies, "puces");
            ItemStack one = chips.copyWithCount(1);
            helper.assertValueEqual(one.get(ModDataComponents.MACRO), MacroSpec.memory(MacroKind.RAM), "macro");
            ItemStack card = ComputerTestKit.craft(helper, List.of(ModItems.RAM_CARD.toStack(), one.copy(), one.copy(),
                    one.copy(), one.copy()));
            helper.assertTrue(CardStacks.content(card).map(ComputerAssembler::memoryBytes).orElse(0) == 4096,
                    "carte de 4 Kio");
        });
        sequence.thenSucceed();
    }

    /** Pousse l'opération au bout, attend le produit, puis fait la suite. */
    private static void finish(GameTestHelper helper, GameTestSequence sequence, MachineBlockEntity[] machine,
                               net.minecraft.world.item.Item product, Runnable then) {
        sequence.thenIdle(SiliconGameTests.REACT_TICKS)
                .thenExecute(() -> SiliconGameTests.setProgress(helper, machine[0], 1.0e9))
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, machine[0], product))
                .thenExecute(then);
    }

    /** Un spectateur ouvre le menu sans passer par le bloc : le client doit pouvoir le construire. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void spectatorBuildsTheSameMenu(GameTestHelper helper) {
        Inventory inventory = helper.makeMockPlayer(GameType.SPECTATOR).getInventory();
        ChassisBlockEntity chassis = ComputerTestKit.place(helper, CHASSIS);
        ComputerTestKit.fill(helper, chassis, BLINK);
        MenuProvider provider = helper.getBlockState(CHASSIS)
                .getMenuProvider(helper.getLevel(), helper.absolutePos(CHASSIS));
        helper.assertTrue(provider == chassis, "pas de menu");
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        AbstractContainerMenu server = provider.createMenu(1, inventory, inventory.player);
        provider.writeClientSideData(server, buffer);
        ChassisMenu client = new ChassisMenu(1, inventory, buffer);
        helper.assertValueEqual(client.slots.size(), server.slots.size(), "emplacements");
        helper.succeed();
    }
}
