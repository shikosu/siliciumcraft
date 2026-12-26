package eu.teovidal.siliciumcraft.gametest;

import java.util.List;
import java.util.OptionalDouble;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome.NotStarted;
import eu.teovidal.siliciumcraft.challenge.ChallengeRegistry;
import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.challenge.LeaderboardRequests;
import eu.teovidal.siliciumcraft.challenge.LeaderboardView;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import eu.teovidal.siliciumcraft.network.ChallengePayloadHandlers;
import eu.teovidal.siliciumcraft.network.ChallengeResultPayload;
import eu.teovidal.siliciumcraft.network.LeaderboardPayload;
import eu.teovidal.siliciumcraft.network.OpenChallengesPayload;
import eu.teovidal.siliciumcraft.network.RequestLeaderboardPayload;
import eu.teovidal.siliciumcraft.network.SubmitChallengePayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.References;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * Banc de défis : réussir, échouer, battre son record, copier. Chaque test a son défi à lui : le classement est commun
 * à tout le monde, et les tests tournent en même temps.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ChallengeGameTests {

    private static final BlockPos BENCH = new BlockPos(3, 1, 3);
    /** Emplacement du plan dans l'inventaire du joueur. */
    private static final int SLOT = 4;

    private ChallengeGameTests() {
    }

    // ---- Outils -------------------------------------------------------------------------------

    /** Un joueur devant un banc. */
    private static ServerPlayer visitor(GameTestHelper helper) {
        helper.setBlock(BENCH, ModBlocks.CHALLENGE_BENCH.get());
        return MilestoneGameTests.playerAt(helper, BENCH.north(2).getBottomCenter());
    }

    private static Challenge challenge(GameTestHelper helper, String id) {
        Challenge challenge = ChallengeCatalog.find(id).orElseThrow();
        ChallengeRegistry.get(helper.getLevel().getServer()).forget(challenge);
        return challenge;
    }

    private static ItemStack plan(SchematicDesign design) {
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, design);
        return plan;
    }

    private static ItemStack plan(LogicDesign design) {
        ItemStack plan = ModItems.LOGIC_PLAN.toStack();
        plan.set(ModDataComponents.LOGIC, design);
        return plan;
    }

    private static boolean submit(GameTestHelper helper, ServerPlayer player, Challenge challenge, ItemStack plan) {
        player.getInventory().setItem(SLOT, plan);
        return ChallengePayloadHandlers.submit(player, toServer(player,
                new SubmitChallengePayload(helper.absolutePos(BENCH), challenge.id(), SLOT)));
    }

    private static void assertIdle(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(!ChallengeService.QUEUE.isBusy(player), "essai en cours");
    }

    /**
     * Le paquet comme le client le reçoit : écrit puis relu avec le codec que le jeu a enregistré pour lui. Le canal des
     * joueurs de test garde les paquets sans les écrire : un codec cassé n'y paraîtrait pas.
     */
    private static <T extends CustomPacketPayload> T toClient(ServerPlayer player, T payload) {
        RegistryFriendlyByteBuf buffer = buffer(player);
        ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC.encode(buffer, new ClientboundCustomPayloadPacket(payload));
        return same(payload, ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC.decode(buffer).payload(), buffer);
    }

    /** L'inverse : le paquet comme le serveur le reçoit. */
    private static <T extends CustomPacketPayload> T toServer(ServerPlayer player, T payload) {
        RegistryFriendlyByteBuf buffer = buffer(player);
        ServerboundCustomPayloadPacket.STREAM_CODEC.encode(buffer, new ServerboundCustomPayloadPacket(payload));
        return same(payload, ServerboundCustomPayloadPacket.STREAM_CODEC.decode(buffer).payload(), buffer);
    }

    private static RegistryFriendlyByteBuf buffer(ServerPlayer player) {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess(), ConnectionType.NEOFORGE);
    }

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> T same(T sent, CustomPacketPayload received, ByteBuf buffer) {
        return sent.equals(received) && !buffer.isReadable() ? (T) received
                : fail("envoyé : " + sent + ", reçu : " + received);
    }

    /** @return les paquets de ce type reçus par ce joueur, du plus ancien au plus récent */
    private static <T extends CustomPacketPayload> List<T> sent(ServerPlayer player, Class<T> type) {
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        return channel.outboundMessages().stream()
                .filter(ClientboundCustomPayloadPacket.class::isInstance)
                .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
                .filter(type::isInstance).map(type::cast).map(payload -> toClient(player, payload)).toList();
    }

    private static ChallengeOutcome lastOutcome(ServerPlayer player) {
        return sent(player, ChallengeResultPayload.class).getLast().outcome();
    }

    private static ChallengeOutcome.Passed passed(ServerPlayer player) {
        return lastOutcome(player) instanceof ChallengeOutcome.Passed passed ? passed
                : fail("essai raté : " + lastOutcome(player));
    }

    private static <T> T fail(String message) {
        throw new GameTestAssertException(message);
    }

    private static LeaderboardView.Board board(ServerPlayer player, Challenge challenge, Metric metric) {
        return ChallengeRegistry.get(player.server).view(challenge, player).boards().stream()
                .filter(board -> board.metric() == metric).findFirst().orElseThrow();
    }

    /** @return pour chaque ligne du classement des pièces, si ce joueur la voit comme la sienne */
    private static List<Boolean> ownRows(ServerPlayer player, Challenge challenge) {
        return board(player, challenge, Metric.PARTS).top().stream().map(Leaderboard.Row::own).toList();
    }

    private static void leave(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static SchematicDesign divider(double topOhm, double bottomOhm) {
        return new AnalogPen(Technology.CMOS).resistor("R1", topOhm, "VCC", "OUT")
                .resistor("R2", bottomOhm, "OUT", "GND").design();
    }

    private static SchematicDesign lowPass(String resistor, double ohms, String capacitor, double farads) {
        return new AnalogPen(Technology.AUDIO).capacitor(capacitor, farads, "OUT", "GND")
                .resistor(resistor, ohms, "IN", "OUT").design();
    }

    // ---- Réussir et battre son record --------------------------------------------------------------

    /** Un premier pont, puis un plus raide : l'écart s'améliore, pas la puissance ; l'expérience ne vient qu'une fois. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aBetterCircuitBeatsTheRecord(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        Challenge challenge = challenge(helper, "loaded_divider");
        helper.assertTrue(submit(helper, player, challenge, plan(References.analog(challenge))), "paquet refusé");
        helper.assertTrue(ChallengeService.QUEUE.isBusy(player), "essai non lancé");
        helper.startSequence()
                .thenWaitUntil(() -> assertIdle(helper, player))
                .thenExecute(() -> {
                    ChallengeOutcome.Passed first = passed(player);
                    helper.assertValueEqual(first.measures(), challenge.reference(), "mesures de la référence");
                    helper.assertValueEqual(first.before(), Measures.NONE, "record d'avant le premier essai");
                    helper.assertValueEqual(first.experience(), challenge.experience(), "points du premier succès");
                    helper.assertValueEqual(player.totalExperience, challenge.experience(), "expérience reçue");
                    helper.assertTrue(player.getInventory().getItem(SLOT).is(ModItems.SCHEMATIC_PLAN), "plan consommé");
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "challenge_passed"), "progrès manquant");
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "reference_beaten"),
                            "faire comme la référence n'est pas la battre");
                    helper.assertTrue(submit(helper, player, challenge, plan(divider(100.0, 101.0))), "paquet refusé");
                })
                .thenWaitUntil(() -> assertIdle(helper, player))
                .thenExecute(() -> {
                    ChallengeOutcome.Passed second = passed(player);
                    helper.assertValueEqual(second.before(), challenge.reference(), "record d'avant");
                    helper.assertValueEqual(second.experience(), 0, "points du second succès");
                    helper.assertValueEqual(player.totalExperience, challenge.experience(), "expérience reçue");
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "reference_beaten"), "progrès manquant");

                    Measures best = player.getData(ModAttachments.CHALLENGES).best(challenge);
                    helper.assertValueEqual(best.get(Metric.ERROR), second.measures().get(Metric.ERROR), "écart");
                    helper.assertValueEqual(best.get(Metric.POWER), challenge.reference().get(Metric.POWER),
                            "la puissance du premier circuit reste le record");
                    helper.assertValueEqual(board(player, challenge, Metric.ERROR).values(),
                            List.of(second.measures().get(Metric.ERROR).orElseThrow()), "un seul record par joueur");
                    helper.assertValueEqual(sent(player, LeaderboardPayload.class).size(), 2, "classements envoyés");
                    leave(helper, player);
                })
                .thenSucceed();
    }

    // ---- Échouer --------------------------------------------------------------------------------------

    /** Un additionneur qui oublie la retenue entrante : la réponse donne le cas, ce qu'il fallait et ce qui est sorti. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aFailureNamesTheCase(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        Challenge challenge = challenge(helper, "full_adder");
        LogicPen pen = new LogicPen();
        LogicPen.Net a = pen.in("A");
        LogicPen.Net b = pen.in("B");
        pen.in("CIN");
        pen.out("S", pen.xor(a, b));
        pen.out("COUT", pen.and(a, b));
        submit(helper, player, challenge, plan(pen.design("HALF")));
        helper.startSequence()
                .thenWaitUntil(() -> assertIdle(helper, player))
                .thenExecute(() -> {
                    helper.assertTrue(lastOutcome(player) instanceof ChallengeOutcome.Failed failed
                            && failed.failure() instanceof ChallengeFailure.WrongOutput wrong
                            && wrong.inputs().contains("CIN=1") && !wrong.expected().equals(wrong.obtained()),
                            "réponse : " + lastOutcome(player));
                    helper.assertValueEqual(player.getData(ModAttachments.CHALLENGES), PlayerChallenges.EMPTY,
                            "carnet après un échec");
                    helper.assertValueEqual(player.totalExperience, 0, "expérience après un échec");
                    helper.assertTrue(board(player, challenge, Metric.PARTS).values().isEmpty(), "échec classé");
                    leave(helper, player);
                })
                .thenSucceed();
    }

    // ---- Égalité et copie -------------------------------------------------------------------------------

    /**
     * Deux filtres différents à deux composants sont premiers ensemble. Le même circuit redessiné par un troisième joueur
     * compte pour lui, pas pour le classement.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void tiesShareTheRankAndCopiesHaveNone(GameTestHelper helper) {
        ServerPlayer first = visitor(helper);
        ServerPlayer second = visitor(helper);
        ServerPlayer copier = visitor(helper);
        Challenge challenge = challenge(helper, "low_pass");
        submit(helper, first, challenge, plan(lowPass("R1", 1.6e3, "C1", 1.0e-7)));
        helper.startSequence()
                .thenWaitUntil(() -> assertIdle(helper, first))
                .thenExecute(() -> {
                    submit(helper, second, challenge, plan(lowPass("R1", 1.58e3, "C1", 1.0e-7)));
                    submit(helper, copier, challenge, plan(lowPass("R9", 1.6e3, "C4", 1.0e-7)));
                })
                .thenWaitUntil(() -> {
                    assertIdle(helper, second);
                    assertIdle(helper, copier);
                })
                .thenExecute(() -> {
                    helper.assertTrue(!passed(first).copied() && !passed(second).copied(), "originaux pris pour des copies");
                    helper.assertTrue(passed(copier).copied(), "copie non reconnue");
                    helper.assertValueEqual(board(first, challenge, Metric.PARTS).rank(), 1, "rang du premier");
                    helper.assertValueEqual(board(second, challenge, Metric.PARTS).rank(), 1, "rang à égalité");
                    helper.assertValueEqual(ownRows(first, challenge), List.of(true, false), "ligne du premier");
                    helper.assertValueEqual(ownRows(second, challenge), List.of(false, true), "ligne du second");
                    helper.assertValueEqual(ownRows(copier, challenge), List.of(false, false), "ligne de la copie");
                    helper.assertValueEqual(board(copier, challenge, Metric.PARTS).rank(), 0, "rang de la copie");
                    helper.assertValueEqual(board(copier, challenge, Metric.PARTS).values(), List.of(2.0, 2.0),
                            "valeurs classées");
                    helper.assertTrue(copier.getData(ModAttachments.CHALLENGES).hasPassed(challenge),
                            "la copie ne compte pas pour son joueur");
                    leave(helper, first, second, copier);
                })
                .thenSucceed();
    }

    // ---- Sauvegarde -----------------------------------------------------------------------------------------

    /** Le carnet suit le joueur sur le disque, et à travers sa mort. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void theBookIsSavedWithThePlayer(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        Challenge challenge = ChallengeCatalog.find("crc8").orElseThrow();
        PlayerChallenges book = PlayerChallenges.EMPTY.with(challenge, challenge.reference());
        player.setData(ModAttachments.CHALLENGES, book);

        ServerPlayer reloaded = visitor(helper);
        reloaded.load(player.saveWithoutId(new CompoundTag()));
        helper.assertValueEqual(reloaded.getData(ModAttachments.CHALLENGES), book, "carnet relu");

        ServerPlayer reborn = respawn(helper, player);
        helper.assertValueEqual(reborn.getData(ModAttachments.CHALLENGES), book, "carnet après la mort");
        leave(helper, reborn);
        helper.succeed();
    }

    // ---- Mourir pendant l'essai -----------------------------------------------------------------------------

    /**
     * Deux joueurs meurent pendant leur essai ; le second se déconnecte avant de réapparaître. L'expérience les attend
     * tous les deux, et ne vient qu'une fois.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void deathDuringATrialKeepsTheReward(GameTestHelper helper) {
        ServerPlayer first = visitor(helper);
        ServerPlayer second = visitor(helper);
        Challenge challenge = challenge(helper, "multiplier");
        for (ServerPlayer player : List.of(first, second)) {
            submit(helper, player, challenge, plan(References.logic(challenge)));
            player.setHealth(0.0F);
            player.die(player.damageSources().generic());
        }
        helper.startSequence()
                .thenWaitUntil(() -> {
                    assertIdle(helper, first);
                    assertIdle(helper, second);
                })
                .thenExecute(() -> {
                    helper.assertValueEqual(passed(first).experience(), challenge.experience(), "points annoncés");
                    helper.assertValueEqual(first.totalExperience, 0, "expérience donnée au corps");
                    ServerPlayer reborn = respawn(helper, first);
                    helper.assertValueEqual(reborn.totalExperience, challenge.experience(), "après la réapparition");
                    ServerPlayer again = respawn(helper, reborn);
                    helper.assertValueEqual(again.totalExperience, 0, "expérience versée une seconde fois");

                    ServerPlayer back = MockPlayers.rejoin(helper, second);
                    helper.assertTrue(back.isDeadOrDying(), "le joueur revient vivant");
                    helper.assertTrue(back.getData(ModAttachments.CHALLENGES).hasPassed(challenge), "réussite perdue");
                    ServerPlayer backAlive = respawn(helper, back);
                    helper.assertValueEqual(backAlive.totalExperience, challenge.experience(), "après la reconnexion");
                    leave(helper, again, backAlive);
                })
                .thenSucceed();
    }

    private static ServerPlayer respawn(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
    }

    // ---- Bloc et paquets --------------------------------------------------------------------------------------

    /** Le banc s'ouvre main vide ou plan en main. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void theBenchOpensWithAnyHand(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        BlockPos pos = helper.absolutePos(BENCH);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        int opened = 0;
        for (ItemStack held : List.of(ItemStack.EMPTY, plan(divider(1.0e3, 1.0e3)), ModItems.LOGIC_PLAN.toStack())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND, hit);
            opened++;
            helper.assertValueEqual(sent(player, OpenChallengesPayload.class).size(), opened, "ouvertures avec " + held);
        }
        leave(helper, player);
        helper.succeed();
    }

    /** Chaque paquet du banc arrive entier, dans les deux sens. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void everyPacketTravels(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        BlockPos pos = helper.absolutePos(BENCH);
        Challenge challenge = challenge(helper, "serial_receiver");
        PlayerChallenges book = PlayerChallenges.EMPTY.with(challenge, challenge.reference());
        ChallengeRegistry registry = ChallengeRegistry.get(player.server);
        toClient(player, new LeaderboardPayload(registry.view(challenge, player)));
        registry.submit(challenge, player, challenge.reference(), "empreinte");
        LeaderboardView view = registry.view(challenge, player);
        helper.assertValueEqual(toClient(player, new LeaderboardPayload(view)).view().boards().getFirst().top().size(), 1,
                "lignes du classement");

        toClient(player, new OpenChallengesPayload(pos, PlayerChallenges.EMPTY));
        toClient(player, new OpenChallengesPayload(pos, book));
        for (ChallengeOutcome outcome : List.of(
                new ChallengeOutcome.Passed(challenge.reference(), Measures.NONE, false, challenge.experience()),
                new ChallengeOutcome.Failed(new ChallengeFailure.WrongOutput(3, "RX=1", "VALID=0", "VALID=X")),
                new ChallengeOutcome.Crashed(), new NotStarted(NotStarted.Reason.BUSY))) {
            toClient(player, new ChallengeResultPayload(challenge.id(), outcome, book));
        }
        toServer(player, new SubmitChallengePayload(pos, challenge.id(), SLOT));
        toServer(player, new RequestLeaderboardPayload(pos, challenge.id()));
        leave(helper, player);
        helper.succeed();
    }

    /** Un paquet hors de propos est ignoré, sans essai ni réponse. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void strayPacketsAreIgnored(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        BlockPos pos = helper.absolutePos(BENCH);
        String id = "voltage_reference";
        player.getInventory().setItem(SLOT, plan(divider(1.0e3, 1.0e3)));
        for (SubmitChallengePayload stray : List.of(new SubmitChallengePayload(pos, "inconnu", SLOT),
                new SubmitChallengePayload(pos, id, -1),
                new SubmitChallengePayload(pos, id, player.getInventory().getContainerSize()),
                new SubmitChallengePayload(pos.above(), id, SLOT),
                new SubmitChallengePayload(pos.offset(1_000_000, 0, 0), id, SLOT))) {
            helper.assertTrue(!ChallengePayloadHandlers.submit(player, stray), "accepté : " + stray);
        }
        helper.assertTrue(ChallengePayloadHandlers.leaderboard(player, new RequestLeaderboardPayload(pos, id)),
                "classement refusé");
        helper.assertTrue(!ChallengePayloadHandlers.leaderboard(player, new RequestLeaderboardPayload(pos.above(), id)),
                "classement donné sans banc");

        player.setPos(player.position().add(0, 0, -30));
        SubmitChallengePayload far = new SubmitChallengePayload(pos, id, SLOT);
        helper.assertTrue(!ChallengePayloadHandlers.submit(player, far), "accepté de trop loin");
        helper.assertTrue(!ChallengeService.QUEUE.isBusy(player), "essai lancé");
        helper.assertTrue(sent(player, ChallengeResultPayload.class).isEmpty(), "réponse envoyée");
        leave(helper, player);
        helper.succeed();
    }

    /** Cent demandes d'un coup : une réponse tout de suite, puis une seule autre, pour le dernier défi demandé. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void leaderboardRequestsAreRationed(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        BlockPos pos = helper.absolutePos(BENCH);
        for (int i = 0; i < 100; i++) {
            String id = i == 0 ? "adder" : i == 99 ? "alu" : "comparator";
            helper.assertTrue(ChallengePayloadHandlers.leaderboard(player,
                    toServer(player, new RequestLeaderboardPayload(pos, id))), "demande refusée");
        }
        helper.assertValueEqual(rankingsSent(player), List.of("adder"), "réponses immédiates");
        helper.startSequence()
                .thenIdle(3 * LeaderboardRequests.TICKS_BETWEEN_ANSWERS)
                .thenExecute(() -> {
                    helper.assertValueEqual(rankingsSent(player), List.of("adder", "alu"), "réponses en tout");
                    helper.assertTrue(ChallengePayloadHandlers.leaderboard(player,
                            new RequestLeaderboardPayload(pos, "adder")), "demande refusée après une pause");
                })
                .thenIdle(1) // le serveur n'envoie les paquets d'un tick qu'à la fin de ce tick
                .thenExecute(() -> {
                    helper.assertValueEqual(rankingsSent(player), List.of("adder", "alu", "adder"), "après une pause");
                    leave(helper, player);
                })
                .thenSucceed();
    }

    /** @return les défis dont ce joueur a reçu le classement, dans l'ordre */
    private static List<String> rankingsSent(ServerPlayer player) {
        return sent(player, LeaderboardPayload.class).stream().map(payload -> payload.view().challenge()).toList();
    }

    /** Mauvais genre de plan, ou essai déjà en cours : le joueur reçoit la raison. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void aTrialThatCannotStartSaysWhy(GameTestHelper helper) {
        ServerPlayer player = visitor(helper);
        Challenge challenge = challenge(helper, "amplifier");
        submit(helper, player, challenge, ModItems.LOGIC_PLAN.toStack());
        helper.assertValueEqual(lastOutcome(player), new NotStarted(NotStarted.Reason.NO_PLAN), "plan logique");

        // Un plan vierge est essayé : c'est le banc qui le refuse.
        submit(helper, player, challenge, ModItems.SCHEMATIC_PLAN.toStack());
        submit(helper, player, challenge, plan(References.analog(challenge)));
        helper.assertValueEqual(lastOutcome(player), new NotStarted(NotStarted.Reason.BUSY), "deuxième essai");
        helper.startSequence()
                .thenWaitUntil(() -> assertIdle(helper, player))
                .thenExecute(() -> {
                    helper.assertTrue(lastOutcome(player) instanceof ChallengeOutcome.Failed,
                            "plan vierge : " + lastOutcome(player));
                    helper.assertValueEqual(player.getData(ModAttachments.CHALLENGES).best(challenge)
                            .get(Metric.PARTS), OptionalDouble.empty(), "record d'un plan vierge");
                    leave(helper, player);
                })
                .thenSucceed();
    }
}
