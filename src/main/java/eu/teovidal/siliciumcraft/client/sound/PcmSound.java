package eu.teovidal.siliciumcraft.client.sound;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

import javax.annotation.Nullable;
import javax.sound.sampled.AudioFormat;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.SampledFloat;

/**
 * Son calculé par le mod : il n'a ni fichier ni entrée dans {@code sounds.json}.
 *
 * <p>Notion Minecraft, <b>SoundInstance</b> : une demande de lecture. D'habitude, elle donne le nom d'un évènement
 * sonore, et le jeu va chercher son fichier OGG. Ici, elle répond elle-même aux deux questions du jeu : quel son
 * ({@link #resolve}, {@link #getSound}) et quelles données ({@link #getStream}, une méthode ajoutée par NeoForge,
 * appelée seulement pour un son déclaré « en flux »).
 *
 * <p>Il suit le volume des blocs musicaux et ne vient d'aucune direction.
 */
public final class PcmSound extends AbstractSoundInstance {

    /** Ne désigne aucun fichier : il n'apparaît que dans les journaux du jeu. */
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "computed_sound");
    /** Ni le volume ni la hauteur ne varient au hasard d'une lecture à l'autre. */
    private static final SampledFloat ONE = random -> 1.0F;
    /** Portée demandée par le jeu, en blocs ; sans effet, puisque le son n'est pas atténué. */
    private static final int UNUSED_RANGE_BLOCKS = 16;

    private final short[] samples;
    private final int rateHz;

    /**
     * @param samples échantillons de 16 bits signés, une voie ; le tableau n'est plus modifié ensuite
     * @param rateHz  cadence, en hertz
     */
    public PcmSound(short[] samples, int rateHz) {
        super(ID, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.samples = samples;
        this.rateHz = rateHz;
        this.sound = new Sound(ID, ONE, ONE, 1, Sound.Type.FILE, true, false, UNUSED_RANGE_BLOCKS);
        this.relative = true; // la position est celle de l'auditeur
        this.attenuation = SoundInstance.Attenuation.NONE;
    }

    /** Un évènement sans sous-titre ; le son, lui, est déjà connu. */
    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        return new WeighedSoundEvents(ID, null);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return CompletableFuture.completedFuture(new PcmStream(samples, rateHz));
    }

    /** Donne les échantillons par morceaux d'environ une seconde, sur le fil du son. */
    private static final class PcmStream implements AudioStream {

        private static final int SAMPLE_BITS = Short.SIZE;

        private final short[] samples;
        private final AudioFormat format;
        private int next;

        PcmStream(short[] samples, int rateHz) {
            this.samples = samples;
            this.format = new AudioFormat(rateHz, SAMPLE_BITS, 1, true,
                    ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        /**
         * OpenAL lit la mémoire telle quelle : il faut un tampon direct, dans l'ordre d'octets du processeur.
         *
         * @return les échantillons suivants, ou {@code null} à la fin : le jeu n'ajoute alors rien à sa file, et le
         *         son s'arrête une fois la file vidée
         */
        @Override
        @Nullable
        public ByteBuffer read(int size) {
            int count = Math.min(size / Short.BYTES, samples.length - next);
            if (count <= 0) {
                return null;
            }
            ByteBuffer bytes = ByteBuffer.allocateDirect(count * Short.BYTES).order(ByteOrder.nativeOrder());
            bytes.asShortBuffer().put(samples, next, count); // une vue : la position de « bytes » reste à 0
            next += count;
            return bytes;
        }

        @Override
        public void close() {
            // Rien à fermer : tout est en mémoire.
        }
    }
}
