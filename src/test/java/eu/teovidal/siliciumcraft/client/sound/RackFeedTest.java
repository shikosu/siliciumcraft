package eu.teovidal.siliciumcraft.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La file entre le fil de calcul et celui du son, essayée avec une horloge simulée : une carte son qui avance par
 * à-coups, et un jeu qui garnit OpenAL une fois par tick, plus ou moins à l'heure.
 */
class RackFeedTest {

    private static final double RATE_HZ = 48_000.0;
    private static final long MS_NS = 1_000_000L;
    /** Assez haut pour ne jamais ressembler à un silence. */
    private static final short LEVEL = 20_000;

    /** Le jeu, la carte son et le fil de calcul, milliseconde par milliseconde. */
    private static final class Simulation {

        private final Random random = new Random(3);
        /** Vitesse de la carte son par rapport à l'horloge du processeur. */
        private final double cardSpeed;
        private final int cardStepMs;
        private final int tickJitterMs;
        private long nowMs = 1_000;
        private final RackFeed feed = new RackFeed(nowMs * MS_NS);

        /** Tampons dans OpenAL ; le premier est entamé. */
        private final Deque<short[]> queue = new ArrayDeque<>();
        private int playedOfFirst;
        private int finished = RackFeed.QUEUED_BUFFERS;
        private double owed;
        private long nextTickMs = nowMs + 50;
        private long nextWakeMs;

        private long written;
        private long heard;
        private short lastHeard;
        private int worstJump;
        private long worstLead;
        private long leadSum;
        private long leadCount;
        private boolean computing = true;
        private boolean paused;

        Simulation(double cardSpeed, int cardStepMs, int tickJitterMs) {
            this.cardSpeed = cardSpeed;
            this.cardStepMs = cardStepMs;
            this.tickJitterMs = tickJitterMs;
        }

        Simulation run(double seconds) {
            for (long end = nowMs + Math.round(1_000 * seconds); nowMs < end; nowMs++) {
                if (computing && nowMs >= nextWakeMs) {
                    compute();
                    nextWakeMs = nowMs + 2 + random.nextInt(5); // une sieste de 2 ms, parfois bien plus longue
                }
                if (!paused) {
                    playCard();
                    if (nowMs >= nextTickMs) {
                        tick();
                        nextTickMs = nowMs + 50 + (tickJitterMs == 0 ? 0 : random.nextInt(2 * tickJitterMs) - tickJitterMs);
                    }
                }
            }
            return this;
        }

        private void compute() {
            short[] chunk = new short[128];
            Arrays.fill(chunk, LEVEL);
            while (feed.missing(nowMs * MS_NS) >= chunk.length) {
                feed.write(chunk, chunk.length);
                written += chunk.length;
            }
        }

        private void playCard() {
            // Une source OpenAL vide ne joue pas : elle n'a rien à rattraper quand un tampon arrive.
            owed = queue.isEmpty() ? 0.0 : owed + cardSpeed * RATE_HZ / 1_000.0;
            if (nowMs % cardStepMs != 0) {
                return;
            }
            for (; owed >= 1.0 && !queue.isEmpty(); owed--) {
                short sample = queue.peek()[playedOfFirst++];
                worstJump = Math.max(worstJump, Math.abs(sample - lastHeard));
                lastHeard = sample;
                heard++;
                if (playedOfFirst == queue.peek().length) {
                    queue.remove();
                    playedOfFirst = 0;
                    finished++;
                }
            }
            if (written > 0) {
                long lead = written - heard;
                worstLead = Math.max(worstLead, lead);
                leadSum += lead;
                leadCount++;
            }
        }

        /** {@code Channel.updateStream} : autant de tampons neufs que de tampons finis. */
        private void tick() {
            for (; finished > 0; finished--) {
                short[] buffer = new short[RackFeed.BUFFER_SAMPLES];
                feed.read(ShortBuffer.wrap(buffer), nowMs * MS_NS);
                queue.add(buffer);
            }
        }

        void forgetMeasures() {
            worstJump = 0;
            worstLead = 0;
            leadSum = 0;
            leadCount = 0;
        }

        double meanLeadS() {
            return leadSum / RATE_HZ / leadCount;
        }
    }

    @Test
    @DisplayName("Aucun trou, et 0,14 s d'avance, quels que soient la carte son et le rythme des ticks")
    void steady() {
        for (double cardSpeed : new double[] {0.9995, 1.0, 1.0005}) {
            for (int cardStepMs : new int[] {1, 10, 21}) {
                for (int jitterMs : new int[] {0, 8, 40}) {
                    Simulation simulation = new Simulation(cardSpeed, cardStepMs, jitterMs).run(2.0);
                    simulation.forgetMeasures();
                    simulation.run(60.0);
                    String name = "carte à " + cardSpeed + ", pas de " + cardStepMs + " ms, ticks à ±" + jitterMs + " ms";
                    System.out.printf("%s : avance moyenne %.0f ms, au plus %.0f ms%n", name,
                            1.0e3 * simulation.meanLeadS(), 1.0e3 * simulation.worstLead / RATE_HZ);
                    assertEquals(0, simulation.feed.gaps(), name);
                    assertEquals(0, simulation.worstJump, name);
                    assertTrue(simulation.meanLeadS() < 0.165, name);
                }
            }
        }
    }

    @Test
    @DisplayName("Un calcul en retard donne un silence en fondu, puis le son revient")
    void lateComputing() {
        Simulation simulation = new Simulation(1.0, 10, 8).run(2.0);
        simulation.computing = false;
        simulation.run(0.5);
        assertEquals(0, simulation.lastHeard, "silence");
        assertEquals(1, simulation.feed.gaps());
        simulation.computing = true;
        simulation.run(1.0);
        assertEquals(LEVEL, simulation.lastHeard);
        assertEquals(1, simulation.feed.gaps());
        // Un fondu de 10 ms en cosinus change au plus de π / 2 / 480 de la hauteur par échantillon.
        assertTrue(simulation.worstJump <= Math.ceil(LEVEL * Math.PI / 2.0 / 480.0) + 1, "saut de " + simulation.worstJump);
    }

    @Test
    @DisplayName("Après une pause, le son reprend sans trou et l'avance redevient normale")
    void pause() {
        Simulation simulation = new Simulation(1.0, 10, 8).run(2.0);
        simulation.paused = true;
        simulation.computing = false;
        simulation.run(30.0);
        simulation.paused = false;
        simulation.computing = true;
        simulation.nextTickMs = simulation.nowMs + 20;
        simulation.run(0.5);
        assertEquals(0, simulation.feed.gaps());
        simulation.forgetMeasures();
        simulation.run(2.0);
        assertTrue(simulation.meanLeadS() < 0.165, "avance de " + simulation.meanLeadS() + " s");
        assertEquals(0, simulation.worstJump);
    }
}
