package eu.teovidal.siliciumcraft.gametest;

import java.util.EnumSet;
import java.util.Set;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.progression.MilestoneTrigger;
import eu.teovidal.siliciumcraft.registry.ModItems;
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
import net.neoforged.neoforge.network.registration.NetworkRegistry;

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

    static ServerPlayer playerAt(GameTestHelper helper, Vec3 position) {
        @SuppressWarnings("removal") // seul moyen d'avoir un ServerPlayer connu du serveur
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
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
                    helper.getLevel().getServer().getPlayerList().remove(near);
                    helper.getLevel().getServer().getPlayerList().remove(far);
                })
                .thenSucceed();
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
