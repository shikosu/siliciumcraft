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
 * à-coups, et un flux regarni par {@link RackPump}, ou seulement par le jeu, une fois par tick.
 */
class RackFeedTest {

    private static final double RATE_HZ = 48_000.0;
    private static final long MS_NS = 1_000_000L;
    /** Assez haut pour ne jamais ressembler à un silence. */
    private static final short LEVEL = 20_000;
    /** Avance moyenne admise : 75 ms de réglage, et un demi-pas de carte son. */
    private static final double MAX_LEAD_S = 0.090;
    private static final double MAX_LONG_LEAD_S = 0.165;

    /** Le jeu, la carte son et le fil de calcul, milliseconde par milliseconde. */
    private static final class Simulation {

        private final Random random = new Random(3);
        /** Vitesse de la carte son par rapport à l'horloge du processeur. */
        private final double cardSpeed;
        private final int cardStepMs;
        /** Temps entre deux remplissages, au moins et au plus. */
        private final int refillMs;
        private final int latestRefillMs;
        private long nowMs = 1_000;
        private final RackFeed feed;

        /** Tampons dans OpenAL ; le premier est entamé. */
        private final Deque<short[]> queue = new ArrayDeque<>();
        private int playedOfFirst;
        private int finished = RackFeed.QUEUED_BUFFERS;
        private double owed;
        private long nextRefillMs = nowMs + 50;
        /** Le flux s'est vidé : OpenAL s'arrête et le jeu ferme le canal. */
        private int dry;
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

        Simulation(double cardSpeed, int cardStepMs, int bufferSamples, int refillMs, int latestRefillMs) {
            this.cardSpeed = cardSpeed;
            this.cardStepMs = cardStepMs;
            this.refillMs = refillMs;
            this.latestRefillMs = latestRefillMs;
            this.feed = new RackFeed(nowMs * MS_NS, bufferSamples);
        }

        /** Un flux regarni par la pompe : 4 ms, et parfois 5 de plus. */
        static Simulation pumped(double cardSpeed, int cardStepMs) {
            return new Simulation(cardSpeed, cardStepMs, RackFeed.SHORT_BUFFER_SAMPLES, 4, 9);
        }

        /** Tout le jeu s'arrête, sauf la carte son. */
        void stall(int ms) {
            nextWakeMs = Math.max(nextWakeMs, nowMs + ms);
            nextRefillMs = Math.max(nextRefillMs, nowMs + ms);
        }

        Simulation run(double seconds) {
            for (long end = nowMs + Math.round(1_000 * seconds); nowMs < end; nowMs++) {
                if (computing && nowMs >= nextWakeMs) {
                    compute();
                    nextWakeMs = nowMs + 2 + random.nextInt(5); // une sieste de 2 ms, parfois bien plus longue
                }
                if (!paused) {
                    playCard();
                    if (nowMs >= nextRefillMs) {
                        refill();
                        nextRefillMs = nowMs + random.nextInt(refillMs, latestRefillMs + 1);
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
                    dry += queue.isEmpty() ? 1 : 0;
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
        private void refill() {
            for (; finished > 0; finished--) {
                short[] buffer = new short[feed.bufferSamples()];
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
    @DisplayName("Aucun trou, quels que soient la carte son et le rythme des remplissages")
    void steady() {
        for (double cardSpeed : new double[] {0.9995, 1.0, 1.0005}) {
            for (int cardStepMs : new int[] {1, 10, 21, 42}) {
                boolean isLarge = cardStepMs > 21;
                steady("carte à " + cardSpeed + ", pas de " + cardStepMs + " ms",
                        isLarge ? new Simulation(cardSpeed, cardStepMs, RackFeed.LONG_BUFFER_SAMPLES, 4, 9)
                                : Simulation.pumped(cardSpeed, cardStepMs),
                        isLarge ? MAX_LONG_LEAD_S : MAX_LEAD_S);
            }
        }
    }

    private static void steady(String name, Simulation simulation, double maxLeadS) {
        simulation.run(2.0);
        simulation.forgetMeasures();
        simulation.run(60.0);
        System.out.printf("%s : avance moyenne %.0f ms, au plus %.0f ms%n", name, 1.0e3 * simulation.meanLeadS(),
                1.0e3 * simulation.worstLead / RATE_HZ);
        assertEquals(0, simulation.feed.gaps(), name);
        assertEquals(0, simulation.dry, name);
        assertEquals(0, simulation.worstJump, name);
        assertTrue(simulation.meanLeadS() < maxLeadS, name);
    }

    @Test
    @DisplayName("Un arrêt de tout le jeu, de 20 ms, ne vide pas le flux et ne laisse pas de retard")
    void shortStall() {
        for (int cardStepMs : new int[] {1, 10, 21}) {
            Simulation simulation = Simulation.pumped(1.0, cardStepMs).run(2.0);
            for (int i = 0; i < 200; i++) {
                simulation.stall(20);
                simulation.run(0.107);
            }
            assertEquals(0, simulation.dry, "pas de " + cardStepMs + " ms");
            assertEquals(0, simulation.feed.gaps(), "pas de " + cardStepMs + " ms");
            simulation.forgetMeasures();
            simulation.run(2.0);
            assertTrue(simulation.meanLeadS() < MAX_LEAD_S, "avance de " + simulation.meanLeadS() + " s");
        }
    }

    @Test
    @DisplayName("Un calcul en retard donne un silence en fondu, puis le son revient")
    void lateComputing() {
        Simulation simulation = Simulation.pumped(1.0, 10).run(2.0);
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
    @DisplayName("Après une pause, le son reprend sans trou et l'avance redevient normale en 10 s")
    void pause() {
        Simulation simulation = Simulation.pumped(1.0, 10).run(2.0);
        simulation.forgetMeasures(); // la montée du début
        simulation.paused = true;
        simulation.computing = false;
        simulation.run(30.0);
        simulation.paused = false;
        simulation.computing = true;
        simulation.nextRefillMs = simulation.nowMs + 4;
        simulation.run(0.5);
        assertEquals(0, simulation.feed.gaps());
        assertEquals(0, simulation.worstJump);
        simulation.run(9.5);
        simulation.forgetMeasures();
        simulation.run(2.0);
        assertTrue(simulation.meanLeadS() < MAX_LEAD_S, "avance de " + simulation.meanLeadS() + " s");
        assertEquals(0, simulation.worstJump);
    }
}
