package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.fabrication.AssemblyRecipe;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipes;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * La progression en survie : à partir des seuls items de Minecraft, on applique les recettes et les machines
 * du mod jusqu'à ne plus rien obtenir de nouveau. Aucun item ne doit manquer, et aucune ère ne doit dépendre
 * d'une ère suivante ({@code docs/02-PROGRESSION.md}).
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SurvivalGameTests {

    /**
     * Une opération de machine.
     *
     * @param uses  tout ce qu'il faut avoir, machine comprise ; pour chaque besoin, les items au choix
     * @param makes ce qui en sort
     */
    private record Operation(List<Set<Item>> uses, Set<Item> makes) {

        boolean isPossible(Set<Item> known) {
            return uses.stream().allMatch(choices -> choices.stream().anyMatch(known::contains));
        }
    }

    /** Machines dont les étapes s'enchaînent par les données d'un wafer, que l'item seul ne montre pas. */
    private static final Set<MachineKind> CHIP_MACHINES = EnumSet.of(MachineKind.CONTACT_ALIGNER,
            MachineKind.WAFER_STEPPER, MachineKind.EXCIMER_SCANNER, MachineKind.PROCESS_STATION,
            MachineKind.CHIP_TESTER, MachineKind.ROM_BURNER);

    private SurvivalGameTests() {
    }

    private static Operation operation(MachineRecipe recipe) {
        List<Set<Item>> uses = recipe.inputs().stream().filter(input -> !input.isEmpty())
                .map(input -> input.choices().stream().map(ItemStack::getItem).collect(Collectors.toSet()))
                .collect(Collectors.toCollection(ArrayList::new));
        uses.add(Set.of(machine(recipe.kind())));
        return new Operation(uses, recipe.results().stream().map(ItemStack::getItem).collect(Collectors.toSet()));
    }

    /** Étape de la ligne de montage : la placeuse se sert aussi de bobines, que la première fiche ne détaille pas. */
    private static Operation operation(AssemblyRecipe recipe) {
        List<Set<Item>> uses = recipe.inputs().stream()
                .map(input -> input.choices().stream().map(ItemStack::getItem).collect(Collectors.toSet()))
                .collect(Collectors.toCollection(ArrayList::new));
        uses.add(Set.of(ModBlocks.assemblyOf(recipe.kind()).asItem()));
        return new Operation(uses, recipe.results().stream().map(ItemStack::getItem).collect(Collectors.toSet()));
    }

    private static Item machine(MachineKind kind) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID,
                kind.getSerializedName()));
    }

    /** Opération résumée : ses vraies étapes sont dans {@link SiliconChainGameTests}. */
    private static Operation planned(MachineKind kind, List<ItemLike> uses, ItemLike... makes) {
        return new Operation(Stream.concat(uses.stream().map(ItemLike::asItem), Stream.of(machine(kind)))
                .map(Set::of).toList(),
                Arrays.stream(makes).map(ItemLike::asItem).collect(Collectors.toSet()));
    }

    private static List<Operation> operations() {
        List<Operation> all = MachineRecipes.all().stream()
                .filter(recipe -> !CHIP_MACHINES.contains(recipe.kind())).map(SurvivalGameTests::operation)
                .collect(Collectors.toCollection(ArrayList::new));
        // Un plan de puce, dessiné ou tout fait, reste vide tant qu'aucune porte n'est inventée.
        for (ItemLike plan : List.of(ModItems.LOGIC_PLAN, ModItems.MACRO_PLAN)) {
            all.add(planned(MachineKind.CONTACT_ALIGNER, List.of(ModItems.MASK_BLANK, plan, ModItems.TEST_BENCH,
                    ModItems.NMOS, ModItems.PMOS), ModItems.MASK_SET));
        }
        AssemblyRecipe.all().forEach(recipe -> all.add(operation(recipe)));
        // Recette spéciale : ses ingrédients ne se lisent pas sur elle.
        all.add(new Operation(List.of(Set.of(ModItems.PCB.get()), Set.of(ModItems.INVENTION_SHEET.get())),
                Set.of(ModItems.RACK_MODULE.get())));
        all.add(planned(MachineKind.CHIP_TESTER, List.of(ModItems.WAFER, ModItems.MASK_SET, ModItems.PHOTORESIST,
                ModItems.PROCESS_STATION, ModItems.CONTACT_ALIGNER, ModItems.PROCESS_GAS, ModItems.DIP_PACKAGE),
                ModItems.CHIP, ModItems.SILICON_SCRAP));
        all.add(planned(MachineKind.CHIP_TESTER, List.of(ModItems.CHIP, ModItems.MACRO_PLAN, ModItems.NPN),
                ModItems.REGULATOR, ModItems.OP_AMP, ModItems.OP_AMP_AUDIO, ModItems.OTA));
        return all;
    }

    /** @return les items du mod accessibles sans jamais se servir de ceux-ci, vague par vague */
    private static List<Set<Item>> waves(GameTestHelper helper, Set<Item> forbidden) {
        List<Operation> operations = new ArrayList<>(operations());
        Set<Item> known = BuiltInRegistries.ITEM.stream().filter(item -> !isOurs(item))
                .collect(Collectors.toCollection(HashSet::new));
        List<RecipeHolder<?>> recipes = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(recipe -> recipe.id().getNamespace().equals(SiliciumCraft.MODID)).toList();
        List<Set<Item>> waves = new ArrayList<>();
        while (true) {
            Set<Item> found = new HashSet<>();
            for (RecipeHolder<?> recipe : recipes) {
                boolean ready = recipe.value().getIngredients().stream().filter(part -> !part.isEmpty())
                        .allMatch(part -> hasOne(part, known));
                if (ready) {
                    found.add(recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem());
                }
            }
            operations.stream().filter(operation -> operation.isPossible(known))
                    .forEach(operation -> found.addAll(operation.makes()));
            found.removeIf(item -> known.contains(item) || forbidden.contains(item) || !isOurs(item));
            if (found.isEmpty()) {
                return waves;
            }
            known.addAll(found);
            waves.add(found);
        }
    }

    private static boolean hasOne(Ingredient ingredient, Set<Item> known) {
        return Arrays.stream(ingredient.getItems()).anyMatch(stack -> known.contains(stack.getItem()));
    }

    private static boolean isOurs(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(SiliciumCraft.MODID);
    }

    private static String names(Set<Item> items) {
        return items.stream().map(item -> BuiltInRegistries.ITEM.getKey(item).getPath()).sorted()
                .collect(Collectors.joining(", "));
    }

    /** @return les items du mod que l'on peut avoir en survie sans jamais se servir de ceux-ci */
    static Set<Item> reachable(GameTestHelper helper, Set<Item> forbidden) {
        return waves(helper, forbidden).stream().flatMap(Set::stream).collect(Collectors.toSet());
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void everyItemIsReachable(GameTestHelper helper) {
        List<Set<Item>> waves = waves(helper, Set.of());
        for (int wave = 0; wave < waves.size(); wave++) {
            SiliciumCraft.LOGGER.info("Survie, vague {} : {}", wave + 1, names(waves.get(wave)));
        }
        Set<Item> missing = BuiltInRegistries.ITEM.stream().filter(SurvivalGameTests::isOurs)
                .collect(Collectors.toCollection(HashSet::new));
        waves.forEach(missing::removeAll);
        helper.assertTrue(missing.isEmpty(), "inaccessibles en survie : " + names(missing));
        helper.succeed();
    }

    /** Relais, tubes et cartes viennent avant les transistors ; tout ce qui sert aux puces vient après. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void chipsNeedTransistors(GameTestHelper helper) {
        Set<Item> reached = reachable(helper, items(ModItems.DIODE, ModItems.ZENER, ModItems.LED, ModItems.NPN,
                ModItems.PNP, ModItems.NMOS, ModItems.PMOS));
        assertReached(helper, reached, ModItems.LEAD_BATTERY, ModItems.CIRCUIT_BREAKER, ModItems.MULTIMETER,
                ModItems.RELAY, ModItems.TRANSFORMER, ModItems.BUZZER, ModItems.CONTACTOR, ModItems.VACUUM_DIODE,
                ModItems.TRIODE, ModItems.PCB, ModItems.TEST_BENCH, ModItems.DIFFUSION_FURNACE);
        assertOutOfReach(helper, reached, ModItems.CRYSTAL_PULLER, ModItems.WAFER, ModItems.MASK_SET,
                ModItems.PROCESS_STATION, ModItems.CHIP_TESTER, ModItems.CHIP, ModItems.SCREEN_PRINTER,
                ModItems.REFLOW_OVEN, ModItems.DEPANELER, ModItems.REEL_WINDER, ModItems.INSERTER,
                ModItems.WAVE_SOLDERER, ModItems.ETCHING_LINE, ModItems.SPINDLE_DRILL, ModItems.PASSIVES_LINE,
                ModItems.DISCRETES_LINE, ModItems.PHOTO_CELL, ModItems.PROCESS_CELL, ModItems.WAFER_PROBER,
                ModItems.HOIST_DOCK);
        helper.succeed();
    }

    /** Une première puce ne demande aucune puce ; les outils du processeur, si. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void theFirstChipNeedsNoChip(GameTestHelper helper) {
        Set<Item> reached = reachable(helper, items(ModItems.CHIP, ModItems.REGULATOR, ModItems.OP_AMP));
        assertReached(helper, reached, ModItems.CHIP_TESTER, ModItems.WAFER, ModItems.WAFER_STEPPER,
                ModItems.MASK_SET, ModItems.CLEAN_ROOM_FILTER, ModItems.SILICON_SCRAP, ModItems.PASTED_PANEL,
                ModItems.REFLOW_OVEN, ModItems.DEPANELER, ModItems.COMPONENT_REEL);
        assertOutOfReach(helper, reached, ModItems.EXCIMER_SCANNER, ModItems.ROM_BURNER,
                ModItems.CERTIFICATION_BENCH, ModItems.PICK_AND_PLACE, ModItems.SUPERVISION_STATION,
                ModItems.INSERTER, ModItems.ETCHING_LINE, ModItems.PASSIVES_LINE, ModItems.DISCRETES_LINE,
                ModItems.PHOTO_CELL, ModItems.PROCESS_CELL, ModItems.WAFER_PROBER, ModItems.HOIST_DOCK);
        helper.succeed();
    }

    /** L'audio sans puce : on a tout, sauf les deux amplificateurs et le rack. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void audioPartsNeedNoChip(GameTestHelper helper) {
        Set<Item> reached = reachable(helper, items(ModItems.CHIP_TESTER));
        assertReached(helper, reached, ModItems.ALUMINIUM_INGOT, ModItems.CAPACITOR_POLARIZED, ModItems.JFET_N,
                ModItems.JFET_P, ModItems.SPEAKER, ModItems.JACK, ModItems.AUDIO_CABLE, ModItems.AUDIO_KEYBOARD);
        assertOutOfReach(helper, reached, ModItems.OP_AMP_AUDIO, ModItems.OTA, ModItems.AUDIO_RACK);
        helper.succeed();
    }

    /** Le condensateur polarisé vient du four à arc, les JFET du four à diffusion, et de nulle part ailleurs. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void audioPartsNeedTheirFurnace(GameTestHelper helper) {
        assertOutOfReach(helper, reachable(helper, items(ModItems.ARC_FURNACE)), ModItems.ALUMINIUM_INGOT,
                ModItems.CAPACITOR_POLARIZED);
        assertOutOfReach(helper, reachable(helper, items(ModItems.DIFFUSION_FURNACE)), ModItems.JFET_N,
                ModItems.JFET_P);
        // Plus aucune recette d'établi pour ce qui sort d'un four à diffusion ou de la chaîne du silicium.
        Set<Item> machined = items(ModItems.JFET_N, ModItems.JFET_P, ModItems.OP_AMP_AUDIO, ModItems.OTA);
        helper.assertTrue(helper.getLevel().getRecipeManager().getRecipes().stream().noneMatch(recipe ->
                        machined.contains(recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem())),
                "recette d'établi restée");
        helper.succeed();
    }

    private static Set<Item> items(ItemLike... items) {
        return Arrays.stream(items).map(ItemLike::asItem).collect(Collectors.toCollection(HashSet::new));
    }

    private static void assertReached(GameTestHelper helper, Set<Item> reached, ItemLike... wanted) {
        Set<Item> missing = items(wanted);
        missing.removeAll(reached);
        helper.assertTrue(missing.isEmpty(), "trop tôt pour : " + names(missing));
    }

    private static void assertOutOfReach(GameTestHelper helper, Set<Item> reached, ItemLike... unwanted) {
        Set<Item> early = items(unwanted);
        early.retainAll(reached);
        helper.assertTrue(early.isEmpty(), "saut d'ère : " + names(early));
    }
}
