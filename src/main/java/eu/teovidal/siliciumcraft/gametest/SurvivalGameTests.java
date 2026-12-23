package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.fabrication.Attempt;
import eu.teovidal.siliciumcraft.fabrication.Die;
import eu.teovidal.siliciumcraft.fabrication.MachineView;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.design.BlobRef;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
     * @param uses  tout ce qu'il faut avoir, machine comprise
     * @param makes ce qui en sort
     */
    private record Operation(Set<Item> uses, Set<Item> makes) {
    }

    private SurvivalGameTests() {
    }

    /** Fait tourner le vrai procédé de la machine avec ces piles ; {@code null} laisse un emplacement vide. */
    private static Operation run(MachineKind kind, ItemStack... stacks) {
        MachineView view = new MachineView() {
            @Override
            public MachineKind kind() {
                return kind;
            }

            @Override
            public ItemStack stack(int slot) {
                return slot < stacks.length && stacks[slot] != null ? stacks[slot] : ItemStack.EMPTY;
            }

            @Override
            @Nullable
            public Plan plan() {
                return null;
            }

            @Override
            @Nullable
            public Die die() {
                return null;
            }

            @Override
            public boolean isStored(BlobRef file) {
                return false;
            }

            @Override
            public int isoClass() {
                return 9;
            }

            @Override
            public RandomGenerator random() {
                return RandomGenerator.getDefault();
            }
        };
        if (!(kind.process().attempt(view) instanceof Attempt.Run work)) {
            throw new IllegalStateException(kind + " refuse " + Arrays.toString(stacks));
        }
        Set<Item> uses = Arrays.stream(stacks).filter(stack -> stack != null).map(ItemStack::getItem)
                .collect(Collectors.toCollection(HashSet::new));
        uses.add(machine(kind));
        return new Operation(uses, work.outcome().get().results().stream().map(ItemStack::getItem)
                .collect(Collectors.toSet()));
    }

    private static Item machine(MachineKind kind) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID,
                kind.getSerializedName()));
    }

    /** Opération qui demande un plan : ses vraies étapes sont dans {@link SiliconChainGameTests}. */
    private static Operation planned(MachineKind kind, List<ItemLike> uses, ItemLike... makes) {
        return new Operation(Stream.concat(uses.stream().map(ItemLike::asItem), Stream.of(machine(kind)))
                .collect(Collectors.toSet()),
                Arrays.stream(makes).map(ItemLike::asItem).collect(Collectors.toSet()));
    }

    private static ItemStack stack(ItemLike item) {
        return new ItemStack(item, 16);
    }

    private static List<Operation> operations() {
        ItemStack wire = stack(ModItems.COPPER_WIRE);
        ItemStack silicon = stack(ModItems.RAW_SILICON);
        ItemStack n = stack(Items.BONE_MEAL);
        ItemStack p = stack(Items.CLAY_BALL);
        ItemStack glass = stack(Items.GLASS_PANE);
        MachineKind furnace = MachineKind.DIFFUSION_FURNACE;
        List<Operation> all = new ArrayList<>(List.of(
                run(MachineKind.WIRE_DRAWER, stack(Items.COPPER_INGOT)),
                run(MachineKind.WIRE_DRAWER, stack(Items.COPPER_INGOT), stack(Items.PAPER)),
                run(MachineKind.COIL_WINDER, stack(Items.IRON_NUGGET), wire),
                run(MachineKind.COIL_WINDER, stack(Items.IRON_INGOT), wire, stack(Items.GOLD_NUGGET)),
                run(MachineKind.COIL_WINDER, stack(Items.IRON_INGOT), wire),
                run(MachineKind.VACUUM_PUMP, stack(Items.GLASS_BOTTLE), null, stack(Items.IRON_NUGGET),
                        stack(Items.CHARCOAL), wire),
                run(MachineKind.VACUUM_PUMP, stack(Items.GLASS_BOTTLE), stack(ModItems.TUBE_GRID),
                        stack(Items.IRON_NUGGET), stack(Items.CHARCOAL), wire),
                run(MachineKind.ARC_FURNACE, stack(Items.QUARTZ), stack(Items.COAL)),
                run(furnace, n, p, n, silicon, wire), run(furnace, p, n, p, silicon, wire),
                run(MachineKind.CRYSTAL_PULLER, silicon, p),
                run(MachineKind.CRYSTAL_PULLER, stack(ModItems.SILICON_INGOT)),
                run(MachineKind.WAFER_SAW, stack(ModItems.SILICON_INGOT)),
                run(MachineKind.LAMINATING_PRESS, stack(ModItems.LAMINATE), stack(Items.COPPER_INGOT))));
        // Les autres empilements : toutes les combinaisons de couches que le four accepte.
        List<ItemStack> layers = Arrays.asList(null, n, p, glass, stack(Items.GLOWSTONE_DUST));
        for (ItemStack top : layers) {
            for (ItemStack middle : layers) {
                for (ItemStack bottom : layers) {
                    try {
                        all.add(run(furnace, top, middle, bottom, silicon, wire));
                    } catch (IllegalStateException unknownStack) {
                        // Cet empilement ne donne rien.
                    }
                }
            }
        }
        all.add(planned(MachineKind.ETCHING_STATION,
                List.of(ModItems.COPPER_CLAD, ModItems.SCHEMATIC_PLAN), ModItems.ETCHED_BOARD));
        all.add(planned(MachineKind.CNC_DRILL, List.of(ModItems.ETCHED_BOARD), ModItems.DRILLED_BOARD));
        all.add(planned(MachineKind.SOLDERING_STATION,
                List.of(ModItems.DRILLED_BOARD, ModItems.SCHEMATIC_PLAN, ModItems.RESISTOR), ModItems.PCB));
        all.add(planned(MachineKind.CONTACT_ALIGNER,
                List.of(ModItems.MASK_BLANK, ModItems.MACRO_PLAN), ModItems.MASK_SET));
        // Un plan de puce tout fait reste vierge tant qu'aucune porte n'est inventée : il faut des transistors.
        all.add(planned(MachineKind.CHIP_TESTER, List.of(ModItems.WAFER, ModItems.MASK_SET, ModItems.PHOTORESIST,
                ModItems.PROCESS_STATION, ModItems.CONTACT_ALIGNER, ModItems.PROCESS_GAS, ModItems.TEST_BENCH,
                ModItems.NMOS, ModItems.PMOS, ModItems.DIP_PACKAGE), ModItems.CHIP, ModItems.SILICON_SCRAP));
        all.add(planned(MachineKind.CHIP_TESTER, List.of(ModItems.CHIP, ModItems.NPN),
                ModItems.REGULATOR, ModItems.OP_AMP));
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
            operations.stream().filter(operation -> known.containsAll(operation.uses()))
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

    private static Set<Item> reachable(GameTestHelper helper, Set<Item> forbidden) {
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
                ModItems.PROCESS_STATION, ModItems.CHIP_TESTER, ModItems.CHIP);
        helper.succeed();
    }

    /** Une première puce ne demande aucune puce ; les outils du processeur, si. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void theFirstChipNeedsNoChip(GameTestHelper helper) {
        Set<Item> reached = reachable(helper, items(ModItems.CHIP, ModItems.REGULATOR, ModItems.OP_AMP));
        assertReached(helper, reached, ModItems.CHIP_TESTER, ModItems.WAFER, ModItems.WAFER_STEPPER,
                ModItems.MASK_SET, ModItems.CLEAN_ROOM_FILTER, ModItems.SILICON_SCRAP);
        assertOutOfReach(helper, reached, ModItems.EXCIMER_SCANNER, ModItems.ROM_BURNER,
                ModItems.CERTIFICATION_BENCH);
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
