package eu.teovidal.siliciumcraft.client.sound;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.sim.audio.rack.ModuleWorkshop;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackStatus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Un rack que l'on entend : son lecteur, et le flux qui le joue au haut-parleur le plus proche. Le jeu peut couper le
 * flux à tout moment (volume à zéro, ressources rechargées, à-coup d'affichage) : le lecteur reste, un autre flux
 * s'ouvre.
 *
 * <p>Tout s'appelle depuis le fil du jeu, une fois par tick.
 */
final class RackLane {

    /** Un haut-parleur ou un rack doit être plus proche d'autant pour prendre la place d'un autre, en blocs. */
    static final double HYSTERESIS_BLOCKS = 2.0;
    /** Ticks sans que le jeu demande de son, avant de croire le flux perdu. */
    private static final int LOST_TICKS = 20;
    /** Attente avant d'ouvrir un autre flux, en ticks, quand le jeu a refusé le précédent ou l'a coupé aussitôt. */
    private static final int RETRY_TICKS = 10;
    /** Tampons lus par un flux qui jouait bien, au moins 0,5 s : coupé par un à-coup, il est rouvert aussitôt. */
    private static final int SETTLED_REQUESTS = 40;
    /** Deux flux vidés en moins d'une minute, en ticks : la carte son demande des tampons plus longs. */
    private static final int RECENT_LOSS_TICKS = 1_200;

    /** Un flux : sa file remplie par le fil de calcul, et le son que le jeu joue. */
    private static final class Stream {

        private final RackSoundThread.Line line;
        private final RackVoice voice;
        private boolean started;
        private int requests;
        private int silentTicks;

        Stream(RackPlayer player, Vec3 at, int bufferSamples) {
            RackFeed feed = new RackFeed(System.nanoTime(), bufferSamples);
            RackPump pump = new RackPump();
            line = new RackSoundThread.Line(player, feed, pump);
            voice = new RackVoice(feed, pump, at);
        }

        /** @return vrai si le jeu ne joue pas, ou plus, ce flux */
        boolean isLost() {
            if (line.feed().requests() != requests) {
                requests = line.feed().requests();
                silentTicks = 0;
            }
            return line.feed().isClosed() || started && (!voice.isOpened() || ++silentTicks > LOST_TICKS);
        }
    }

    private final BlockPos rack;
    private final RackPlayer player;
    private final RackSoundThread soundThread;
    private final Consumer<RackVoice> starter;
    private BlockPos speaker;
    @Nullable
    private Stream stream;
    private int waitTicks;
    private int bufferSamples = RackFeed.SHORT_BUFFER_SAMPLES;
    private int ticksSinceLoss = RECENT_LOSS_TICKS;
    private boolean leaving;
    private boolean failureLogged;
    @Nullable
    private AudioRackView heard;

    /** @param starter fait jouer un son par le jeu */
    RackLane(BlockPos rack, BlockPos speaker, ModuleWorkshop workshop, RackSoundThread soundThread,
            Consumer<RackVoice> starter) {
        this.rack = rack;
        this.speaker = speaker;
        this.player = new RackPlayer(workshop);
        this.soundThread = soundThread;
        this.starter = starter;
    }

    /** @return le haut-parleur le plus proche de l'oreille */
    static Optional<BlockPos> nearest(List<BlockPos> speakers, Vec3 ear) {
        return speakers.stream().min(Comparator.comparingDouble(at -> at.getCenter().distanceToSqr(ear)));
    }

    /** @param wanted faux si le rack n'est plus parmi les plus proches : il s'éteint en douceur */
    void choose(boolean wanted) {
        leaving = !wanted;
    }

    /**
     * @param view    le rack, ou {@code null} s'il a été cassé ou déchargé
     * @param audible faux si le joueur a mis le volume à zéro : aucun flux n'est ouvert
     */
    void tick(@Nullable AudioRackView view, Vec3 ear, boolean audible) {
        if (view == null || view.speakers().isEmpty()) {
            leaving = true;
        } else {
            // Sans flux, rien n'est calculé ; et un tronçon rechargé donne un autre objet.
            if (stream == null || view != heard) {
                heard = view;
                player.begin(view.signals());
            }
            player.update(view.state(), view.isPlaying());
            follow(view.speakers(), ear);
        }
        player.failure().filter(error -> !failureLogged).ifPresent(error -> {
            failureLogged = true;
            SiliciumCraft.LOGGER.error("Le rack en {} est muet : son calcul a échoué", rack, error);
        });
        ticksSinceLoss++;
        if (stream != null) {
            stepStream();
        } else if (waitTicks > 0) {
            waitTicks--;
        } else if (audible && !leaving) {
            if (ticksSinceLoss >= RECENT_LOSS_TICKS) {
                bufferSamples = RackFeed.SHORT_BUFFER_SAMPLES;
            }
            stream = new Stream(player, speaker.getCenter(), bufferSamples);
            soundThread.add(stream.line); // le premier tampon est prêt au tick suivant
        }
    }

    /** @return le lecteur, pour lui donner les notes dès qu'elles arrivent, sans attendre le tick */
    RackPlayer player() {
        return player;
    }

    private void follow(List<BlockPos> speakers, Vec3 ear) {
        BlockPos nearest = nearest(speakers, ear).orElseThrow();
        if (!speakers.contains(speaker) || Math.sqrt(nearest.getCenter().distanceToSqr(ear)) + HYSTERESIS_BLOCKS
                < Math.sqrt(speaker.getCenter().distanceToSqr(ear))) {
            speaker = nearest;
        }
    }

    private void stepStream() {
        if (stream.isLost()) {
            if (stream.line.feed().isStarved()) {
                if (ticksSinceLoss < RECENT_LOSS_TICKS) {
                    bufferSamples = Math.min(2 * bufferSamples, RackFeed.LONG_BUFFER_SAMPLES);
                }
                ticksSinceLoss = 0;
            }
            waitTicks = stream.requests >= SETTLED_REQUESTS ? 0 : RETRY_TICKS;
            stopStream();
            return;
        }
        if (!stream.started) {
            stream.started = true;
            starter.accept(stream.voice);
            return;
        }
        stream.voice.moveTo(speaker.getCenter());
        if (leaving) {
            stream.voice.leave();
        } else {
            stream.voice.stay();
        }
    }

    private void stopStream() {
        if (stream != null) {
            stream.voice.cut();
            soundThread.remove(stream.line);
            stream = null;
        }
    }

    /** @return vrai quand le rack s'est éteint : il ne reste qu'à l'oublier, avec {@link #close} */
    boolean isOver() {
        return leaving && stream == null;
    }

    /** Sans flux ouvert, rien n'est calculé : le niveau de sortie resterait figé sur sa dernière valeur. */
    RackStatus status() {
        RackStatus status = player.status();
        return stream == null ? new RackStatus(status.slots(), 0.0) : status;
    }

    void close() {
        stopStream();
        player.close();
    }
}
