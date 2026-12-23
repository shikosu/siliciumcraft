package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Banc d'invention : composants exigés mais gardés, et fiche qu'on n'use pas en l'apprenant. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class BenchGameTests {

    @GameTest(template = GridTestKit.EMPTY)
    public static void everyCircuitKindHasItem(GameTestHelper helper) {
        ComponentCatalog.all().stream().filter(kind -> kind.role() == ComponentKind.Role.CIRCUIT)
                .forEach(kind -> {
                    Item item = ModItems.forComponent(kind.id()).orElse(null);
                    helper.assertTrue(item != null
                            && BuiltInRegistries.ITEM.getKey(item).getPath().equals(kind.id()),
                            "pas d'item pour " + kind.id());
                });
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void benchNeedsPartsAndKeepsThem(GameTestHelper helper) {
        @SuppressWarnings("removal") // seul moyen d'avoir un ServerPlayer connu du serveur
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setGameMode(GameType.SURVIVAL);
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, cmosInverter());
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        Bom bom = new Bom(Map.of("nmos", 1, "pmos", 1));

        // Un seul des deux transistors : le banc refuse tout de suite.
        player.getInventory().add(new ItemStack(ModItems.NMOS.get()));
        BenchService.start(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai lancé sans composants");

        player.getInventory().add(new ItemStack(ModItems.PMOS.get()));
        BenchService.start(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(BenchService.QUEUE.isBusy(player), "essai non lancé");

        Invention[] first = new Invention[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    List<Invention> known = player.getData(ModAttachments.INVENTIONS).list();
                    helper.assertTrue(known.size() == 1 && known.getFirst().bom().equals(bom),
                            "invention : " + known);
                    helper.assertTrue(player.getInventory().countItem(ModItems.NMOS.get()) == 1
                            && player.getInventory().countItem(ModItems.PMOS.get()) == 1, "composants consommés");
                    first[0] = known.getFirst();
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "gate"), "progrès « gate » manquant");
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "memory"),
                            "un inverseur n'est pas une mémoire");

                    // Invention d'avant la nomenclature : repasser au banc la complète.
                    Invention old = new Invention(first[0].id(), first[0].name(), first[0].inventor(),
                            first[0].result(), Bom.EMPTY);
                    player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(old));
                    BenchService.start(player, InteractionHand.MAIN_HAND);
                })
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    List<Invention> known = player.getData(ModAttachments.INVENTIONS).list();
                    helper.assertTrue(known.equals(List.of(first[0])), "non complétée : " + known);

                    // Apprendre la fiche la laisse en main.
                    player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY);
                    ItemStack sheet = ModItems.INVENTION_SHEET.toStack();
                    sheet.set(ModDataComponents.INVENTION, first[0]);
                    player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
                    sheet.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                    helper.assertTrue(player.getData(ModAttachments.INVENTIONS).contains(first[0].id()),
                            "non apprise");
                    helper.assertTrue(player.getMainHandItem().is(ModItems.INVENTION_SHEET)
                            && player.getMainHandItem().getCount() == 1, "fiche consommée");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Inverseur CMOS : PMOS vers VCC, NMOS vers la masse, grilles sur A, drains sur Y. */
    private static SchematicDesign cmosInverter() {
        return SchematicDesign.EMPTY.withName("NOT")
                .withParts(List.of(part("pmos", 0, 0, "M1"), part("nmos", 0, 6, "M2"),
                        part("supply", 1, -2, "VCC1"), part("ground", 1, 8, "GND1"),
                        part("input", -2, 3, "A"), part("output", 1, 3, "Y")))
                .withWires(List.of(new WireSegment(-2, 0, -2, 3), new WireSegment(-2, 3, -2, 6),
                        new WireSegment(1, 2, 1, 3), new WireSegment(1, 3, 1, 4)));
    }

    private static Part part(String kind, int x, int y, String ref) {
        return new Part(kind, x, y, Orientation.R0, ref, Map.of());
    }
}
