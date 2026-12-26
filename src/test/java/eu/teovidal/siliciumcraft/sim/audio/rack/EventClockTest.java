package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EventClockTest {

    private static final int MS = ModuleVoice.RATE_HZ / 1000;
    private static final int STEP = 250 * MS;

    private final EventClock clock = new EventClock();

    @Test
    @DisplayName("Avec 80 ms de gigue, une suite régulière reste régulière à l'échantillon près")
    void jitterIsHidden() {
        Random random = new Random(5);
        long date = 1_000_000_000L; // le monde existe depuis longtemps
        long before = clock.due(date, 0);
        for (int i = 1; i < 2_000; i++) {
            long now = (long) i * STEP + random.nextInt(80 * MS);
            long due = clock.due(date + (long) i * STEP, now);
            assertTrue(due >= now);
            assertEquals(STEP, due - before);
            before = due;
        }
    }

    @Test
    @DisplayName("Un serveur à moitié vitesse joue à moitié vitesse, jamais dans le passé")
    void aSlowServerSlowsTheMusic() {
        long before = clock.due(0, 0);
        for (int i = 1; i < 100; i++) {
            long now = 2L * i * STEP;
            long due = clock.due((long) i * STEP, now);
            assertTrue(due >= now);
            if (i > 1) {
                assertEquals(2 * STEP, due - before);
            }
            before = due;
        }
    }

    @Test
    @DisplayName("Après un retard passager de 400 ms, l'écoute redevient directe en une douzaine de secondes, sans presser de plus de 5 %")
    void aPassingDelayIsForgotten() {
        long before = clock.due(0, 400 * MS);
        assertEquals(500 * MS, before);
        for (int i = 1; i <= 50; i++) {
            long due = clock.due((long) i * STEP, (long) i * STEP);
            assertTrue(due - before >= STEP - STEP / EventClock.CATCH_UP_DIVISOR && due - before <= STEP, "pas " + i);
            before = due;
        }
        assertEquals(EventClock.MARGIN_SAMPLES, before - 50L * STEP);
    }

    @Test
    @DisplayName("Une date absurde ne fait jamais attendre plus d'une seconde")
    void absurdDates() {
        long[] dates = {0, Long.MAX_VALUE, Long.MIN_VALUE, -1, 48_000_000_000L, 47_999_990_000L, 0};
        for (long now = 0; now < 20_000; now += 1_000) {
            for (long date : dates) {
                long due = clock.due(date, now);
                assertTrue(due >= now && due <= now + EventClock.LOST_SAMPLES, date + " à " + now + " : " + due);
            }
        }
    }
}
