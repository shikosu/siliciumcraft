package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;

/** Lecture des verdicts du banc dans les tests. */
final class Reports {

    private Reports() {
    }

    /** @return le module accepté, du genre attendu */
    static <T extends AudioModule> T accepted(Class<T> type, AudioSheet sheet) {
        AudioReport report = AudioBench.test(sheet.design());
        return assertInstanceOf(type, assertInstanceOf(AudioReport.Accepted.class, report, report::toString).module());
    }

    /** @return les valeurs du refus, après avoir vérifié sa raison */
    static List<String> refused(Reason reason, AudioSheet sheet) {
        AudioReport report = AudioBench.test(sheet.design());
        AudioReport.Rejected rejected = assertInstanceOf(AudioReport.Rejected.class, report);
        assertEquals(reason, rejected.reason(), rejected::toString);
        return rejected.values();
    }

    /** Vérifie une valeur à une tolérance relative près. */
    static void assertClose(double expected, double actual, double relative, String what) {
        assertEquals(expected, actual, Math.abs(expected) * relative, what);
    }
}
