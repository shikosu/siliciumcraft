package eu.teovidal.siliciumcraft.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.audio.rack.SlotStatus;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Quels racks on entend, d'où, et ce qui se passe quand le jeu coupe un son. Le monde et le moteur de son sont faux. */
class RackLanesTest {

    private static final Vec3 EAR = new Vec3(0.5, 0.5, 0.5);

    /** Un rack comme la {@code BlockEntity} le montrera. */
    private static final class FakeRack implements AudioRackView {

        private RackState state = RackSamples.synth();
        private boolean playing = true;
        private List<BlockPos> speakers;

        FakeRack(BlockPos... speakers) {
            this.speakers = List.of(speakers);
        }

        @Override
        public RackState state() {
            return state;
        }

        @Override
        public boolean isPlaying() {
            return playing;
        }

        @Override
        public List<BlockPos> speakers() {
            return speakers;
        }

        private RackSignals signals = RackSignals.NONE;

        @Override
        public RackSignals signals() {
            return signals;
        }

        @Override
        public void receive(RackSignals received) {
            signals = received;
        }

        @Override
        public Optional<BlockPos> keyboard() {
            return Optional.empty();
        }

        @Override
        public void apply(RackEdit edit) {
            state = state.edit(edit).orElse(state);
        }
    }

    /** Ce que fait {@code SoundEngine} d'un son en flux : quatre tampons, puis un à chaque tick, ou à la demande. */
    private static final class Playing {

        private final RackVoice voice;
        private final AudioStream stream;
        private volatile int peak;
        /** Échantillons du dernier tampon lu. */
        private int samples;
        private int buffers;
        private boolean pumped;
        private long startNs;

        Playing(RackVoice voice) {
            this.voice = voice;
            this.stream = voice.getStream(null, voice.getSound(), false).join();
            for (int i = 0; i < RackFeed.QUEUED_BUFFERS; i++) {
                pump();
            }
        }

        void pump() {
            try {
                ByteBuffer bytes = stream.read(2 * 48_000);
                buffers++;
                samples = bytes.remaining() / Short.BYTES;
                while (bytes.hasRemaining()) {
                    peak = Math.max(peak, Math.abs(bytes.getShort()));
                }
            } catch (IOException impossible) {
                throw new UncheckedIOException(impossible);
            }
        }

        /** Désormais, la pompe remplace les tampons, que la carte son joue en temps réel. */
        void connect(Executor soundThread) {
            pumped = true;
            startNs = System.nanoTime();
            voice.connect(soundThread, () -> {
                long finished = (System.nanoTime() - startNs) * 48_000 / 1_000_000_000L / samples;
                while (buffers < finished + RackFeed.QUEUED_BUFFERS) {
                    pump();
                }
            });
        }

        /** Rien ne l'a regarni, ou presque, pendant ses quatre tampons : le jeu le regarnit et le ferme. */
        void starve() throws InterruptedException {
            Thread.sleep(RackFeed.QUEUED_BUFFERS * samples / 48 - 10);
            pump();
            close();
        }

        void close() {
            try {
                stream.close();
            } catch (IOException impossible) {
                throw new UncheckedIOException(impossible);
            }
        }
    }

    private final Map<BlockPos, AudioRackView> world = new HashMap<>();
    private final List<Playing> channels = new ArrayList<>();
    private int asked;
    private boolean accepting = true;
    private boolean audible = true;
    private final RackLanes lanes = new RackLanes(voice -> {
        asked++;
        if (accepting) {
            channels.add(new Playing(voice));
        }
    });

    private FakeRack rack(int x) {
        FakeRack rack = new FakeRack(new BlockPos(x, 0, 0));
        world.put(new BlockPos(x, 5, 0), rack);
        return rack;
    }

    private boolean isHeard(int x) {
        return lanes.status(new BlockPos(x, 5, 0)).isPresent();
    }

    /** Des ticks du jeu, sans attendre 50 ms entre deux. */
    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            channels.removeIf(channel -> {
                channel.voice.tick();
                if (channel.voice.isStopped()) {
                    channel.close();
                    return true;
                }
                if (!channel.pumped) {
                    channel.pump();
                }
                return false;
            });
            lanes.choose(world, EAR);
            lanes.tick(world::get, EAR, audible);
        }
    }

    private static long threads(String name) {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().equals(name)).count();
    }

    @AfterEach
    void close() throws InterruptedException {
        lanes.close();
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (threads("SiliciumCraft rack sound") + threads("SiliciumCraft rack workshop") > 0) {
            assertTrue(System.nanoTime() < deadline, "un fil survit à la fermeture");
            Thread.sleep(2);
        }
    }

    @Test
    @DisplayName("Quatre racks au plus, les plus proches ; ni les éteints, ni ceux sans haut-parleur, ni les lointains")
    void nearestFour() {
        for (int x : new int[] {3, 6, 9, 12, 15, 40}) {
            rack(x);
        }
        rack(1).playing = false;
        rack(2).speakers = List.of();
        ticks(5);
        assertEquals(List.of(3, 6, 9, 12), IntStream.range(0, 50).filter(this::isHeard).boxed().toList());
        assertEquals(4, channels.size());
        // Un cinquième à peine plus proche n'évince personne ; bien plus proche, si, quand le sortant s'est éteint.
        rack(11);
        ticks(10);
        assertTrue(isHeard(12) && !isHeard(11));
        rack(5);
        ticks(10);
        assertTrue(isHeard(5) && !isHeard(12));
        assertEquals(4, channels.size());
    }

    @Test
    @DisplayName("Le son change de haut-parleur en silence, et seulement si l'autre est nettement plus proche")
    void speakers() {
        BlockPos left = new BlockPos(-6, 0, 0);
        BlockPos right = new BlockPos(5, 0, 0);
        FakeRack rack = new FakeRack(left);
        world.put(new BlockPos(0, 5, 0), rack);
        ticks(5);
        RackVoice voice = channels.getFirst().voice;
        rack.speakers = List.of(left, right);
        ticks(10);
        assertEquals(left.getCenter().x, voice.getX(), "un bloc d'écart ne suffit pas");
        rack.speakers = List.of(left, new BlockPos(2, 0, 0));
        double x = voice.getX();
        for (int i = 0; i < 10; i++) {
            ticks(1);
            if (voice.getX() != x) {
                assertEquals(0.0F, voice.getVolume(), "déplacé alors qu'on l'entendait");
                x = voice.getX();
            }
        }
        assertEquals(2.5, x);
        assertEquals(1.0F, voice.getVolume());
        rack.speakers = List.of(left); // celui qui jouait est cassé
        ticks(10);
        assertEquals(left.getCenter().x, voice.getX());
        assertSame(voice, channels.getFirst().voice);
        assertEquals(1, asked, "toujours le même flux");
    }

    @Test
    @DisplayName("Rack cassé, déchargé ou éteint : le son descend, puis le fil de calcul s'arrête")
    void gone() throws InterruptedException {
        FakeRack rack = rack(3);
        ticks(5);
        rack.playing = false;
        ticks(10);
        assertFalse(isHeard(3));
        assertTrue(channels.isEmpty());
        rack.playing = true;
        ticks(5);
        assertTrue(isHeard(3));
        world.clear();
        ticks(2);
        assertTrue(channels.getFirst().voice.getVolume() < 1.0F && isHeard(3), "en train de s'éteindre");
        ticks(10);
        assertFalse(isHeard(3));
        assertTrue(channels.isEmpty());
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (threads("SiliciumCraft rack sound") > 0) { // sans attendre la fermeture
            assertTrue(System.nanoTime() < deadline, "le fil de calcul tourne à vide");
            Thread.sleep(2);
        }
    }

    @Test
    @DisplayName("Volume à zéro : aucun flux ; remonté, le son revient")
    void muted() {
        rack(3);
        audible = false;
        ticks(30);
        assertEquals(0, asked);
        assertEquals(0.0, lanes.status(new BlockPos(3, 5, 0)).orElseThrow().level());
        audible = true;
        ticks(5);
        assertEquals(1, asked);
        // Le jeu coupe lui-même les sons quand le volume passe à zéro.
        audible = false;
        channels.removeFirst().close();
        ticks(50);
        assertEquals(1, asked);
        audible = true;
        ticks(5);
        assertEquals(2, asked);
        assertEquals(1, channels.size());
    }

    @Test
    @DisplayName("Le bus arrive au lecteur ; après un silence, on entend le présent et non le passé")
    void signals() throws InterruptedException {
        FakeRack rack = rack(3);
        BlockPos at = new BlockPos(3, 5, 0);
        int gate = 1 << 8;
        rack.apply(new RackEdit.Plug(RackSource.GATE_A.origin(), RackSamples.ADSR, JackSignal.GATE));
        audible = false;
        ticks(3);
        RackPlayer player = lanes.player(at).orElseThrow();
        while (player.status().slots().stream().anyMatch(SlotStatus::measuring)) {
            Thread.sleep(1);
        }
        for (int tick = 0; tick < 40; tick++) { // personne ne calcule
            player.bus(50L * tick, new BusWord(0, tick % 2 == 0 ? gate : 0, 0));
        }
        rack.receive(RackSignals.NONE.with(new BusWord(0, gate, 0)));
        ticks(1);
        short[] block = new short[RackPlayer.BLOCK];
        double quietest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 1_500; i++) { // 1 s : l'attaque dure 20 ms
            player.render(block, block.length);
            quietest = i < 150 ? quietest : Math.min(quietest, player.status().level());
        }
        assertTrue(quietest > 0.1, "la porte est ouverte et le reste : " + quietest);
        assertEquals(Optional.empty(), lanes.player(new BlockPos(9, 5, 0)));
    }

    @Test
    @DisplayName("Un flux refusé, coupé ou oublié par le jeu est rouvert, sans insister à chaque tick")
    void lostStreams() {
        rack(3);
        accepting = false; // les 8 voies de flux du jeu sont prises
        ticks(100);
        assertTrue(asked >= 5 && asked <= 10, asked + " demandes en 100 ticks");
        accepting = true;
        ticks(15);
        assertEquals(1, channels.size());
        channels.removeFirst().close(); // coupé à peine ouvert : on n'insiste pas
        ticks(5);
        assertEquals(0, channels.size());
        ticks(50);
        assertEquals(1, channels.size());
        channels.removeFirst().close(); // ressources rechargées
        ticks(3);
        assertEquals(1, channels.size());
        assertEquals(RackFeed.SHORT_BUFFER_SAMPLES, channels.getFirst().samples, "coupé par le jeu, pas vidé");
        RackVoice forgotten = channels.removeFirst().voice; // jamais fermé : seul le silence du jeu le dit
        ticks(40);
        assertEquals(1, channels.size());
        assertEquals(RackFeed.SHORT_BUFFER_SAMPLES, channels.getFirst().samples);
        assertTrue(forgotten.isStopped());
    }

    @Test
    @DisplayName("Deux flux vidés en une minute : tampons plus longs, jusqu'à 32 ms ; une minute calme les raccourcit")
    void starvedStreams() throws InterruptedException {
        rack(3);
        ticks(10);
        int[] expected = {RackFeed.SHORT_BUFFER_SAMPLES, 2 * RackFeed.SHORT_BUFFER_SAMPLES, RackFeed.LONG_BUFFER_SAMPLES};
        for (int samples : expected) {
            channels.removeFirst().starve();
            ticks(20);
            assertEquals(samples, channels.getFirst().samples);
        }
        ticks(1_200);
        channels.removeFirst().close();
        ticks(20);
        assertEquals(RackFeed.SHORT_BUFFER_SAMPLES, channels.getFirst().samples);
    }

    @Test
    @DisplayName("En temps réel, le vrai fil de calcul remplit les tampons par la pompe, et un geste s'entend")
    void inRealTime() throws InterruptedException {
        try (ExecutorService soundThread = Executors.newSingleThreadExecutor()) {
            inRealTime(soundThread);
        }
    }

    private void inRealTime(Executor soundThread) throws InterruptedException {
        FakeRack rack = rack(3);
        rack.apply(new RackEdit.SetLevel(RackSamples.ADSR, JackSignal.GATE, 0.0));
        ticks(3);
        Playing channel = channels.getFirst();
        channel.connect(soundThread);
        for (int i = 0; i < 10; i++) {
            Thread.sleep(32);
            ticks(1);
        }
        assertEquals(0, channel.peak, "porte fermée");
        rack.apply(new RackEdit.SetLevel(RackSamples.ADSR, JackSignal.GATE, RackState.GATE_OPEN_V));
        for (int i = 0; i < 15; i++) {
            Thread.sleep(32);
            ticks(1);
        }
        assertTrue(channel.peak > 5_000, "crête de " + channel.peak);
        assertEquals(1, asked);
        assertTrue(lanes.status(new BlockPos(3, 5, 0)).orElseThrow().level() > 0.1);
        // En pause, le fil ne calcule plus ; le jeu ne lit plus. Au retour, le son continue.
        lanes.setPaused(true);
        Thread.sleep(100);
        channel.startNs += 100_000_000L;
        lanes.setPaused(false);
        channel.peak = 0;
        for (int i = 0; i < 5; i++) {
            Thread.sleep(32);
            ticks(1);
        }
        assertTrue(channel.peak > 5_000);
    }
}
