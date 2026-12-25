package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Banc audio : un plan de technologie Audio donne une fiche qui décrit le module. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class AudioBenchGameTests {

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void audioPlanGivesAModuleSheet(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setGameMode(GameType.SURVIVAL);
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, lowPass());
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);

        BenchService.start(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai lancé sans composants");

        Bom bom = Bom.of(lowPass());
        bom.counts().forEach((kind, count) -> player.getInventory()
                .add(new ItemStack(ModItems.forComponent(kind).orElseThrow(), count)));
        BenchService.start(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(BenchService.QUEUE.isBusy(player), "essai non lancé");
        helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_module"), "progrès avant la réponse du banc");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    ItemStack sheet = player.getInventory().items.stream()
                            .filter(stack -> stack.has(ModDataComponents.AUDIO_INVENTION)).findFirst()
                            .orElse(ItemStack.EMPTY);
                    helper.assertTrue(sheet.is(ModItems.INVENTION_SHEET)
                            && !sheet.has(ModDataComponents.INVENTION), "pas de fiche audio");
                    AudioInvention invention = sheet.get(ModDataComponents.AUDIO_INVENTION);
                    helper.assertTrue(invention.module() instanceof AudioModule.Filter filter
                            && filter.kind() == AudioModule.Filter.Kind.LOW_PASS, "module : " + invention.module());
                    helper.assertTrue(invention.design().equals(lowPass()), "schéma : " + invention.design());
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_module"), "module sans progrès");
                    helper.assertTrue(player.getData(ModAttachments.INVENTIONS).list().isEmpty(),
                            "un module n'est pas une porte apprise");
                    bom.counts().forEach((kind, count) -> helper.assertTrue(player.getInventory()
                            .countItem(ModItems.forComponent(kind).orElseThrow()) == count, "composants consommés"));

                    // La relire la laisse en main.
                    player.setItemInHand(InteractionHand.MAIN_HAND, sheet.copy());
                    player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                    helper.assertTrue(player.getMainHandItem().getCount() == 1, "fiche consommée");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** En créatif, l'inventaire annonce avoir pris un objet même sans place : la fiche doit tomber au sol. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void aFullCreativeInventoryDropsTheSheet(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setGameMode(GameType.CREATIVE);
        player.getInventory().items.replaceAll(slot -> new ItemStack(Items.STICK, 64));
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, lowPass());
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        BenchService.start(player, InteractionHand.MAIN_HAND);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            player.getBoundingBox().inflate(3.0),
                            item -> item.getItem().has(ModDataComponents.AUDIO_INVENTION));
                    helper.assertTrue(dropped.size() == 1, "fiches au sol : " + dropped.size());
                    dropped.getFirst().discard();
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Un plan que le banc refuse ne donne ni fiche ni progrès. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void aRefusedPlanEarnsNothing(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setGameMode(GameType.CREATIVE);
        SchematicDesign design = lowPass();
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        // Sans son jack de sortie, ce n'est plus un module.
        plan.set(ModDataComponents.SCHEMATIC, design.withParts(design.parts().stream()
                .filter(part -> !part.ref().equals("J2")).toList()));
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        BenchService.start(player, InteractionHand.MAIN_HAND);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_module"), "progrès sans module");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Une porte qui passe par un condensateur donne un claquement : c'est une percussion, qu'un rack accepte. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 2400)
    public static void aGateToAudioPlanGivesAPercussion(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setGameMode(GameType.CREATIVE);
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, click());
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        BenchService.start(player, InteractionHand.MAIN_HAND);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai en cours"))
                .thenExecute(() -> {
                    AudioInvention invention = player.getInventory().items.stream()
                            .filter(stack -> stack.has(ModDataComponents.AUDIO_INVENTION)).findFirst()
                            .orElseThrow(() -> new GameTestAssertException("pas de fiche audio"))
                            .get(ModDataComponents.AUDIO_INVENTION);
                    helper.assertTrue(invention.module() instanceof AudioModule.Percussion percussion
                            && percussion.hits().size() == 1, "module : " + invention.module());
                    // La fiche survit à une sauvegarde : ses points tiennent dans un tableau d'entiers.
                    Tag saved = AudioInvention.CODEC.encodeStart(NbtOps.INSTANCE, invention).getOrThrow();
                    helper.assertTrue(AudioInvention.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(invention),
                            "fiche changée par la sauvegarde");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Passe-bas RC entre deux jacks audio : 1 kΩ et 100 nF. */
    private static SchematicDesign lowPass() {
        return twoParts(JackSignal.AUDIO, part("resistor", 6, -1, "R1", Map.of("ohms", 1.0e3)),
                part("capacitor", 12, -1, "C1", Map.of("farads", 1.0e-7)));
    }

    /** Dérivateur CR, de la porte à l'audio : 100 nF et 10 kΩ, soit 1,1 ms avec le jack. */
    private static SchematicDesign click() {
        return twoParts(JackSignal.GATE, part("capacitor", 6, -1, "C1", Map.of("farads", 1.0e-7)),
                part("resistor", 12, -1, "R1", Map.of("ohms", 1.0e4)));
    }

    /** Un composant de l'entrée vers la sortie audio, un autre de la sortie à la masse. */
    private static SchematicDesign twoParts(JackSignal signal, Part series, Part shunt) {
        Map<String, Double> input = Map.of("jack_input", 1.0, "jack_signal", (double) signal.ordinal());
        Map<String, Double> output = Map.of("jack_signal", (double) JackSignal.AUDIO.ordinal());
        return new SchematicDesign("RC", "AUDIO", List.of(
                new Part("jack", 0, 0, Orientation.R0, "J1", input), part("ground", -2, 1, "GND1", Map.of()),
                series, shunt, part("ground", 14, -1, "GND2", Map.of()),
                part("jack", 12, 4, "J2", output), part("ground", 10, 5, "GND3", Map.of())),
                List.of(new WireSegment(-2, -1, 4, -1), new WireSegment(8, -1, 10, -1),
                        new WireSegment(10, -1, 10, 3)), List.of());
    }

    private static Part part(String kind, int x, int y, String ref, Map<String, Double> values) {
        return new Part(kind, x, y, Orientation.R0, ref, values);
    }
}
