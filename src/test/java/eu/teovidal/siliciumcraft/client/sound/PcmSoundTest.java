package eu.teovidal.siliciumcraft.client.sound;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import net.minecraft.client.sounds.AudioStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ce que le moteur de son du jeu demande à un son calculé (SoundEngine.play, puis Channel). */
class PcmSoundTest {

    private static final int RATE_HZ = 48_000;

    @Test
    @DisplayName("Les données sont rendues d'environ une seconde en une seconde, puis null à la fin")
    void stream() throws IOException {
        short[] samples = new short[2 * RATE_HZ + 1_000];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) (i * 7 - 32_000);
        }
        PcmSound sound = new PcmSound(samples, RATE_HZ);
        short[] read = new short[samples.length];
        int at = 0;
        try (AudioStream stream = sound.getStream(null, sound.getSound(), false).join()) {
            assertEquals(RATE_HZ, stream.getFormat().getSampleRate());
            assertEquals(1, stream.getFormat().getChannels());
            for (int expected : new int[] {RATE_HZ, RATE_HZ, 1_000}) {
                ByteBuffer bytes = stream.read(2 * RATE_HZ);
                assertTrue(bytes.isDirect());
                assertEquals(ByteOrder.nativeOrder(), bytes.order());
                assertEquals(2 * expected, bytes.remaining());
                while (bytes.hasRemaining()) {
                    read[at++] = bytes.getShort();
                }
            }
            assertNull(stream.read(2 * RATE_HZ));
            assertNull(stream.read(2 * RATE_HZ));
        }
        assertArrayEquals(samples, read);
    }

    @Test
    @DisplayName("Le jeu accepte ce son : un évènement, et un son lu en flux")
    void accepted() {
        PcmSound sound = new PcmSound(new short[100], RATE_HZ);
        assertNotNull(sound.resolve(null));
        assertTrue(sound.getSound().shouldStream());
        assertEquals(1.0F, sound.getVolume());
        assertEquals(1.0F, sound.getPitch());
    }
}
