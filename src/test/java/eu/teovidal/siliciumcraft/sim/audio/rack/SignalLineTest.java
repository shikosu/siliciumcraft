package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignalLineTest {

    private static final int MS = ModuleVoice.RATE_HZ / 1000;
    /** Moment du gel, dans {@link #afterAFreeze}. */
    private static final int FREEZE_AT_MS = 2_000;

    private final SignalLine<String> line = new SignalLine<>("silence");

    /** @return les valeurs prises l'une après l'autre, avec l'échantillon où chacune commence */
    private List<String> heard(long from, long to) {
        List<String> heard = new ArrayList<>();
        String before = null;
        for (long now = from; now < to; now += RackPlayer.BLOCK) {
            String value = line.value(now);
            if (!value.equals(before)) {
                heard.add(value + "@" + now);
                before = value;
            }
        }
        return heard;
    }

    @Test
    @DisplayName("Un clic plus court qu'un bloc s'entend quand même")
    void aShortClickIsHeard() {
        line.now("do");
        line.now("rien");
        line.now("ré");
        assertEquals(List.of("do@0", "rien@480", "ré@960"), heard(0, 4_800));
    }

    @Test
    @DisplayName("Une valeur immédiate efface les datées qui attendent, pas les immédiates")
    void nowForgetsWhatWasWaiting() {
        line.at(0, "vieille");
        assertEquals(List.of("silence@0"), heard(0, 960));
        line.now("do");
        line.now("rien");
        assertEquals(List.of("do@960", "rien@1440"), heard(960, 48_000));
    }

    @Test
    @DisplayName("Repartir oublie les notes et l'horloge d'avant")
    void beginForgetsThePast() {
        line.at(0, "vieille");
        heard(0, 960);
        line.at(48_000, "vieille encore");
        line.begin("présent");
        line.at(1_000_000, "note"); // 100 ms d'avance, comme au premier jour
        assertEquals(List.of("présent@960", "note@5760"), heard(960, 60_000));
    }

    /**
     * Un serveur se fige puis rattrape ses ticks à toute vitesse. Une note tous les 250 ms, ouverte 150 ms.
     *
     * @return l'instant où chaque valeur est prise, en millisecondes ; paire = ouverte, impaire = fermée
     */
    private static Map<Integer, Double> afterAFreeze(int freezeMs) {
        SignalLine<Integer> notes = new SignalLine<>(-1);
        Map<Integer, Double> heard = new LinkedHashMap<>();
        int sent = 0;
        for (long now = 0; now < 15_000L * MS; now += RackPlayer.BLOCK) {
            while (sent < 100) {
                int dateMs = 250 * (sent / 2) + 150 * (sent % 2);
                double arrivalMs = dateMs < FREEZE_AT_MS ? dateMs
                        : Math.max(dateMs, FREEZE_AT_MS + freezeMs + (dateMs - FREEZE_AT_MS) / 25.0);
                if (arrivalMs * MS > now) {
                    break;
                }
                notes.at((long) dateMs * MS, sent++);
            }
            heard.putIfAbsent(notes.value(now), now / (double) MS);
        }
        heard.remove(-1);
        return heard;
    }

    @Test
    @DisplayName("Après un gel du serveur, les notes gardent leur rythme à 6 % près ; au-delà de 1 s, les plus vieilles sont sautées")
    void noBurstAfterAFreeze() {
        for (int freezeMs : new int[] {200, 400, 900, 1_900, 5_000}) {
            Map<Integer, Double> heard = afterAFreeze(freezeMs);
            List<Integer> values = List.copyOf(heard.keySet());
            for (int i = 1; i < values.size(); i++) {
                int value = values.get(i);
                if (value - values.get(i - 1) > 1) {
                    continue; // gel de plus de 1 s : des notes trop vieilles ont été sautées, la reprise peut être serrée
                }
                double wantedMs = value % 2 == 1 ? 150.0 : 100.0;
                double stepMs = heard.get(value) - heard.get(value - 1);
                assertTrue(stepMs > 0.94 * wantedMs, "gel de " + freezeMs + " ms, valeur " + value + " : " + stepMs + " ms");
            }
            assertEquals(99, values.getLast());
            if (freezeMs < 1_000) {
                assertEquals(100, values.size(), "gel de " + freezeMs + " ms : notes perdues");
            }
        }
    }

    @Test
    @DisplayName("Cent touches à la même date, presque une seconde en avance : la dernière n'attend pas plus d'une seconde")
    void aCheatingClientDelaysNothing() {
        line.at(0, "début");
        line.value(0);
        for (int i = 0; i < 127; i++) {
            line.at(900 * MS, "touche " + i);
        }
        line.value(RackPlayer.BLOCK);
        assertEquals("touche 126", line.value(RackPlayer.BLOCK + EventClock.LOST_SAMPLES));
    }

    @Test
    @DisplayName("Rien n'est calculé pendant une heure : seules les dernières valeurs restent")
    void aLongSilenceKeepsLittle() {
        for (int tick = 0; tick < 72_001; tick++) {
            line.at(tick * 2_400L, "v" + tick);
        }
        heard(0, 48_000);
        assertEquals("v72000", line.value(100 * 48_000L));
    }
}
