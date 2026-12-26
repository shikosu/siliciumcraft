package eu.teovidal.siliciumcraft.sim.audio.rack;

import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.after;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import com.sun.management.ThreadMXBean;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le rack joué longtemps, sans ménagement, et ce que cela coûte. */
class RackPlayerLoadTest {

    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final int SECOND_BLOCKS = ModuleVoice.RATE_HZ / RackPlayer.BLOCK;
    private static final List<String> KINDS = List.of("vco", "vcf", "vca", "adsr", "lfo");

    /** @return un geste au hasard, possible ou non, comme un joueur pressé */
    private static RackState anyGesture(RackState state, Random random) {
        int slot = random.nextInt(RackSettings.SLOTS);
        int other = random.nextInt(RackSettings.SLOTS);
        JackSignal input = JackSignal.values()[random.nextInt(JackSignal.values().length)];
        return state.edit(switch (random.nextInt(9)) {
            case 0, 1 -> new RackEdit.Plug(slot, other, input);
            case 2 -> new RackEdit.Unplug(slot, input);
            case 3 -> new RackEdit.PlugOutput(slot);
            case 4 -> new RackEdit.SetLevel(slot, JackSignal.GATE, random.nextBoolean() ? RackState.GATE_OPEN_V : 0.0);
            case 5 -> new RackEdit.SetLevel(slot, input, 5.0 * random.nextDouble());
            case 6 -> new RackEdit.TurnPot(slot, 0, random.nextDouble());
            case 7 -> new RackEdit.SetVolume(random.nextDouble());
            default -> {
                state = state.withModule(slot, random.nextInt(4) == 0 ? Optional.empty()
                        : Optional.of(RackSamples.rackModule(KINDS.get(random.nextInt(KINDS.size())))));
                yield new RackEdit.PlugOutput(other);
            }
        }).orElse(state);
    }

    @Test
    @DisplayName("60 s de gestes au hasard : ni exception, ni blocage, et le calcul n'alloue presque rien")
    void anImpatientPlayer() {
        Random random = new Random(9);
        RackState state = RackSamples.synth();
        short[] block = new short[RackPlayer.BLOCK];
        long allocated = 0;
        int gestures = 0;
        int loud = 0;
        try (PlayedRack rack = new PlayedRack(state)) {
            for (int i = 0; i < 60 * SECOND_BLOCKS; i++) {
                if (random.nextInt(SECOND_BLOCKS / 20) == 0) {
                    state = anyGesture(state, random);
                    rack.player.update(state, random.nextInt(50) != 0);
                    gestures++;
                }
                long before = THREADS.getCurrentThreadAllocatedBytes();
                rack.player.render(block, block.length);
                allocated += THREADS.getCurrentThreadAllocatedBytes() - before;
                loud += block[0] != 0 ? 1 : 0;
            }
            assertTrue(rack.player.failure().isEmpty(), () -> rack.player.failure().orElseThrow().toString());
        }
        System.out.printf("%d gestes en 60 s de son : %d octets alloués par le calcul ; du son %d %% du temps%n",
                gestures, allocated, 100 * loud / (60 * SECOND_BLOCKS));
        assertTrue(gestures > 1_000 && loud > 10 * SECOND_BLOCKS, "l'essai doit vraiment jouer");
        assertTrue(allocated < 100L * gestures, allocated + " octets");
    }

    /** Deux voix complètes de quatre modules, dont les filtres et les amplis déforment. */
    private static RackState twoVoices() {
        RackState state = RackState.empty();
        List<String> voice = List.of("vco", "saturating vcf", "saturating vca", "adsr");
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            state = state.withModule(slot, Optional.of(RackSamples.rackModule(voice.get(slot % voice.size()))));
        }
        for (int first = 0; first < RackSettings.SLOTS; first += voice.size()) {
            state = after(state, new RackEdit.Plug(first, first + 1, JackSignal.AUDIO),
                    new RackEdit.Plug(first + 1, first + 2, JackSignal.AUDIO),
                    new RackEdit.Plug(first + 3, first + 2, JackSignal.CONTROL),
                    new RackEdit.SetLevel(first + 3, JackSignal.GATE, RackState.GATE_OPEN_V));
        }
        return after(state, new RackEdit.Plug(6, 1, JackSignal.PITCH), new RackEdit.PlugOutput(2));
    }

    @Test
    @DisplayName("Un rack de 8 modules coûte moins de 5 % d'un cœur et n'alloue rien")
    void eightModules() {
        short[] block = new short[RackPlayer.BLOCK];
        try (PlayedRack rack = new PlayedRack(twoVoices())) {
            long best = Long.MAX_VALUE;
            long allocated = 0;
            for (int second = 0; second < 12; second++) {
                long bytes = THREADS.getCurrentThreadAllocatedBytes();
                long start = THREADS.getCurrentThreadCpuTime();
                for (int i = 0; i < SECOND_BLOCKS; i++) {
                    rack.player.render(block, block.length);
                }
                best = Math.min(best, THREADS.getCurrentThreadCpuTime() - start);
                allocated = THREADS.getCurrentThreadAllocatedBytes() - bytes;
            }
            System.out.printf("8 modules : %.2f %% d'un cœur, %d octets alloués en 1 s%n", best / 1.0e7, allocated);
            assertTrue(best < 50_000_000L, best + " ns par seconde de son");
            assertTrue(allocated < 1_024, allocated + " octets");
        }
    }
}
