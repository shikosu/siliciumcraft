package eu.teovidal.siliciumcraft.client.sound;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import javax.sound.sampled.AudioFormat;

import com.mojang.blaze3d.audio.Channel;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.valueproviders.SampledFloat;
import net.minecraft.world.phys.Vec3;

/**
 * Le son d'un rack dans le monde : un flux sans fin, placé à un haut-parleur. Comme {@link PcmSound}, il n'a ni fichier
 * ni entrée dans {@code sounds.json} ; comme {@link MachineVoice}, le jeu le rappelle à chaque tick, et son volume
 * glisse.
 *
 * <p>Pour changer de haut-parleur, le son s'éteint, se déplace, puis remonte. Déplacé d'un coup, il sauterait d'une
 * oreille à l'autre.
 */
final class RackVoice extends AbstractTickableSoundInstance {

    /** Au-delà, on n'entend plus rien, en blocs : le volume baisse en ligne droite jusque-là. */
    static final int RANGE_BLOCKS = 24;
    /** Durée d'une descente ou d'une montée complète, en ticks. */
    private static final int FADE_TICKS = 3;

    /** Ne désigne aucun fichier : il n'apparaît que dans les journaux du jeu. */
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "rack");
    /** Ni le volume ni la hauteur ne varient au hasard d'une lecture à l'autre. */
    private static final SampledFloat ONE = random -> 1.0F;

    private final RackFeed feed;
    private final RackPump pump;
    private Vec3 wanted;
    private float presence = 1.0F;
    private boolean leaving;
    private boolean opened;

    RackVoice(RackFeed feed, RackPump pump, Vec3 at) {
        super(SoundEvent.createVariableRangeEvent(ID), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.feed = feed;
        this.pump = pump;
        this.sound = new Sound(ID, ONE, ONE, 1, Sound.Type.FILE, true, false, RANGE_BLOCKS);
        this.wanted = at;
        place();
    }

    private void place() {
        x = wanted.x;
        y = wanted.y;
        z = wanted.z;
    }

    /** Le son vient désormais d'un autre haut-parleur. */
    void moveTo(Vec3 at) {
        wanted = at;
    }

    /** Le rack n'est plus là, ou d'autres sont plus proches : le son s'éteint, puis le flux se ferme. */
    void leave() {
        leaving = true;
    }

    /** Le rack est de nouveau là avant la fin du fondu. */
    void stay() {
        leaving = false;
    }

    /** Coupe net un flux perdu, au cas où le jeu le jouerait encore. */
    void cut() {
        stop();
    }

    /** Le jeu vient d'ouvrir le flux. Appelée par le fil du son. */
    void connect(Executor soundThread, Runnable refill) {
        pump.connect(soundThread, refill);
    }

    /** Remplace les tampons finis. Appelée par le fil du son, toutes les quelques millisecondes. */
    void refill(Channel channel) {
        if (channel.playing()) {
            channel.updateStream();
        } else if (channel.stopped()) { // et non en pause
            feed.stopped(System.nanoTime());
        }
    }

    /** @return vrai une fois que le jeu a accepté de jouer ce son : il lui fallait une voie libre et du volume */
    boolean isOpened() {
        return opened;
    }

    /** Appelée par le jeu à chaque tick. */
    @Override
    public void tick() {
        boolean moving = wanted.x != x || wanted.y != y || wanted.z != z;
        presence = Mth.clamp(presence + (leaving || moving ? -1.0F : 1.0F) / FADE_TICKS, 0.0F, 1.0F);
        if (presence == 0.0F) {
            if (leaving) {
                stop();
            }
            place();
        }
        volume = presence;
    }

    /** Un évènement sans sous-titre ; le son, lui, est déjà connu. */
    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        return new WeighedSoundEvents(ID, null);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        opened = true;
        return CompletableFuture.completedFuture(new FeedStream(feed));
    }

    /** Donne au jeu des tampons courts : il en demande d'une seconde, mais accepte ce qu'on lui rend. */
    private static final class FeedStream implements AudioStream {

        private static final AudioFormat FORMAT = new AudioFormat(ModuleVoice.RATE_HZ, Short.SIZE, 1, true,
                ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);

        private final RackFeed feed;
        /** OpenAL copie les données avant de rendre la main : le même tampon sert à chaque fois. */
        private final ByteBuffer bytes;

        FeedStream(RackFeed feed) {
            this.feed = feed;
            this.bytes = ByteBuffer.allocateDirect(feed.bufferSamples() * Short.BYTES).order(ByteOrder.nativeOrder());
        }

        @Override
        public AudioFormat getFormat() {
            return FORMAT;
        }

        /** Jamais {@code null} : le jeu perdrait un de ses quatre tampons pour toujours. */
        @Override
        public ByteBuffer read(int size) {
            bytes.clear().limit(Math.min(size, bytes.capacity()));
            feed.read(bytes.asShortBuffer(), System.nanoTime());
            return bytes;
        }

        @Override
        public void close() {
            feed.close();
        }
    }
}
