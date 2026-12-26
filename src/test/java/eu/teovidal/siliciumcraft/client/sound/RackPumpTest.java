package eu.teovidal.siliciumcraft.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayDeque;
import java.util.Queue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La pompe qui fait regarnir un flux par le fil du son. */
class RackPumpTest {

    private final RackPump pump = new RackPump();
    /** Le fil du son, qui n'avance que quand on le dit. */
    private final Queue<Runnable> soundThread = new ArrayDeque<>();
    private int refills;

    @Test
    @DisplayName("Une demande toutes les 4 ms au plus, et rien avant l'ouverture du flux")
    void period() {
        pump.ask(1_000_000_000L);
        pump.connect(soundThread::add, () -> refills++);
        for (long ns = 1_000_000_000L; ns < 1_100_000_000L; ns += 500_000L) {
            pump.ask(ns);
            while (!soundThread.isEmpty()) {
                soundThread.remove().run();
            }
        }
        assertEquals(25, refills);
    }

    @Test
    @DisplayName("Un fil du son occupé ne trouve qu'une demande à son retour")
    void busySoundThread() {
        pump.connect(soundThread::add, () -> refills++);
        for (long ns = 1_000_000_000L; ns < 1_100_000_000L; ns += 1_000_000L) {
            pump.ask(ns);
        }
        assertEquals(1, soundThread.size());
        soundThread.remove().run();
        pump.ask(1_100_000_000L);
        assertEquals(1, soundThread.size());
        assertEquals(1, refills);
    }
}
