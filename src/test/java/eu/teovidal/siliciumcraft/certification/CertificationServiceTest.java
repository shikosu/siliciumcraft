package eu.teovidal.siliciumcraft.certification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;

class CertificationServiceTest {

    private static final CertificationReport DONE =
            new CertificationReport.Failed("add", 0, 0, 0, eu.teovidal.siliciumcraft.sim.cpu.cert.Field.RD, 1, 2);

    /** Un seul pas par tour : l'alternance est visible. */
    private final CertificationService service = new CertificationService("test-certification", 0);
    private final List<String> calls = new CopyOnWriteArrayList<>();

    @AfterEach
    void stop() {
        service.stop();
    }

    /** Essai qui finit après {@code steps} pas, ou jamais si {@code steps} vaut 0. */
    private final class Fake implements CertificationService.Trial {
        private final String name;
        private final int steps;
        private int done;

        private Fake(String name, int steps) {
            this.name = name;
            this.steps = steps;
        }

        @Override
        public Optional<CertificationReport> advance(int work) {
            calls.add(name + " " + Thread.currentThread().getName() + " " + Thread.currentThread().getPriority());
            done++;
            return done == steps ? Optional.of(DONE) : Optional.empty();
        }

        @Override
        public int testsDone() {
            return done;
        }

        @Override
        public void release() {
            calls.add(name + " libéré");
        }
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, "attente trop longue");
            Thread.sleep(1);
        }
    }

    @Test
    @DisplayName("Deux bancs à tour de rôle, sur un seul fil de basse priorité")
    void takesTurns() throws InterruptedException {
        CountDownLatch bothQueued = new CountDownLatch(1);
        CertificationService.Job first = service.submit(() -> {
            try {
                bothQueued.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            return new Fake("a", 3);
        });
        CertificationService.Job second = service.submit(() -> new Fake("b", 3));
        service.setRunning(first, true);
        service.setRunning(second, true);
        service.setRunning(second, true); // rappelée à chaque tick : ne s'inscrit pas deux fois
        bothQueued.countDown();
        await(() -> first.report().isPresent() && second.report().isPresent());

        String tail = " test-certification " + Thread.MIN_PRIORITY;
        assertEquals(List.of("a" + tail, "b" + tail, "a" + tail, "b" + tail, "a" + tail, "b" + tail), calls);
        assertEquals(3, first.testsDone());
        assertEquals(DONE, second.report().orElseThrow());
    }

    @Test
    @DisplayName("Suspendu, l'essai n'avance pas ; repris, il continue ; annulé, il s'arrête")
    void suspendsAndCancels() throws InterruptedException {
        CertificationService.Job job = service.submit(() -> new Fake("a", 0));
        Thread.sleep(20);
        assertTrue(calls.isEmpty());

        service.setRunning(job, true);
        await(() -> job.testsDone() > 2);
        service.setRunning(job, false);
        Thread.sleep(20);
        int paused = calls.size();
        Thread.sleep(20);
        assertEquals(paused, calls.size());

        service.setRunning(job, true);
        await(() -> calls.size() > paused);
        service.cancel(job);
        Thread.sleep(20);
        int cancelled = calls.size();
        service.setRunning(job, true);
        Thread.sleep(20);
        assertEquals(cancelled, calls.size());
        assertTrue(job.report().isEmpty());
    }

    @Test
    @DisplayName("Une exception devient un échec interne, et le fil sert encore")
    void survivesAnException() throws InterruptedException {
        CertificationService.Job broken = service.submit(() -> {
            throw new IllegalStateException("panne voulue par le test");
        });
        CertificationService.Job error = service.submit(() -> {
            throw new StackOverflowError("pile voulue par le test");
        });
        CertificationService.Job sound = service.submit(() -> new Fake("a", 1));
        service.setRunning(broken, true);
        service.setRunning(error, true);
        service.setRunning(sound, true);
        await(() -> sound.report().isPresent());

        assertInstanceOf(CertificationReport.Crashed.class, broken.report().orElseThrow());
        assertInstanceOf(CertificationReport.Crashed.class, error.report().orElseThrow());
    }

    @Test
    @DisplayName("Arrêt puis nouvel essai : un nouveau fil")
    void stopsAndRestarts() throws InterruptedException {
        CertificationService.Job endless = service.submit(() -> new Fake("a", 0));
        service.setRunning(endless, true);
        await(() -> endless.testsDone() > 0);
        service.stop();
        Thread.sleep(20);
        int stopped = calls.size();
        Thread.sleep(20);
        assertEquals(stopped, calls.size());

        CertificationService.Job next = service.submit(() -> new Fake("b", 2));
        service.setRunning(next, true);
        await(() -> next.report().isPresent());
    }

    @Test
    @DisplayName("Quatre essais en mémoire au plus ; un essai suspendu ou annulé cède sa place, puis reprend")
    void boundsLoadedTrials() throws InterruptedException {
        List<CertificationService.Job> endless = new ArrayList<>();
        for (int i = 0; i < CertificationService.MAX_LOADED; i++) {
            String name = "a" + i;
            endless.add(service.submit(() -> new Fake(name, 0)));
            service.setRunning(endless.get(i), true);
        }
        await(() -> endless.stream().allMatch(job -> job.testsDone() > 0));

        AtomicInteger created = new AtomicInteger();
        CertificationService.Job late = service.submit(() -> {
            created.incrementAndGet();
            return new Fake("b", 0);
        });
        CertificationService.Job last = service.submit(() -> {
            created.incrementAndGet();
            return new Fake("c", 1);
        });
        service.setRunning(late, true);
        service.setRunning(last, true);
        Thread.sleep(30);
        assertEquals(0, created.get(), "essai chargé en trop");

        service.setRunning(endless.get(0), false);
        await(() -> late.testsDone() > 0);
        assertTrue(calls.contains("a0 libéré"));
        assertEquals(1, created.get());

        service.cancel(endless.get(1));
        await(() -> last.report().isPresent());

        int before = endless.get(0).testsDone();
        service.setRunning(endless.get(0), true); // la place rendue par le dernier
        await(() -> endless.get(0).testsDone() > before);
    }
}
