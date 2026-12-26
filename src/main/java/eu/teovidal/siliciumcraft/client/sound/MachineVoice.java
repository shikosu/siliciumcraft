package eu.teovidal.siliciumcraft.client.sound;

import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.registry.ModSounds;
import eu.teovidal.siliciumcraft.sound.MachineSound;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Une boucle en train de jouer.
 *
 * <p>Notion Minecraft, <b>TickableSoundInstance</b> : un son que le jeu rappelle 20 fois par seconde, et dont on
 * peut changer le volume et la position en route. Le volume glisse toujours : un son coupé net claque.
 */
final class MachineVoice extends AbstractTickableSoundInstance {

    /** Durée d'une montée ou d'une descente complète, en ticks. */
    private static final int FADE_TICKS = 8;
    /** Écart de hauteur entre deux machines : à l'unisson parfait, leurs ondes s'annuleraient par endroits. */
    private static final float PITCH_SPREAD = 0.05F;

    private final float fullVolume;
    private final Supplier<Vec3> position;
    private float presence;
    private boolean leaving;

    /**
     * @param seed     fixe la hauteur : une machine garde la sienne
     * @param position suivie à chaque tick, pour le chariot de plafond
     */
    MachineVoice(MachineSound sound, long seed, Supplier<Vec3> position) {
        super(ModSounds.event(sound), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.fullVolume = sound.volume();
        this.position = position;
        this.pitch = 1 + PITCH_SPREAD * (2 * RandomSource.create(seed).nextFloat() - 1);
        this.looping = true;
        this.delay = 0;
        this.volume = 0;
        follow();
    }

    /** La machine s'arrête, ou une autre est plus proche : la voix s'éteint en douceur. */
    void leave() {
        leaving = true;
    }

    /** La machine repart avant la fin du fondu. */
    void stay() {
        leaving = false;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        presence = Mth.clamp(presence + (leaving ? -1F : 1F) / FADE_TICKS, 0, 1);
        volume = fullVolume * presence;
        if (leaving && presence == 0) {
            stop();
            return;
        }
        follow();
    }

    private void follow() {
        Vec3 now = position.get();
        x = now.x;
        y = now.y;
        z = now.z;
    }
}
