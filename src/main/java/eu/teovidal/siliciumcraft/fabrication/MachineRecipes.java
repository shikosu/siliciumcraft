package eu.teovidal.siliciumcraft.fabrication;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.stream.StreamSupport;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe.Input;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.item.WaferItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Tout ce que savent faire les machines, pour un livre de recettes. Leurs procédés sont du code, pas des
 * fichiers JSON : aucun autre mod ne peut les deviner.
 *
 * <p>On ne recopie pas les quantités ici. On pose des piles pleines dans une machine fictive, on lance le
 * <b>vrai</b> procédé, et on note ce qu'il consomme et ce qu'il rend : la fiche suit donc le code.
 * Quelques fiches sont écrites à la main ({@link #planned}), car elles dépendent du plan du joueur : la gravure,
 * le perçage, la soudure, et le test d'une puce qu'il a dessinée ; ou parce que la machine avance pièce par
 * pièce, comme l'embobineuse.
 */
public final class MachineRecipes {

    public static final String LAYER_KEY = "recipe.siliciumcraft.layer";
    public static final String YIELD_KEY = "recipe.siliciumcraft.yield";
    public static final String BOARD_PARTS_KEY = "recipe.siliciumcraft.board_parts";
    public static final String LOGIC_CHIP_KEY = "recipe.siliciumcraft.logic_chip";

    /** Empreinte et programme de démonstration : seule leur présence compte. */
    static final String EXAMPLE_HASH = "0".repeat(64);
    private static final int EXAMPLE_PROGRAM_BYTES = 4;
    /** Classe ISO de l'air libre. */
    private static final int OUTDOOR_ISO = 9;

    private MachineRecipes() {
        // Classe utilitaire : pas d'instance.
    }

    /** Machine fictive : des piles, et un hasard qui réussit toujours. */
    private record Bench(MachineKind kind, List<ItemStack> stacks) implements MachineView {

        @Override
        public ItemStack stack(int slot) {
            return slot < stacks.size() ? stacks.get(slot) : ItemStack.EMPTY;
        }

        @Override
        @Nullable
        public Plan plan() {
            return null;
        }

        @Override
        @Nullable
        public Die die() {
            return Die.read(stack(MachineKind.SECOND_SLOT));
        }

        @Override
        public boolean isStored(BlobRef file) {
            return true;
        }

        @Override
        public int isoClass() {
            return OUTDOOR_ISO;
        }

        /** Tire toujours 0, le plus favorable : toutes les puces d'un wafer sont bonnes. */
        @Override
        public RandomGenerator random() {
            return () -> 0L;
        }
    }

    /** @return la réponse du vrai procédé de cette machine, posée à l'air libre avec ces piles */
    public static Attempt attempt(MachineKind kind, List<ItemStack> stacks) {
        return kind.process().attempt(new Bench(kind, stacks));
    }

    /**
     * Fait tourner le procédé avec ces piles.
     *
     * @param slots piles possibles de chaque emplacement ; la première sert à l'essai
     * @return la fiche ; vide si la machine refuse, ce qui n'arrive que si un datapack a vidé un tag
     */
    private static Optional<MachineRecipe> tryOut(String name, MachineKind kind, List<List<ItemStack>> slots) {
        List<ItemStack> stacks = slots.stream().map(choices -> choices.isEmpty() ? ItemStack.EMPTY
                : choices.getFirst().copyWithCount(choices.getFirst().getMaxStackSize())).toList();
        String id = kind.getSerializedName() + "/" + name;
        if (!(attempt(kind, stacks) instanceof Attempt.Run run)) {
            SiliciumCraft.LOGGER.warn("Livre de recettes : {} refuse {}", id, stacks);
            return Optional.empty();
        }
        Map<Integer, Integer> uses = run.outcome().get().uses();
        List<Input> inputs = new ArrayList<>();
        for (int slot = 0; slot < slots.size(); slot++) {
            int count = uses.getOrDefault(slot, 0);
            inputs.add(new Input(slots.get(slot).stream().map(stack -> stack.copyWithCount(Math.max(1, count)))
                    .toList(), count == 0 && !slots.get(slot).isEmpty()));
        }
        return Optional.of(new MachineRecipe(id, kind, inputs, run.largest(), run.ticks(), false,
                Optional.empty()));
    }

    /** Liste en cours de construction. */
    private static final class Book {

        private final List<MachineRecipe> recipes = new ArrayList<>();

        @SafeVarargs
        final void add(MachineKind kind, String name, List<ItemStack>... slots) {
            tryOut(name, kind, Arrays.asList(slots)).ifPresent(recipes::add);
        }

        void add(MachineKind kind, String name, Component note, List<List<ItemStack>> slots) {
            tryOut(name, kind, slots).map(recipe -> recipe.withNote(note)).ifPresent(recipes::add);
        }
    }

    // ---- Piles ------------------------------------------------------------------------

    private static final List<ItemStack> NOTHING = List.of();

    private static List<ItemStack> of(ItemLike... items) {
        return Arrays.stream(items).map(ItemStack::new).toList();
    }

    private static List<ItemStack> of(TagKey<Item> tag) {
        return StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)
                .map(Holder::value).map(ItemStack::new).toList();
    }

    private static ItemStack wafer(Lithography tier, DesignRef design, int stepsDone, boolean exposed) {
        ItemStack wafer = ModItems.WAFER.toStack();
        wafer.set(ModDataComponents.WAFER, new WaferState(Optional.of(new MaskSet(design, tier)), stepsDone,
                exposed, ChipYield.NEW_WAFER_DEFECTS));
        return wafer;
    }

    private static ItemStack blankWafer() {
        ItemStack wafer = ModItems.WAFER.toStack();
        wafer.set(ModDataComponents.WAFER, WaferState.blank(ChipYield.NEW_WAFER_DEFECTS));
        return wafer;
    }

    // ---- Fabrications -----------------------------------------------------------------

    /** @return toutes les fabrications, machine par machine ; à demander une fois les tags chargés */
    public static List<MachineRecipe> all() {
        Book book = new Book();
        addMetalWork(book);
        addDiffusion(book);
        addBoards(book);
        addSilicon(book);
        for (Lithography tier : Lithography.values()) {
            addLithography(book, tier);
        }
        addRom(book);
        return List.copyOf(book.recipes);
    }

    private static void addMetalWork(Book book) {
        List<ItemStack> wire = of(ModItems.COPPER_WIRE);
        List<ItemStack> copper = of(Tags.Items.INGOTS_COPPER);
        book.add(MachineKind.WIRE_DRAWER, "copper_wire", copper);
        book.add(MachineKind.WIRE_DRAWER, "power_cable", copper, of(Items.PAPER));

        List<ItemStack> iron = of(Tags.Items.INGOTS_IRON);
        book.add(MachineKind.COIL_WINDER, "inductor", of(Tags.Items.NUGGETS_IRON), wire);
        book.add(MachineKind.COIL_WINDER, "relay", iron, wire, of(Tags.Items.NUGGETS_GOLD));
        book.add(MachineKind.COIL_WINDER, "transformer", iron, wire);

        List<ItemStack> bulb = of(Items.GLASS_BOTTLE);
        List<ItemStack> anode = of(Tags.Items.NUGGETS_IRON);
        List<ItemStack> filament = of(ItemTags.COALS);
        book.add(MachineKind.VACUUM_PUMP, "vacuum_diode", bulb, NOTHING, anode, filament, wire);
        book.add(MachineKind.VACUUM_PUMP, "triode", bulb, of(ModItems.TUBE_GRID), anode, filament, wire);
    }

    /** Tous les empilements qui donnent quelque chose, sans en tenir la liste ici. */
    private static void addDiffusion(Book book) {
        DiffusionStack.Layer[] layers = DiffusionStack.Layer.values();
        for (DiffusionStack.Layer top : layers) {
            for (DiffusionStack.Layer middle : layers) {
                for (DiffusionStack.Layer bottom : layers) {
                    DiffusionStack.product(top, middle, bottom).ifPresent(product ->
                            book.add(MachineKind.DIFFUSION_FURNACE, product, layer(top), layer(middle),
                                    layer(bottom), of(ModItems.RAW_SILICON), of(ModItems.COPPER_WIRE)));
                }
            }
        }
    }

    private static List<ItemStack> layer(DiffusionStack.Layer layer) {
        return switch (layer) {
            case N -> of(ModTags.N_DOPANTS);
            case P -> of(ModTags.P_DOPANTS);
            case OXIDE -> of(Tags.Items.GLASS_PANES);
            case PHOSPHOR -> of(Tags.Items.DUSTS_GLOWSTONE);
            case NONE -> NOTHING;
        };
    }

    /** La presse, puis les trois machines qui suivent le plan du joueur. */
    private static void addBoards(Book book) {
        book.add(MachineKind.LAMINATING_PRESS, "copper_clad", of(ModItems.LAMINATE), of(Tags.Items.INGOTS_COPPER));
        book.add(MachineKind.LAMINATING_PRESS, "copper_clad_panel", of(ModItems.LAMINATE_PANEL),
                of(Tags.Items.INGOTS_COPPER));
        Input plan = new Input(of(ModItems.SCHEMATIC_PLAN, ModItems.LOGIC_PLAN), true);
        book.recipes.add(planned(MachineKind.ETCHING_STATION, "etched_board", false,
                List.of(once(ModItems.COPPER_CLAD), plan), of(ModItems.ETCHED_BOARD)));
        book.recipes.add(planned(MachineKind.CNC_DRILL, "drilled_board", false,
                List.of(once(ModItems.ETCHED_BOARD)), of(ModItems.DRILLED_BOARD)));
        book.recipes.add(planned(MachineKind.ETCHING_STATION, "etched_panel", false,
                List.of(once(ModItems.COPPER_CLAD_PANEL), plan), of(ModItems.ETCHED_PANEL)));
        book.recipes.add(planned(MachineKind.ETCHING_STATION, "stencil", false,
                List.of(new Input(of(Tags.Items.INGOTS_IRON), false), plan), of(ModItems.STENCIL)));
        book.recipes.add(planned(MachineKind.CNC_DRILL, "drilled_panel", false,
                List.of(once(ModItems.ETCHED_PANEL)), of(ModItems.DRILLED_PANEL)));
        ModItems.components().stream().filter(item -> !Mounting.isThroughHole(item.getId().getPath()))
                .forEach(item -> book.recipes.add(reel(item.get())));
        List<ItemStack> parts = new ArrayList<>(ModItems.components().stream().map(item -> item.toStack()).toList());
        MacroSamples.all().stream().filter(spec -> !spec.kind().isAnalog())
                .forEach(spec -> parts.addAll(MacroSamples.chips(spec)));
        parts.addAll(of(ModItems.CHIP));
        book.recipes.add(planned(MachineKind.SOLDERING_STATION, "pcb", true,
                List.of(once(ModItems.DRILLED_BOARD), plan, new Input(parts, false)), of(ModItems.PCB))
                .withNote(Component.translatable(BOARD_PARTS_KEY)));
    }

    /** Quatre piles de composants remplissent une bobine. */
    private static MachineRecipe reel(Item item) {
        List<Input> inputs = new ArrayList<>(List.of(once(ModItems.EMPTY_REEL)));
        int stack = item.getDefaultMaxStackSize();
        for (int left = ReelContent.CAPACITY; left > 0; left -= stack) {
            inputs.add(new Input(List.of(new ItemStack(item, Math.min(left, stack))), false));
        }
        return planned(MachineKind.REEL_WINDER, BuiltInRegistries.ITEM.getKey(item).getPath(), false, inputs,
                List.of(ComponentReelItem.of(new ReelContent(item, ReelContent.CAPACITY))));
    }

    private static Input once(ItemLike item) {
        return new Input(of(item), false);
    }

    /** Fiche écrite à la main : ce travail dépend du plan du joueur, on ne peut pas l'essayer d'avance. */
    private static MachineRecipe planned(MachineKind kind, String name, boolean atLeast, List<Input> inputs,
                                         List<ItemStack> results) {
        return new MachineRecipe(kind.getSerializedName() + "/" + name, kind, inputs, results,
                kind.durationTicks(), atLeast, Optional.empty());
    }

    private static void addSilicon(Book book) {
        book.add(MachineKind.ARC_FURNACE, "raw_silicon", of(Tags.Items.GEMS_QUARTZ), of(ItemTags.COALS));
        book.add(MachineKind.ARC_FURNACE, "aluminium_ingot", of(Items.CLAY_BALL), of(ItemTags.COALS));
        book.add(MachineKind.CRYSTAL_PULLER, "silicon_ingot", of(ModItems.RAW_SILICON), of(ModTags.P_DOPANTS));
        book.add(MachineKind.CRYSTAL_PULLER, "refined_silicon_ingot", of(ModItems.SILICON_INGOT));
        book.add(MachineKind.WAFER_SAW, "wafer", of(ModItems.SILICON_INGOT));
        book.add(MachineKind.WAFER_SAW, "refined_wafer", of(ModItems.REFINED_SILICON_INGOT));
    }

    /** Masques, puis une insolation et un procédé par couche, puis le test. */
    private static void addLithography(Book book, Lithography tier) {
        MachineKind machine = Arrays.stream(MachineKind.values())
                .filter(kind -> kind.tier().equals(Optional.of(tier))).findFirst().orElseThrow();
        String prefix = tier.name().toLowerCase(Locale.ROOT);
        List<ItemStack> plans = new ArrayList<>(
                MacroSamples.all().stream().map(MacroSamples::plan).toList());
        plans.addAll(of(ModItems.LOGIC_PLAN));
        // Des masques sans nom : la fiche vaut pour tous les plans.
        DesignRef anyDesign = new DesignRef("", EXAMPLE_HASH);
        ItemStack masks = ModItems.MASK_SET.toStack();
        masks.set(ModDataComponents.MASKS, new MaskSet(anyDesign, tier));
        tryOut(prefix + "_masks", machine, List.of(of(ModItems.MASK_BLANK), plans))
                .map(recipe -> new MachineRecipe(recipe.name(), machine, recipe.inputs(), List.of(masks),
                        recipe.ticks(), recipe.atLeast(), recipe.note()))
                .ifPresent(book.recipes::add);

        List<ProcessStep> steps = tier.steps();
        for (int done = 0; done < steps.size(); done++) {
            Component layer = Component.translatable(LAYER_KEY, done + 1, steps.size(),
                    Component.translatable(WaferItem.stepKey(steps.get(done))));
            ItemStack before = done == 0 ? blankWafer() : wafer(tier, anyDesign, done, false);
            book.add(machine, prefix + "_exposure_" + (done + 1), layer,
                    List.of(List.of(before), List.of(masks), of(ModItems.PHOTORESIST)));
            book.add(MachineKind.PROCESS_STATION, prefix + "_layer_" + (done + 1), layer,
                    List.of(List.of(wafer(tier, anyDesign, done, true)), material(steps.get(done).material())));
        }
        for (MacroSpec spec : MacroSamples.all()) {
            DesignRef design = new DesignRef(spec.kind().name(), spec.die(tier).fingerprint());
            List<ItemStack> boxes = spec.die(tier).fitsDip() ? of(ModItems.DIP_PACKAGE, ModItems.QFP_PACKAGE)
                    : of(ModItems.QFP_PACKAGE);
            book.add(MachineKind.CHIP_TESTER, prefix + "_" + spec.kind().name().toLowerCase(Locale.ROOT),
                    Component.translatable(YIELD_KEY),
                    List.of(List.of(wafer(tier, design, steps.size(), false)), List.of(MacroSamples.plan(spec)),
                            boxes));
        }
        // La puce que le joueur a dessinée : son nombre et son boîtier dépendent de la taille du circuit.
        book.recipes.add(planned(MachineKind.CHIP_TESTER, prefix + "_logic", true,
                List.of(new Input(List.of(wafer(tier, anyDesign, steps.size(), false)), false),
                        new Input(of(ModItems.LOGIC_PLAN), true),
                        new Input(of(ModItems.DIP_PACKAGE, ModItems.QFP_PACKAGE), false)),
                of(ModItems.CHIP, ModItems.SILICON_SCRAP)).withNote(Component.translatable(LOGIC_CHIP_KEY)));
    }

    private static List<ItemStack> material(ProcessStep.Material material) {
        return switch (material) {
            case GAS -> of(ModItems.PROCESS_GAS);
            case N_DOPANT -> of(ModTags.N_DOPANTS);
            case P_DOPANT -> of(ModTags.P_DOPANTS);
            case METAL -> of(ModItems.COPPER_WIRE);
        };
    }

    private static void addRom(Book book) {
        ItemStack chip = MacroSamples.chip(MacroSpec.memory(MacroKind.ROM), Lithography.T1);
        ItemStack card = CardStacks.mount(ModItems.ROM_CARD.toStack(), List.of(chip, chip, chip, chip));
        ItemStack tape = ModItems.PROGRAM_TAPE.toStack();
        tape.set(ModDataComponents.PROGRAM, new BlobRef(EXAMPLE_HASH, EXAMPLE_PROGRAM_BYTES, ""));
        book.add(MachineKind.ROM_BURNER, "rom_card", List.of(card), List.of(tape));
    }
}
