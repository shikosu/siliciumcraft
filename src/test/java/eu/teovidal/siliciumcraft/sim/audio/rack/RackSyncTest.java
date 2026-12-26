package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import org.junit.jupiter.api.Test;

/**
 * Un serveur et ses joueurs, reliés par des files à retard variable, un tour par tick. Les règles sont celles de la
 * {@code BlockEntity} et de la façade.
 */
class RackSyncTest {

    private static final int VCF = 1;
    private static final int ADSR = 3;
    private static final JackSignal GATE = JackSignal.GATE;

    /** Ce qui voyage : du joueur, un geste et son numéro ; du serveur, un geste, des réglages ou tout le rack. */
    private record Message(long arrival, RackEdit edit, RackSettings settings, RackState full, int number) {
    }

    /** Une file d'un joueur au serveur, ou l'inverse : les retards changent, l'ordre non. */
    private static final class Wire {

        private final Deque<Message> messages = new ArrayDeque<>();
        private long lastArrival;

        void send(long tick, int delay, RackEdit edit, RackSettings settings, RackState full, int number) {
            lastArrival = Math.max(lastArrival, tick + delay);
            messages.add(new Message(lastArrival, edit, settings, full, number));
        }

        Message next(long tick) {
            return messages.isEmpty() || messages.peek().arrival() > tick ? null : messages.remove();
        }
    }

    private static final class Player {

        private final RackSync.Player sync = new RackSync.Player();
        private final Wire up = new Wire();
        private final Wire down = new Wire();
        private RackState state = rack();
        private boolean holdsGate;
        /** Bouton tourné depuis le dernier tick : appliqué ici, pas encore envoyé. */
        private RackEdit turned;
    }

    private static RackState rack() {
        SchematicDesign design = SchematicDesign.EMPTY.withParts(
                List.of(new Part("potentiometer", 0, 0, Orientation.R0, "RV1", Map.of())));
        RackState state = RackState.empty();
        for (int slot = 0; slot < AudioSamples.modules().size(); slot++) {
            state = state.withModule(slot, Optional.of(new RackModule(AudioSamples.modules().get(slot), design)));
        }
        return state;
    }

    /** @param stalls coupures de 3 s, de temps en temps */
    private record Network(int leastDelay, int mostDelay, boolean stalls) {

        int delay(Random random) {
            int delay = leastDelay + random.nextInt(mostDelay - leastDelay + 1);
            return stalls && random.nextInt(40) == 0 ? delay + 60 : delay;
        }
    }

    private final RackSync.Server<Player> server = new RackSync.Server<>();
    private final List<Player> players = new ArrayList<>();
    private RackState truth = rack();
    private Random random;
    private Network network;

    private void act(Player player, RackEdit edit, long tick) {
        Optional<RackState> after = player.state.edit(edit);
        if (after.isEmpty() && !edit.closesGate()) {
            return;
        }
        player.state = after.orElse(player.state);
        player.up.send(tick, network.delay(random), edit, null, null, player.sync.next());
    }

    /** Le bouton tourné part à la fin du tick, ou juste avant de recevoir des réglages. */
    private void sendTurned(Player player, long tick) {
        if (player.turned != null) {
            player.up.send(tick, network.delay(random), player.turned, null, null, player.sync.next());
            player.turned = null;
        }
    }

    private void tick(long tick) {
        for (Player player : players) {
            for (Message message = player.down.next(tick); message != null; message = player.down.next(tick)) {
                if (message.full() != null) {
                    player.state = new RackState(message.full().modules(),
                            player.sync.isWaiting() ? player.state.settings() : message.full().settings());
                } else if (message.edit() != null) {
                    player.state = player.state.edit(message.edit()).orElse(player.state);
                } else {
                    sendTurned(player, tick);
                    if (player.sync.accepts(message.number())) {
                        player.state = new RackState(player.state.modules(), message.settings());
                    }
                }
            }
        }
        for (Player player : players) {
            for (Message message = player.up.next(tick); message != null; message = player.up.next(tick)) {
                server.heard(player, message.number(), tick);
                Optional<RackState> after = truth.edit(message.edit());
                if (after.isPresent()) {
                    truth = after.get();
                    for (Player other : players) {
                        if (other != player) {
                            other.down.send(tick, network.delay(random), message.edit(), null, null, 0);
                        }
                    }
                }
            }
        }
        if (server.isDue(tick)) {
            for (Player player : players) {
                player.down.send(tick, network.delay(random), null, truth.settings(), null, server.lastHeard(player));
            }
            server.sent();
        }
    }

    private RackEdit anyEdit() {
        return switch (random.nextInt(8)) {
            case 0 -> new RackEdit.SetVolume(random.nextInt(100) / 100.0);
            case 1 -> new RackEdit.TurnPot(random.nextInt(3), 0, random.nextInt(100) / 100.0);
            case 2 -> new RackEdit.SetLevel(VCF, JackSignal.CONTROL, random.nextInt(50) / 10.0);
            case 3 -> new RackEdit.Plug(random.nextInt(4), VCF, JackSignal.CONTROL);
            case 4 -> new RackEdit.Unplug(VCF, JackSignal.CONTROL);
            case 5 -> new RackEdit.PlugOutput(random.nextInt(4) - 1);
            case 6 -> new RackEdit.Plug(0, ADSR, GATE);
            default -> new RackEdit.Unplug(ADSR, GATE);
        };
    }

    /** Dix secondes de gestes au hasard sur les mêmes boutons, puis le calme. */
    @Test
    void everyoneEndsInTheStateOfTheServer() {
        for (Network tried : List.of(new Network(0, 2, false), new Network(1, 8, false), new Network(25, 30, false),
                new Network(1, 3, true))) {
            for (int seed = 0; seed < 300; seed++) {
                random = new Random(seed);
                network = tried;
                truth = rack();
                players.clear();
                players.addAll(List.of(new Player(), new Player()));
                for (long tick = 0; tick < 600; tick++) {
                    for (Player player : players) {
                        if (player.holdsGate && (tick >= 200 || random.nextInt(5) == 0)) {
                            act(player, new RackEdit.SetLevel(ADSR, GATE, 0.0), tick);
                            player.holdsGate = false;
                        } else if (tick < 200 && random.nextInt(6) == 0) {
                            act(player, anyEdit(), tick);
                        } else if (tick < 200 && !player.holdsGate && random.nextInt(12) == 0
                                && player.state.settings().source(ADSR, GATE).isEmpty()) {
                            act(player, new RackEdit.SetLevel(ADSR, GATE, RackState.GATE_OPEN_V), tick);
                            player.holdsGate = true;
                        }
                    }
                    if (tick < 200 && random.nextInt(50) == 0) { // un module change : tout le rack part
                        truth = truth.withModule(2, truth.modules().get(2).isPresent() ? Optional.empty()
                                : rack().modules().get(2));
                        for (Player player : players) {
                            player.down.send(tick, network.delay(random), null, null, truth, 0);
                        }
                    }
                    tick(tick);
                }
                String where = tried + ", graine " + seed;
                assertEquals(0.0, truth.settings().levelV(ADSR, GATE), "porte ouverte sans personne : " + where);
                for (Player player : players) {
                    assertEquals(truth.settings(), player.state.settings(), where);
                    assertEquals(truth.modules(), player.state.modules(), where);
                }
            }
        }
    }

    /** Seul au poussoir : les réglages envoyés par le serveur ne ferment ni ne rouvrent jamais la porte. */
    @Test
    void aLonePlayerNeverHearsAGateMoveByItself() {
        for (int seed = 0; seed < 200; seed++) {
            random = new Random(seed);
            network = new Network(1, 6, false);
            truth = rack();
            players.clear();
            Player player = new Player();
            players.add(player);
            long next = 0;
            for (long tick = 0; tick < 600; tick++) {
                tick(tick);
                assertEquals(player.holdsGate, player.state.settings().levelV(ADSR, GATE) > 0.0,
                        "graine " + seed + ", tick " + tick);
                if (tick == next) {
                    player.holdsGate = !player.holdsGate;
                    act(player, new RackEdit.SetLevel(ADSR, GATE, player.holdsGate ? RackState.GATE_OPEN_V : 0.0), tick);
                    next = tick + 1 + random.nextInt(24);
                }
            }
        }
    }

    /** Seul à tourner un bouton, par crans : aucun cran ne revient en arrière. */
    @Test
    void aLonePlayerNeverSeesAKnobGoBack() {
        for (int seed = 0; seed < 200; seed++) {
            random = new Random(seed);
            network = new Network(1, 3, false);
            truth = rack();
            players.clear();
            Player player = new Player();
            players.add(player);
            double wanted = truth.settings().volume();
            for (long tick = 0; tick < 1200; tick++) {
                if (tick < 1000 && random.nextInt(12) == 0) { // entre deux ticks : la souris
                    wanted = random.nextInt(1000) / 1000.0;
                    player.turned = new RackEdit.SetVolume(wanted);
                    player.state = player.state.edit(player.turned).orElseThrow();
                }
                tick(tick);
                sendTurned(player, tick);
                assertEquals(wanted, player.state.settings().volume(), "graine " + seed + ", tick " + tick);
            }
            assertEquals(truth.settings(), player.state.settings());
        }
    }

    /** Un autre joueur retire un module juste après l'appui : le rack entier arrive, mais la note tient. */
    @Test
    void aHeldGateSurvivesAModuleChange() {
        for (int seed = 0; seed < 300; seed++) {
            random = new Random(seed);
            network = new Network(1, 3, false);
            truth = rack();
            players.clear();
            Player player = new Player();
            players.add(player);
            for (long tick = 0; tick < 100; tick++) {
                if (tick == 20) {
                    act(player, new RackEdit.SetLevel(ADSR, GATE, RackState.GATE_OPEN_V), tick);
                }
                if (tick == 20 + seed % 5) {
                    truth = truth.withModule(2, Optional.empty());
                    player.down.send(tick, network.delay(random), null, null, truth, 0);
                }
                tick(tick);
                assertEquals(tick >= 20, player.state.settings().levelV(ADSR, GATE) > 0.0,
                        "graine " + seed + ", tick " + tick);
            }
            assertEquals(truth, player.state);
        }
    }

    @Test
    void settingsLeaveSoonAfterTheFirstGestureAndOnlyOnce() {
        RackSync.Server<String> sync = new RackSync.Server<>();
        assertTrue(!sync.isDue(1000));
        sync.heard("A", 7, 100);
        sync.heard("A", 8, 109); // un bouton tourné sans arrêt ne repousse pas l'envoi
        assertTrue(!sync.isDue(109) && sync.isDue(100 + RackSync.SETTLE_TICKS));
        assertEquals(8, sync.lastHeard("A"));
        assertEquals(0, sync.lastHeard("B"));
        sync.sent();
        assertTrue(!sync.isDue(1000));
        assertEquals(0, sync.lastHeard("A"));
    }
}
