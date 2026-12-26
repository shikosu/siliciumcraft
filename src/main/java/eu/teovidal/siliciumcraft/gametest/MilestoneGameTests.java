package eu.teovidal.siliciumcraft.gametest;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.MacroPlans;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.progression.MilestoneTrigger;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Progrès : l'arbre se charge, et les blocs récompensent les joueurs proches. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class MilestoneGameTests {

    private static final BlockPos BLOCK = new BlockPos(5, 1, 3);

    /**
     * Les cartes des tests voisins, même terminés, tournent encore à moins de 32 blocs. Un test qui vérifie
     * qu'un progrès manque se place au-dessus d'elles, hors de portée, et seul dans son lot.
     */
    private static final BlockPos ALONE = BLOCK.above(40);

    private MilestoneGameTests() {
    }

    /** @return vrai si ce joueur a obtenu ce progrès du mod */
    static boolean hasDone(ServerPlayer player, String name) {
        AdvancementHolder advancement = player.server.getAdvancements().get(
                ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, name));
        if (advancement == null) {
            throw new IllegalStateException("Progrès absent : " + name);
        }
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /** Donne ce progrès du mod à ce joueur, comme s'il l'avait obtenu. */
    static void award(ServerPlayer player, String name) {
        AdvancementHolder advancement = player.server.getAdvancements().get(
                ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, name));
        player.getAdvancements().getOrStartProgress(advancement).getRemainingCriteria()
                .forEach(criterion -> player.getAdvancements().award(advancement, criterion));
    }

    static ServerPlayer playerAt(GameTestHelper helper, Vec3 position) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setPos(helper.absoluteVec(position));
        return player;
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void everyMilestoneLeadsToAnAdvancement(GameTestHelper helper) {
        Set<Milestone> unused = EnumSet.allOf(Milestone.class);
        helper.getLevel().getServer().getAdvancements().getAllAdvancements().stream()
                .flatMap(advancement -> advancement.value().criteria().values().stream())
                .forEach(criterion -> {
                    if (criterion.triggerInstance() instanceof MilestoneTrigger.Instance instance) {
                        unused.remove(instance.milestone());
                    }
                });
        helper.assertTrue(unused.isEmpty(), "étapes sans progrès : " + unused);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void holdingAnItemCounts(GameTestHelper helper) {
        ServerPlayer player = playerAt(helper, BLOCK.getCenter());
        player.getInventory().add(new ItemStack(ModItems.PMOS.get()));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(hasDone(player, "transistor"), "transistor ignoré"))
                .thenExecute(() -> {
                    helper.assertTrue(!hasDone(player, "relay"), "relais jamais fabriqué");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Une carte qui démarre, puis dont un composant grille : seul le joueur proche l'a vue. */
    @GameTest(template = GridTestKit.EMPTY, batch = "witnesses", timeoutTicks = 400)
    public static void onlyWitnessesAreRewarded(GameTestHelper helper) {
        ServerPlayer near = playerAt(helper, ALONE.above(3).getCenter());
        ServerPlayer far = playerAt(helper, ALONE.above(40).getCenter());
        near.setNoGravity(true);
        far.setNoGravity(true);
        BoardTestKit.place(helper, ALONE, Direction.EAST, BoardTestKit.overloaded());
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(!hasDone(near, "board_running"), "carte sans courant"))
                .thenExecute(() -> BoardTestKit.power(helper, ALONE))
                .thenWaitUntil(() -> helper.assertTrue(hasDone(near, "board_running"), "carte en service"))
                .thenWaitUntil(() -> helper.assertTrue(hasDone(near, "part_burnt"), "composant grillé"))
                .thenExecute(() -> {
                    helper.assertTrue(!hasDone(far, "board_running") && !hasDone(far, "part_burnt"),
                            "joueur trop loin récompensé");
                    PcbBlockEntity card = helper.getBlockEntity(ALONE);
                    helper.assertTrue(!card.burntParts().isEmpty(), "la carte ne dit pas ce qui a grillé");
                    var inDesign = ((BoardDesign.Analog) card.design().orElseThrow()).design().parts();
                    helper.assertTrue(card.burntParts().stream().noneMatch(burnt -> inDesign.stream()
                            .anyMatch(part -> part.ref().equals(burnt.ref()))), "composant grillé encore au plan");
                    helper.assertValueEqual(card.collectComponents().get(ModDataComponents.BURNT_PARTS.get()),
                            card.burntParts(), "trace gardée par la carte ramassée");
                    var saved = card.saveWithoutMetadata(helper.getLevel().registryAccess());
                    var copy = new PcbBlockEntity(card.getBlockPos(), card.getBlockState());
                    copy.loadWithComponents(saved, helper.getLevel().registryAccess());
                    helper.assertValueEqual(copy.burntParts(), card.burntParts(), "trace relue du monde");
                    helper.getLevel().getServer().getPlayerList().remove(near);
                    helper.getLevel().getServer().getPlayerList().remove(far);
                })
                .thenSucceed();
    }

    private static Invention cmos(GateType type) {
        return ComputerGameTests.invention(type, GateSpecs.clocked(1, 1, 0, 0, 1), Map.of("nmos", 4, "pmos", 4));
    }

    /** Une étape ajoutée au mod se rattrape à la connexion, sauf pour une porte apprise de quelqu'un d'autre. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void pastInventionsCount(GameTestHelper helper) {
        ServerPlayer player = playerAt(helper, BLOCK.getCenter());
        Invention nand = cmos(GateType.NAND);
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(
                new Invention(nand.id(), nand.name(), "someone-else", nand.result(), nand.bom())));
        Milestone.recallInventions(player);
        helper.assertTrue(!hasDone(player, "gate"), "porte apprise, pas inventée");
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(nand));
        Milestone.recallInventions(player);
        helper.assertTrue(hasDone(player, "gate") && hasDone(player, "nand"), "porte inventée oubliée");
        helper.assertTrue(!hasDone(player, "memory"), "une NAND n'est pas une mémoire");
        helper.assertTrue(!hasDone(player, "reference_cpu"), "une NAND ne fait pas un processeur");
        player.setData(ModAttachments.INVENTIONS, PlayerInventions.EMPTY.with(nand).with(cmos(GateType.XOR))
                .with(cmos(GateType.D_FLIP_FLOP)));
        Milestone.recallInventions(player);
        helper.assertTrue(hasDone(player, "memory") && hasDone(player, "reference_cpu"), "trois portes CMOS");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** Même avec des portes apprises d'une fiche, obtenir le plan du processeur compte. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void theProcessorPlanCounts(GameTestHelper helper) {
        ServerPlayer player = playerAt(helper, BLOCK.getCenter());
        PlayerInventions two = PlayerInventions.EMPTY.with(cmos(GateType.NAND)).with(cmos(GateType.D_FLIP_FLOP));
        ItemStack plan = ModItems.MACRO_PLAN.toStack();
        player.setData(ModAttachments.INVENTIONS, two);
        clickThrough(player, plan);
        helper.assertTrue(!hasDone(player, "reference_cpu"), "il manque l'OU exclusif");
        player.setData(ModAttachments.INVENTIONS, two.with(cmos(GateType.XOR)));
        clickThrough(player, plan);
        helper.assertTrue(hasDone(player, "reference_cpu"), "plan du processeur ignoré");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** Un clic par sorte de puce : le plan les montre toutes, si les inventions le permettent. */
    private static void clickThrough(ServerPlayer player, ItemStack plan) {
        for (MacroKind ignored : MacroKind.values()) {
            MacroPlans.write(player, plan);
        }
    }

    /** Un programme tourne, mais sur le processeur tout fait. */
    @GameTest(template = GridTestKit.EMPTY, batch = "reference_cpu", timeoutTicks = 400)
    public static void referenceCpuIsNotYourOwn(GameTestHelper helper) {
        ServerPlayer player = playerAt(helper, ALONE.above(3).getCenter());
        player.setNoGravity(true);
        ChassisBlockEntity chassis = ComputerTestKit.place(helper, ALONE);
        ComputerTestKit.fill(helper, chassis, ComputerTestKit.addi(1, 0, 1), ComputerTestKit.loop(0));
        BoardTestKit.power(helper, ALONE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(hasDone(player, "computer"), "programme lancé"))
                .thenExecute(() -> {
                    helper.assertTrue(!hasDone(player, "own_cpu"), "ce processeur n'est pas dessiné");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }
}
