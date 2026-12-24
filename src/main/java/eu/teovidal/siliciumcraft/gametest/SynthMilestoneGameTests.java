package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioSpeakerBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Étapes du synthé. Comme les autres tests qui vérifient qu'un progrès manque, chacun se joue en hauteur, hors de
 * portée des blocs voisins, et seul dans son lot.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SynthMilestoneGameTests {

    private static final BlockPos BOARD = new BlockPos(5, 41, 5);
    private static final BlockPos CABLE = BOARD.north();
    private static final BlockPos RACK = CABLE.north();
    private static final BlockPos SPEAKER = RACK.east(2);
    /** Le temps que le réseau, la carte et le rack se mettent d'accord. */
    private static final int SETTLE_TICKS = 40;
    /** Assez pour que le bus arrive, moins que l'écart entre deux vérifications du rack. */
    private static final int IMPULSE_TICKS = 10;

    private SynthMilestoneGameTests() {
    }

    @GameTest(template = GridTestKit.EMPTY, batch = "synth_rack", timeoutTicks = 400)
    public static void aRackCountsOnlyOnceItCanBeHeard(GameTestHelper helper) {
        ServerPlayer player = witness(helper);
        AudioRackBlockEntity rack = placeRack(helper);
        rack.insert(0, AudioRackGameTests.module(AudioRackGameTests.filter(0.1)));
        rack.apply(new RackEdit.PlugOutput(0));
        linkSpeaker(helper, rack);
        ServerPlayer[] late = new ServerPlayer[1];

        helper.startSequence()
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(!rack.isPlaying(), "un rack sans courant joue");
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_rack"), "progrès rack éteint");
                    rack.apply(new RackEdit.PlugOutput(RackSettings.NO_OUTPUT));
                    BoardTestKit.power(helper, RACK);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(rack.isPlaying(), "le rack ne joue pas : l'essai ne prouve rien");
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_rack"), "progrès sans rien à la sortie");
                    helper.setBlock(SPEAKER, Blocks.AIR);
                    rack.removeSpeaker(helper.absolutePos(SPEAKER));
                    rack.apply(new RackEdit.PlugOutput(0));
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(rack.isPlaying(), "le rack ne joue pas : l'essai ne prouve rien");
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_rack"), "progrès sans haut-parleur");
                    linkSpeaker(helper, rack);
                })
                .thenWaitUntil(() -> helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_rack"),
                        "rack entendu sans progrès"))
                .thenExecute(() -> {
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_sequencer"), "rien ne vient du bus");
                    late[0] = witness(helper);
                })
                .thenWaitUntil(() -> helper.assertTrue(MilestoneGameTests.hasDone(late[0], "synth_rack"),
                        "rien pour celui qui arrive ensuite"))
                .thenExecute(() -> {
                    silence(helper);
                    leave(helper, player);
                    leave(helper, late[0]);
                })
                .thenSucceed();
    }

    /** La carte met un 1 sur le conducteur 0 : sans cordon sur la porte A, ce n'est pas un séquenceur. */
    @GameTest(template = GridTestKit.EMPTY, batch = "synth_sequencer", timeoutTicks = 400)
    public static void theBusCountsOnlyThroughAPatchedGate(GameTestHelper helper) {
        ServerPlayer player = witness(helper);
        BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.constant(1));
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        AudioRackBlockEntity rack = poweredRack(helper);
        BoardTestKit.power(helper, BOARD);
        rack.insert(0, AudioRackGameTests.module(AudioRackGameTests.envelope(0.1)));
        rack.apply(new RackEdit.PlugOutput(0));
        rack.apply(new RackEdit.TapGate(0, 0));
        linkSpeaker(helper, rack);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue((rack.signals().bus().high() & 1) != 0, "bus muet"))
                .thenWaitUntil(() -> helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_rack"), "rack muet"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_sequencer"), "porte sans cordon");
                    rack.apply(new RackEdit.Plug(RackSource.GATE_A.origin(), 0, JackSignal.GATE));
                })
                .thenWaitUntil(() -> helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_sequencer"),
                        "porte ouverte par le bus sans progrès"))
                .thenExecute(() -> {
                    silence(helper);
                    leave(helper, player);
                })
                .thenSucceed();
    }

    /** Le bus passe à 1 et retombe entre deux vérifications périodiques : la note a sonné, elle compte. */
    @GameTest(template = GridTestKit.EMPTY, batch = "synth_impulse", timeoutTicks = 400)
    public static void aShortImpulseCounts(GameTestHelper helper) {
        ServerPlayer player = witness(helper);
        BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.constant(1));
        AudioRackBlockEntity rack = poweredRack(helper);
        BoardTestKit.power(helper, BOARD);
        rack.insert(0, AudioRackGameTests.module(AudioRackGameTests.envelope(0.1)));
        rack.apply(new RackEdit.PlugOutput(0));
        rack.apply(new RackEdit.TapGate(0, 0));
        rack.apply(new RackEdit.Plug(RackSource.GATE_A.origin(), 0, JackSignal.GATE));
        linkSpeaker(helper, rack);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_rack"), "rack muet"))
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.getLevel().getGameTime() % AudioRackBlockEntity.SLOW_CHECK_TICKS == 2, "trop tard"))
                .thenExecute(() -> {
                    helper.assertTrue(!MilestoneGameTests.hasDone(player, "synth_sequencer"), "progrès sans bus");
                    helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
                })
                .thenIdle(IMPULSE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue((rack.signals().bus().high() & 1) != 0, "bus muet : l'essai ne prouve rien");
                    helper.setBlock(CABLE, Blocks.AIR);
                    helper.assertTrue(MilestoneGameTests.hasDone(player, "synth_sequencer"), "impulsion manquée");
                    silence(helper);
                    leave(helper, player);
                })
                .thenSucceed();
    }

    private static AudioRackBlockEntity poweredRack(GameTestHelper helper) {
        AudioRackBlockEntity rack = placeRack(helper);
        BoardTestKit.power(helper, RACK);
        return rack;
    }

    /** Tourné vers l'est, le rack a des broches au sud et sa prise d'alimentation à l'ouest. */
    private static AudioRackBlockEntity placeRack(GameTestHelper helper) {
        helper.setBlock(RACK, GridTestKit.machine(ModBlocks.AUDIO_RACK.get(), Direction.EAST));
        return helper.getBlockEntity(RACK);
    }

    private static void linkSpeaker(GameTestHelper helper, AudioRackBlockEntity rack) {
        helper.setBlock(SPEAKER, ModBlocks.AUDIO_SPEAKER.get());
        AudioSpeakerBlockEntity speaker = helper.getBlockEntity(SPEAKER);
        helper.assertTrue(speaker.addTo(rack), "haut-parleur refusé");
        speaker.setRack(rack.getBlockPos());
    }

    /** Un rack laissé en marche compterait pour les témoins de l'essai suivant, à moins de 32 blocs. */
    private static void silence(GameTestHelper helper) {
        helper.setBlock(RACK, Blocks.AIR);
    }

    private static ServerPlayer witness(GameTestHelper helper) {
        ServerPlayer player = MilestoneGameTests.playerAt(helper, RACK.above(3).getCenter());
        player.setNoGravity(true);
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }
}
