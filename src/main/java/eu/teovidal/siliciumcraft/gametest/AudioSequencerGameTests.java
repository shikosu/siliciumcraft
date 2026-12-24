package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Un séquenceur câblé avec les portes du joueur, relié à un rack par un bus. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class AudioSequencerGameTests {

    private static final BlockPos BOARD = new BlockPos(5, 1, 5);
    private static final BlockPos CABLE = BOARD.north();
    private static final BlockPos RACK = CABLE.north();
    private static final int STEP_TICKS = 5;
    private static final int BYTE = 0xFF;
    /** Quatre fronts d'horloge remplissent le compteur de zéros. */
    private static final int RESET_TICKS = 6 * STEP_TICKS;

    /** Une note du séquenceur : quand elle commence, et son code. */
    private record Step(long tick, int code) {
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void aSequencerMadeOfGatesReachesTheRackInTime(GameTestHelper helper) {
        BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.sequencer());
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_16.get());
        helper.setBlock(RACK, GridTestKit.machine(ModBlocks.AUDIO_RACK.get(), Direction.EAST)); // un côté vers le câble
        BoardTestKit.power(helper, BOARD);
        AudioRackBlockEntity rack = helper.getBlockEntity(RACK);
        List<Step> steps = new ArrayList<>();
        int gate = 1 << BoardTestKit.SEQUENCER_GATE;
        BusWord[] before = {BusWord.NONE};
        helper.onEachTick(() -> {
            BusWord word = rack.signals().bus();
            if ((word.high() & gate) != 0 && (before[0].high() & gate) == 0) {
                steps.add(new Step(helper.getTick(), word.unknown() != 0 ? -1 : word.high() & BYTE));
            }
            before[0] = word;
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!steps.isEmpty(), "la carte ne démarre pas"))
                .thenIdle(RESET_TICKS)
                .thenExecute(() -> {
                    helper.assertValueEqual(steps.getLast().code(), 0, "remis à zéro");
                    steps.clear();
                    helper.setBlock(BOARD.south(), Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> helper.assertTrue(steps.stream().filter(step -> step.code() != 0).count() > 16,
                        "seize notes"))
                .thenExecute(() -> {
                    int first = steps.indexOf(steps.stream().filter(step -> step.code() != 0).findFirst().orElseThrow());
                    for (int i = 0; i < 16; i++) {
                        Step step = steps.get(first + i);
                        int semitone = BoardTestKit.SEQUENCE.get((i + 1) % BoardTestKit.SEQUENCE.size());
                        helper.assertValueEqual(step.code(), 4 * semitone, "note " + i);
                        if (i > 0) {
                            helper.assertValueEqual(step.tick() - steps.get(first + i - 1).tick(), (long) STEP_TICKS,
                                    "durée du pas " + i);
                        }
                    }
                })
                .thenSucceed();
    }
}
