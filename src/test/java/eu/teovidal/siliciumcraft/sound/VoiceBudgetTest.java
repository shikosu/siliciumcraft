package eu.teovidal.siliciumcraft.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class VoiceBudgetTest {

    private record Source(String kind, double distance) {
    }

    private static List<Source> choose(VoiceBudget budget, List<Source> sources) {
        return budget.choose(sources, Source::kind, Source::distance);
    }

    /** Une allée de cent tapis ne couvre pas le four qui travaille au bout. */
    @Test
    void aHundredConveyorsLeaveRoomForTheOven() {
        List<Source> sources = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            sources.add(new Source("conveyor", 1 + 0.1 * i));
        }
        sources.add(new Source("oven", 15));
        assertEquals(List.of(new Source("conveyor", 1), new Source("conveyor", 1.1), new Source("oven", 15)),
                choose(new VoiceBudget(2, 10), sources));
    }

    @Test
    void neverGoesOverTheTotal() {
        List<Source> sources = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            sources.add(new Source("kind" + i, 30 - i));
        }
        List<Source> chosen = choose(new VoiceBudget(2, 10), sources);
        assertEquals(10, chosen.size());
        assertEquals(1, chosen.getFirst().distance(), "la plus proche d'abord");
        assertEquals(10, chosen.getLast().distance());
    }

    @Test
    void silenceIsFine() {
        assertTrue(choose(new VoiceBudget(2, 10), List.of()).isEmpty());
    }
}
