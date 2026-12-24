package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Fabrication d'un composant en série : des matières et une bobine vide donnent une bobine pleine.
 *
 * @param line      la ligne qui le fabrique
 * @param product   le composant
 * @param materials ce qu'il faut pour une bobine, le support d'abord s'il en a un
 */
public record SeriesRecipe(AssemblyKind line, Item product, List<Material> materials) {

    /** Modèles que suit une ligne, et matières qu'elle garde. */
    public static final int COLUMNS = 9;

    private static final Material COPPER_2 = tag(Tags.Items.INGOTS_COPPER, 2);
    private static final Material COPPER_4 = tag(Tags.Items.INGOTS_COPPER, 4);
    /** Résine du boîtier moulé. */
    private static final Material RESIN = item(Items.DRIED_KELP, 4);
    private static final Material SILICON = new Material(SeriesRecipe::isBlankWafer,
            () -> List.of(ModItems.WAFER.toStack()), 1);
    /** Oxyde de grille. */
    private static final Material OXIDE = tag(Tags.Items.GLASS_PANES, 2);

    /**
     * Une matière et sa quantité.
     *
     * @param test    reconnaît la matière
     * @param choices les objets qui conviennent, pour l'affichage
     */
    public record Material(Predicate<ItemStack> test, Supplier<List<ItemStack>> choices, int count) {
    }

    /** L'argile donne la céramique (alumine) : le support, ou le diélectrique d'un condensateur. */
    private static final List<SeriesRecipe> ALL = List.of(
            passive(ModItems.RESISTOR, clay(4), tag(ItemTags.COALS, 2), COPPER_2),
            passive(ModItems.CAPACITOR, clay(8), COPPER_4),
            passive(ModItems.CAPACITOR_HV, clay(16), COPPER_4),
            passive(ModItems.INDUCTOR, clay(4), tag(Tags.Items.INGOTS_IRON, 4), COPPER_4), // ferrite
            passive(ModItems.POTENTIOMETER, clay(4), tag(ItemTags.COALS, 4), COPPER_4),
            passive(ModItems.SWITCH, clay(4), tag(Tags.Items.INGOTS_IRON, 2), COPPER_4),
            passive(ModItems.BUZZER, clay(4), tag(Tags.Items.GEMS_QUARTZ, 8), COPPER_4), // piézoélectrique
            passive(ModItems.QUARTZ_CRYSTAL, clay(4), tag(Tags.Items.GEMS_QUARTZ, 16), COPPER_2),
            discrete(ModItems.DIODE, nDopant(2), pDopant(2), COPPER_2, RESIN),
            discrete(ModItems.ZENER, nDopant(4), pDopant(4), COPPER_2, RESIN), // plus dopée, elle claque plus tôt
            discrete(ModItems.LED, nDopant(2), pDopant(2), tag(Tags.Items.DUSTS_GLOWSTONE, 4), COPPER_2,
                    tag(Tags.Items.GLASS_PANES, 4)), // boîtier transparent
            discrete(ModItems.NPN, nDopant(4), pDopant(2), COPPER_4, RESIN),
            discrete(ModItems.PNP, nDopant(2), pDopant(4), COPPER_4, RESIN),
            discrete(ModItems.NMOS, nDopant(4), pDopant(2), OXIDE, COPPER_4, RESIN),
            discrete(ModItems.PMOS, nDopant(2), pDopant(4), OXIDE, COPPER_4, RESIN));

    public static List<SeriesRecipe> all() {
        return ALL;
    }

    /** @return la fabrication de ce composant par cette ligne */
    public static Optional<SeriesRecipe> of(AssemblyKind line, ItemStack product) {
        return ALL.stream().filter(recipe -> recipe.line == line && product.is(recipe.product)).findFirst();
    }

    /** @return vrai pour le support de cette ligne : la céramique, ou une tranche de silicium vierge */
    public static boolean isBase(AssemblyKind line, ItemStack stack) {
        return line == AssemblyKind.PASSIVES_LINE ? stack.is(Items.CLAY_BALL) : isBlankWafer(stack);
    }

    /** @return vrai si une des fabrications de cette ligne prend cette matière, support compris */
    public static boolean isMaterial(AssemblyKind line, ItemStack stack) {
        return ALL.stream().filter(recipe -> recipe.line == line).flatMap(recipe -> recipe.materials.stream())
                .anyMatch(material -> material.test.test(stack));
    }

    /** Une tranche entamée porte des puces : elle n'est plus une matière. */
    private static boolean isBlankWafer(ItemStack stack) {
        WaferState state = stack.get(ModDataComponents.WAFER);
        return state != null && state.masks().isEmpty();
    }

    private static SeriesRecipe passive(ItemLike product, Material... materials) {
        return new SeriesRecipe(AssemblyKind.PASSIVES_LINE, product.asItem(), List.of(materials));
    }

    private static SeriesRecipe discrete(ItemLike product, Material... others) {
        List<Material> materials = Stream.concat(Stream.of(SILICON), Stream.of(others)).toList();
        return new SeriesRecipe(AssemblyKind.DISCRETES_LINE, product.asItem(), materials);
    }

    private static Material clay(int count) {
        return item(Items.CLAY_BALL, count);
    }

    private static Material nDopant(int count) {
        return tag(ModTags.N_DOPANTS, count);
    }

    private static Material pDopant(int count) {
        return tag(ModTags.P_DOPANTS, count);
    }

    private static Material item(Item item, int count) {
        return new Material(stack -> stack.is(item), () -> List.of(new ItemStack(item, count)), count);
    }

    /** Les tags se relisent à chaque fois : un pack de données peut les changer en cours de partie. */
    private static Material tag(TagKey<Item> tag, int count) {
        return new Material(stack -> stack.is(tag),
                () -> StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)
                        .map(item -> new ItemStack(item, count)).toList(), count);
    }
}
