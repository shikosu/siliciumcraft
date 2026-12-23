package eu.teovidal.siliciumcraft.gametest;

import static eu.teovidal.siliciumcraft.block.MachineKind.BOARD_SLOT;
import static eu.teovidal.siliciumcraft.block.MachineKind.SECOND_SLOT;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.assertOutput;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.output;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.place;
import static eu.teovidal.siliciumcraft.gametest.MachineGameTests.put;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Bobineuse, pompe à vide, zener et DEL, recettes à la main, et la chaîne de survie jusqu'au contacteur. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ElectromechanicsGameTests {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack wire(int count) {
        return ModItems.COPPER_WIRE.toStack(count);
    }

    private static int count(MachineBlockEntity machine, Item item) {
        int total = 0;
        for (int slot = 0; slot < machine.kind().outputSlot(); slot++) {
            ItemStack stack = machine.items().getStackInSlot(slot);
            total += stack.is(item) ? stack.getCount() : 0;
        }
        return total;
    }

    /** La machine reste dans cet état sans rien produire. */
    private static void stops(GameTestSequence sequence, GameTestHelper helper, MachineBlockEntity machine,
            MachineStatus status, ItemStack... contents) {
        sequence.thenExecute(() -> SiliconGameTests.fill(machine, copies(contents)))
                .thenIdle(SiliconGameTests.REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.status(), status, "état avec " + Arrays.toString(contents));
                    helper.assertTrue(output(machine).isEmpty(), "sortie : " + output(machine));
                });
    }

    /** Pousse l'opération au bout, puis vérifie le produit, sa quantité et ce qui reste dans les entrées. */
    private static void makes(GameTestSequence sequence, GameTestHelper helper, MachineBlockEntity machine,
            Item product, int amount, Map<Item, Integer> left, ItemStack... contents) {
        sequence.thenExecute(() -> SiliconGameTests.fill(machine, copies(contents)))
                .thenIdle(SiliconGameTests.REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(output(machine).isEmpty(), "trop tôt : " + output(machine));
                    SiliconGameTests.setProgress(helper, machine, 1.0e9);
                })
                .thenWaitUntil(() -> assertOutput(helper, machine, product))
                .thenExecute(() -> {
                    helper.assertValueEqual(output(machine).getCount(), amount, "quantité de " + product);
                    left.forEach((item, rest) -> helper.assertValueEqual(count(machine, item), rest,
                            "reste de " + item));
                });
    }

    private static ItemStack[] copies(ItemStack[] stacks) {
        return Arrays.stream(stacks).map(ItemStack::copy).toArray(ItemStack[]::new);
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void coilWinderChoosesByIngredient(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.COIL_WINDER.get(), 12);
        ItemStack nugget = stack(Items.IRON_NUGGET, 1);
        ItemStack ingot = stack(Items.IRON_INGOT, 2);
        ItemStack gold = stack(Items.GOLD_NUGGET, 1);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.IDLE);
        stops(sequence, helper, machine, MachineStatus.IDLE, ItemStack.EMPTY, wire(8), gold);
        stops(sequence, helper, machine, MachineStatus.MISSING, nugget, wire(1));
        stops(sequence, helper, machine, MachineStatus.MISSING, ingot, wire(3), gold);
        // Sans or, c'est un transformateur : quatre fils ne suffisent pas, et ne font pas un relais.
        stops(sequence, helper, machine, MachineStatus.MISSING, ingot, wire(7));
        makes(sequence, helper, machine, ModItems.INDUCTOR.get(), 2, Map.of(ModItems.COPPER_WIRE.get(), 8),
                nugget, wire(10));
        // L'or n'a pas de sens avec une pépite : il reste, et le produit ne change pas.
        makes(sequence, helper, machine, ModItems.INDUCTOR.get(), 2,
                Map.of(ModItems.COPPER_WIRE.get(), 0, Items.GOLD_NUGGET, 1), nugget, wire(2), gold);
        // Beaucoup de fil avec de l'or : toujours un relais.
        makes(sequence, helper, machine, ModItems.RELAY.get(), 2,
                Map.of(ModItems.COPPER_WIRE.get(), 12, Items.GOLD_NUGGET, 0, Items.IRON_INGOT, 1),
                ingot, wire(16), gold);
        // Les huit fils répartis dans la grille sont réunis.
        makes(sequence, helper, machine, ModItems.TRANSFORMER.get(), 1,
                Map.of(ModItems.COPPER_WIRE.get(), 2, Items.IRON_INGOT, 1), ingot, wire(3), wire(7));
        sequence.thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void vacuumPumpSealsDiodesAndTriodes(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.VACUUM_PUMP.get(), 12);
        ItemStack bottle = stack(Items.GLASS_BOTTLE, 2);
        ItemStack grid = ModItems.TUBE_GRID.toStack(2);
        ItemStack nugget = stack(Items.IRON_NUGGET, 3);
        ItemStack coal = stack(Items.COAL, 3);
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.IDLE, ItemStack.EMPTY, grid, nugget, coal, wire(3));
        stops(sequence, helper, machine, MachineStatus.MISSING, bottle, ItemStack.EMPTY, nugget, coal);
        stops(sequence, helper, machine, MachineStatus.MISSING, bottle, grid, coal, wire(3));
        makes(sequence, helper, machine, ModItems.VACUUM_DIODE.get(), 1,
                Map.of(Items.GLASS_BOTTLE, 1, Items.IRON_NUGGET, 2, Items.CHARCOAL, 2, ModItems.COPPER_WIRE.get(), 2),
                bottle, ItemStack.EMPTY, nugget, stack(Items.CHARCOAL, 3), wire(3));
        makes(sequence, helper, machine, ModItems.TRIODE.get(), 1,
                Map.of(Items.GLASS_BOTTLE, 1, ModItems.TUBE_GRID.get(), 1, Items.COAL, 2),
                bottle, grid, nugget, coal, wire(3));
        sequence.thenSucceed();
    }

    /** Entonnoirs : chaque emplacement ne prend que ses ingrédients, seule la sortie se vide. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void hoppersFeedTheNewMachines(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.VACUUM_PUMP.get(), 12);
        IItemHandler hopper = machine.automation();
        for (Item item : List.of(Items.GLASS_BOTTLE, ModItems.TUBE_GRID.get(), Items.IRON_NUGGET, Items.CHARCOAL,
                ModItems.COPPER_WIRE.get())) {
            helper.assertTrue(ItemHandlerHelper.insertItem(hopper, new ItemStack(item), false).isEmpty(),
                    "refusé : " + item);
        }
        helper.assertTrue(!ItemHandlerHelper.insertItem(hopper, new ItemStack(Items.STONE), false).isEmpty(),
                "pierre acceptée");
        helper.assertTrue(machine.items().getStackInSlot(BOARD_SLOT).is(Items.GLASS_BOTTLE), "fiole mal rangée");
        helper.assertTrue(machine.items().getStackInSlot(SECOND_SLOT).is(ModItems.TUBE_GRID.get()), "grille");
        helper.assertTrue(hopper.extractItem(BOARD_SLOT, 1, false).isEmpty(), "entrée extraite");
        helper.startSequence()
                .thenExecuteAfter(SiliconGameTests.REACT_TICKS,
                        () -> SiliconGameTests.setProgress(helper, machine, 1.0e9))
                .thenWaitUntil(() -> assertOutput(helper, machine, ModItems.TRIODE.get()))
                .thenExecute(() -> {
                    // Sortie occupée par une triode : la diode suivante n'y tient pas.
                    SiliconGameTests.fill(machine, stack(Items.GLASS_BOTTLE, 1), ItemStack.EMPTY,
                            stack(Items.IRON_NUGGET, 1), stack(Items.COAL, 1), wire(1));
                    put(machine, machine.kind().outputSlot(), ModItems.TRIODE.toStack());
                })
                .thenIdle(SiliconGameTests.REACT_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(machine.status(), MachineStatus.OUTPUT_FULL, "état");
                    helper.assertValueEqual(machine.currentA(), 0.0, "courant à l'arrêt");
                    helper.assertTrue(hopper.extractItem(machine.kind().outputSlot(), 1, false)
                            .is(ModItems.TRIODE.get()), "sortie non extraite");
                })
                .thenSucceed();
    }

    /** Un entonnoir plein de fil ne prend pas la place des autres matières ; à la main, tout reste permis. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void oneMaterialCannotFillTheMachine(GameTestHelper helper) {
        for (MachineKind kind : List.of(MachineKind.VACUUM_PUMP, MachineKind.DIFFUSION_FURNACE)) {
            MachineBlockEntity machine = place(helper, kind == MachineKind.VACUUM_PUMP
                    ? ModBlocks.VACUUM_PUMP.get() : ModBlocks.DIFFUSION_FURNACE.get(), (int) kind.nominalV());
            int wires = 0;
            while (wires < 1_000 && ItemHandlerHelper.insertItem(machine.automation(), wire(1), false).isEmpty()) {
                wires++;
            }
            helper.assertValueEqual(wires, 64, "fils acceptés par " + kind);
            int second = kind.inputSlots() + 1;
            helper.assertTrue(machine.items().insertItem(second, wire(1), false).isEmpty(), "refusé à la main");
        }
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void diffusionFurnaceMakesZenersAndLeds(GameTestHelper helper) {
        MachineBlockEntity machine = place(helper, ModBlocks.DIFFUSION_FURNACE.get(), 24);
        ItemStack n = stack(Items.BONE_MEAL, 1);
        ItemStack p = stack(Items.CLAY_BALL, 1);
        ItemStack glow = stack(Items.GLOWSTONE_DUST, 1);
        ItemStack silicon = ModItems.RAW_SILICON.toStack();
        GameTestSequence sequence = helper.startSequence();
        stops(sequence, helper, machine, MachineStatus.UNKNOWN_STACK, n, p, glow, silicon, wire(3));
        stops(sequence, helper, machine, MachineStatus.UNKNOWN_STACK, glow, n, p, silicon, wire(3));
        makes(sequence, helper, machine, ModItems.ZENER.get(), 4, Map.of(ModItems.COPPER_WIRE.get(), 1),
                p, n, n, silicon, wire(3));
        makes(sequence, helper, machine, ModItems.LED.get(), 4,
                Map.of(ModItems.COPPER_WIRE.get(), 1, Items.GLOWSTONE_DUST, 0), p, n, glow, silicon, wire(3));
        sequence.thenSucceed();
    }

    // ---- Recettes à la main ----------------------------------------------------

    private static List<RecipeHolder<CraftingRecipe>> recipes(GameTestHelper helper, CraftingInput input) {
        return helper.getLevel().getRecipeManager()
                .getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel());
    }

    /**
     * @param rows   motif de la grille, une chaîne par rangée ; l'espace est une case vide
     * @param legend ingrédient de chaque caractère
     */
    private static CraftingInput grid(Map<Character, Item> legend, String... rows) {
        List<ItemStack> cells = new ArrayList<>();
        for (String row : rows) {
            for (char cell : row.toCharArray()) {
                cells.add(cell == ' ' ? ItemStack.EMPTY : new ItemStack(legend.get(cell)));
            }
        }
        return CraftingInput.of(rows[0].length(), rows.length, cells);
    }

    /** Fabrique comme à l'établi : exactement une recette doit reconnaître la grille. */
    private static ItemStack craft(GameTestHelper helper, Item expected, Map<Character, Item> legend,
            String... rows) {
        CraftingInput input = grid(legend, rows);
        List<RecipeHolder<CraftingRecipe>> found = recipes(helper, input);
        helper.assertValueEqual(found.size(), 1, "recettes pour " + expected + " " + found);
        ItemStack result = found.getFirst().value().assemble(input, helper.getLevel().registryAccess());
        helper.assertTrue(result.is(expected), "attendu " + expected + ", obtenu " + result);
        return result;
    }

    private static final Map<Character, Item> PARTS = Map.ofEntries(
            Map.entry('W', ModItems.COPPER_WIRE.get()), Map.entry('N', Items.IRON_NUGGET),
            Map.entry('I', Items.IRON_INGOT), Map.entry('C', Items.COPPER_INGOT), Map.entry('P', Items.PAPER),
            Map.entry('R', Items.REDSTONE), Map.entry('H', Items.CHARCOAL), Map.entry('L', Items.LOOM),
            Map.entry('B', Items.GLASS_BOTTLE), Map.entry('Y', ModItems.RELAY.get()),
            Map.entry('K', ModItems.COPPER_CABLE.get()), Map.entry('O', ModItems.INDUCTOR.get()),
            Map.entry('F', Items.FURNACE), Map.entry('S', Items.STRING), Map.entry('D', Items.OAK_PLANKS),
            Map.entry('G', Items.GOLD_INGOT));

    @GameTest(template = GridTestKit.EMPTY)
    public static void handRecipesAreUnambiguous(GameTestHelper helper) {
        craft(helper, ModItems.COIL_WINDER.get(), PARTS, "CRC", "ILI", "III");
        craft(helper, ModItems.VACUUM_PUMP.get(), PARTS, "CRC", "IBI", "III");
        craft(helper, ModItems.CONTACTOR.get(), PARTS, "ICI", "KYK", "IRI");
        craft(helper, ModItems.TUBE_GRID.get(), PARTS, "WWW", "N N");
        craft(helper, ModItems.BUZZER.get(), PARTS, "ONP");
        craft(helper, ModItems.POTENTIOMETER.get(), PARTS, " N ", "WHW", " W ");
        helper.assertValueEqual(
                craft(helper, ModItems.CAPACITOR_HV.get(), PARTS, "PPP", "CPC", "PPP").getCount(), 2,
                "condensateurs HT");
        // Les recettes voisines restent ce qu'elles étaient.
        craft(helper, ModItems.RESISTOR.get(), PARTS, "WHW");
        craft(helper, ModItems.CAPACITOR.get(), PARTS, "CPC");
        // La bobine ne se fait plus à la main.
        helper.assertTrue(recipes(helper, grid(PARTS, "WWW", "WIW", "WWW")).isEmpty(), "ancienne bobine");
        helper.succeed();
    }

    // ---- Survie ----------------------------------------------------------------

    private static final BlockPos GENERATOR = new BlockPos(1, 1, 2);
    private static final BlockPos WINDER = new BlockPos(3, 1, 2);
    private static final BlockPos LAMP = new BlockPos(5, 1, 2);
    private static final BlockPos SIGNAL = new BlockPos(3, 1, 3);

    /**
     * Des lingots au contacteur qui allume une lampe : chaque pièce sort d'une vraie recette, le courant
     * vient d'un générateur à charbon, et aucun objet n'est créé autrement.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void survivalFromIngotsToRelay(GameTestHelper helper) {
        ItemStack wires = craft(helper, ModItems.COPPER_WIRE.get(), PARTS, "C");
        ItemStack cables = craft(helper, ModItems.COPPER_CABLE.get(), PARTS, "WWW", " P ", "WWW");
        craft(helper, ModItems.COMBUSTION_GENERATOR.get(), PARTS, "III", "WFW", "IKI");
        craft(helper, Items.LOOM, PARTS, "SS", "DD");
        craft(helper, ModItems.COIL_WINDER.get(), PARTS, "CRC", "ILI", "III");
        ItemStack nuggets = craft(helper, Items.IRON_NUGGET, PARTS, "I");
        ItemStack gold = craft(helper, Items.GOLD_NUGGET, PARTS, "G");
        helper.assertTrue(wires.getCount() >= 6 && cables.getCount() >= 2, "rendements");

        helper.setBlock(GENERATOR, GridTestKit.machine(ModBlocks.COMBUSTION_GENERATOR.get(), Direction.WEST));
        CombustionGeneratorBlockEntity generator = helper.getBlockEntity(GENERATOR);
        generator.fuel().insertItem(0, stack(Items.CHARCOAL, 4), false);
        GridTestKit.cableLine(helper, 2, 2, 1, 2);
        helper.setBlock(WINDER, GridTestKit.machine(ModBlocks.COIL_WINDER.get(), Direction.EAST));
        MachineBlockEntity winder = helper.getBlockEntity(WINDER);

        put(winder, BOARD_SLOT, nuggets.split(1));
        put(winder, 1, wires.copy());
        helper.startSequence()
                .thenWaitUntil(() -> assertOutput(helper, winder, ModItems.INDUCTOR.get()))
                .thenExecute(() -> {
                    helper.assertValueEqual(winder.items().getStackInSlot(1).getCount(), 4, "fils restants");
                    put(winder, winder.kind().outputSlot(), ItemStack.EMPTY);
                    put(winder, BOARD_SLOT, stack(Items.IRON_INGOT, 1));
                    put(winder, 2, gold.split(1));
                })
                .thenWaitUntil(() -> assertOutput(helper, winder, ModItems.RELAY.get()))
                .thenExecute(() -> {
                    ItemStack relays = output(winder);
                    helper.assertValueEqual(relays.getCount(), 2, "relais");
                    helper.assertTrue(winder.items().getStackInSlot(1).isEmpty(), "fils non consommés");
                    craft(helper, ModItems.CONTACTOR.get(), PARTS, "ICI", "KYK", "IRI");
                    // Le contacteur fabriqué commande une lampe sur le même générateur.
                    helper.setBlock(WINDER, GridTestKit.machine(ModBlocks.CONTACTOR.get(), Direction.EAST));
                    GridTestKit.cableLine(helper, 4, 4, 1, 2);
                    helper.setBlock(LAMP, ModBlocks.LAMP.get());
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    GridTestKit.assertLit(helper, LAMP, false);
                    helper.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> GridTestKit.assertLit(helper, LAMP, true))
                .thenSucceed();
    }
}
