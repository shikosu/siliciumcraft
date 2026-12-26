package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.fabrication.AssemblyRecipe;
import eu.teovidal.siliciumcraft.fabrication.Attempt;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipes;
import eu.teovidal.siliciumcraft.recipe.CardAssemblyRecipe;
import eu.teovidal.siliciumcraft.recipe.ItemGuide;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Ce que montre le livre de recettes (JEI) est vrai : les machines et la grille font ce qui est écrit. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class RecipeBookGameTests {

    /** Machines dont la fiche est écrite à la main, parce que leur travail dépend du plan du joueur. */
    private static final Set<MachineKind> PLANNED =
            Set.of(MachineKind.ETCHING_STATION, MachineKind.CNC_DRILL, MachineKind.SOLDERING_STATION,
                    MachineKind.REEL_WINDER);
    /** Fin du nom des fiches du testeur pour une puce dessinée par le joueur, écrites à la main elles aussi. */
    private static final String LOGIC_CHIP = "_logic";

    private static final int GRID_SIDE = 3;

    private RecipeBookGameTests() {
    }

    private static MachineRecipe recipe(GameTestHelper helper, String name) {
        List<MachineRecipe> found = MachineRecipes.all().stream()
                .filter(recipe -> recipe.name().equals(name)).toList();
        helper.assertTrue(found.size() == 1, found.size() + " fiches pour " + name);
        return found.getFirst();
    }

    /** Chaque machine a ses fiches, en nombre attendu : une fiche refusée par le procédé manquerait ici. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyMachineHasItsRecipes(GameTestHelper helper) {
        List<MachineRecipe> all = MachineRecipes.all();
        Map<MachineKind, Long> counts = all.stream()
                .collect(Collectors.groupingBy(MachineRecipe::kind, Collectors.counting()));
        int layers = 0;
        for (Lithography tier : Lithography.values()) {
            layers += tier.steps().size();
        }
        Map<MachineKind, Long> expected = Map.ofEntries(
                Map.entry(MachineKind.LAMINATING_PRESS, 2L), Map.entry(MachineKind.ETCHING_STATION, 3L),
                Map.entry(MachineKind.CNC_DRILL, 2L), Map.entry(MachineKind.SOLDERING_STATION, 1L),
                Map.entry(MachineKind.DIFFUSION_FURNACE, 9L), Map.entry(MachineKind.ARC_FURNACE, 2L),
                Map.entry(MachineKind.CRYSTAL_PULLER, 2L), Map.entry(MachineKind.WAFER_SAW, 2L),
                Map.entry(MachineKind.CONTACT_ALIGNER, 1L + Lithography.T1.steps().size()),
                Map.entry(MachineKind.WAFER_STEPPER, 1L + Lithography.T2.steps().size()),
                Map.entry(MachineKind.EXCIMER_SCANNER, 1L + Lithography.T3.steps().size()),
                Map.entry(MachineKind.PROCESS_STATION, (long) layers), Map.entry(MachineKind.CHIP_TESTER, 24L),
                Map.entry(MachineKind.ROM_BURNER, 1L), Map.entry(MachineKind.COIL_WINDER, 3L),
                Map.entry(MachineKind.VACUUM_PUMP, 2L), Map.entry(MachineKind.WIRE_DRAWER, 2L),
                Map.entry(MachineKind.REEL_WINDER, ModItems.components().stream()
                        .filter(item -> !Mounting.isThroughHole(item.getId().getPath())).count()));
        helper.assertTrue(counts.equals(expected), "fiches par machine : " + counts);
        helper.assertTrue(all.stream().map(MachineRecipe::name).distinct().count() == all.size(),
                "deux fiches portent le même nom");
        helper.succeed();
    }

    /**
     * Chaque pile proposée entre dans son emplacement et y fait le travail annoncé, avec la seule quantité
     * écrite : ni les tags ni les nombres ne mentent.
     */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyChoiceWorks(GameTestHelper helper) {
        for (MachineRecipe recipe : MachineRecipes.all()) {
            List<ItemStack> base = new ArrayList<>(recipe.inputs().stream()
                    .map(input -> input.isEmpty() ? ItemStack.EMPTY : input.choices().getFirst()).toList());
            for (int slot = 0; slot < recipe.inputs().size(); slot++) {
                for (ItemStack choice : recipe.input(slot).choices()) {
                    helper.assertTrue(recipe.kind().accepts(slot, choice),
                            recipe.name() + " : l'emplacement " + slot + " refuse " + choice);
                    if (!PLANNED.contains(recipe.kind()) && !recipe.name().endsWith(LOGIC_CHIP)) {
                        List<ItemStack> stacks = new ArrayList<>(base);
                        stacks.set(slot, choice);
                        helper.assertTrue(isMade(recipe, MachineRecipes.attempt(recipe.kind(), stacks), choice),
                                recipe.name() + " : raté avec " + choice);
                    }
                }
            }
        }
        helper.succeed();
    }

    private static boolean isMade(MachineRecipe recipe, Attempt attempt, ItemStack choice) {
        // Un plan logique vierge ne grave rien : la fiche le propose parce qu'un plan dessiné, lui, marche.
        if (choice.is(ModItems.LOGIC_PLAN.get())) {
            return attempt instanceof Attempt.Stopped;
        }
        return attempt instanceof Attempt.Run run && run.ticks() == recipe.ticks()
                && run.largest().size() == recipe.results().size()
                && IntStream.range(0, run.largest().size()).allMatch(i ->
                        ItemStack.isSameItem(run.largest().get(i), recipe.results().get(i))
                                && run.largest().get(i).getCount() == recipe.results().get(i).getCount());
    }

    /** Quelques quantités lues dans la documentation, pour vérifier le calcul lui-même. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void quantitiesMatchTheDocumentation(GameTestHelper helper) {
        MachineRecipe relay = recipe(helper, "coil_winder/relay");
        helper.assertTrue(relay.input(1).choices().getFirst().getCount() == 4, "fils d'un relais");
        helper.assertTrue(relay.results().getFirst().getCount() == 2, "relais par bobinage");
        MachineRecipe wire = recipe(helper, "wire_drawer/copper_wire");
        helper.assertTrue(wire.results().getFirst().getCount() == 8, "1 lingot de cuivre = 8 fils (D71)");
        MachineRecipe ingot = recipe(helper, "crystal_puller/silicon_ingot");
        helper.assertTrue(ingot.input(0).choices().getFirst().getCount() == 8, "silicium d'un lingot (docs/07)");
        MachineRecipe furnace = recipe(helper, "arc_furnace/raw_silicon");
        helper.assertTrue(furnace.input(1).choices().stream().anyMatch(stack -> stack.is(Items.CHARCOAL)),
                "le charbon de bois convient aussi");
        MachineRecipe jfet = recipe(helper, "diffusion_furnace/jfet_n");
        helper.assertTrue(jfet.inputs().stream().anyMatch(input -> !input.isEmpty()
                && input.choices().getFirst().is(ModItems.COPPER_WIRE) && input.choices().getFirst().getCount() == 3),
                "un fil par patte de JFET (docs/15)");
        MachineRecipe masks = recipe(helper, "contact_aligner/t1_masks");
        helper.assertTrue(masks.input(1).kept() && !masks.input(0).kept(), "seul le plan est gardé");
        MachineRecipe diode = recipe(helper, "vacuum_pump/vacuum_diode");
        helper.assertTrue(diode.input(1).isEmpty(), "une diode à vide n'a pas de grille");
        helper.succeed();
    }

    /** Les cartes montrées dans la grille de fabrication s'y fabriquent vraiment. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void cardExamplesCanBeCrafted(GameTestHelper helper) {
        List<RecipeHolder<CraftingRecipe>> examples = CardAssemblyRecipe.examples();
        helper.assertTrue(examples.size() == 3 * Lithography.values().length,
                "processeur, RAM et ROM, aux trois gravures : " + examples.size());
        for (RecipeHolder<CraftingRecipe> example : examples) {
            List<ItemStack> grid = new ArrayList<>(example.value().getIngredients().stream()
                    .map(part -> part.getItems()[0].copy()).toList());
            while (grid.size() < GRID_SIDE * GRID_SIDE) {
                grid.add(ItemStack.EMPTY);
            }
            CraftingInput input = CraftingInput.of(GRID_SIDE, GRID_SIDE, grid);
            ItemStack made = helper.getLevel().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                    .map(found -> found.value().assemble(input, helper.getLevel().registryAccess()))
                    .orElse(ItemStack.EMPTY);
            helper.assertTrue(ItemStack.isSameItemSameComponents(made,
                    example.value().getResultItem(helper.getLevel().registryAccess())),
                    example.id() + " donne " + made);
        }
        helper.succeed();
    }

    /** Aucun item du mod n'est sans réponse à la question « comment l'obtenir ? ». */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyItemHasAPage(GameTestHelper helper) {
        Set<Item> explained = new HashSet<>();
        helper.getLevel().getRecipeManager().getRecipes().forEach(recipe ->
                explained.add(recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem()));
        MachineRecipes.all().forEach(recipe ->
                recipe.results().forEach(result -> explained.add(result.getItem())));
        AssemblyRecipe.all().forEach(recipe ->
                recipe.results().forEach(result -> explained.add(result.getItem())));
        ItemGuide.all().forEach(guide -> guide.items().forEach(stack -> explained.add(stack.getItem())));
        String missing = BuiltInRegistries.ITEM.stream()
                .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(SiliciumCraft.MODID))
                .filter(item -> !explained.contains(item)).map(Item::toString).collect(Collectors.joining(", "));
        helper.assertTrue(missing.isEmpty(), "sans recette ni explication : " + missing);
        helper.succeed();
    }
}
