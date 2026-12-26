package eu.teovidal.siliciumcraft.client.tutorial.element;

import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.minecraft.util.Mth;

/**
 * Élément de scène à durée limitée, qui apparaît et disparaît en fondu.
 *
 * <p>Ponder ne connaît que l'avance d'un tick (1/20 s) : la position dans le temps est donc un âge en ticks, plus
 * la fraction de tick {@code partialTicks} au moment du dessin.
 */
abstract class TimedElement extends PonderElementBase {

    /** Durée du fondu d'entrée et de sortie, en ticks. */
    private static final int FADE_TICKS = 5;

    private final int lifeTicks;
    private int age;

    TimedElement(int lifeTicks) {
        this.lifeTicks = lifeTicks;
    }

    @Override
    public void tick(PonderScene scene) {
        age++;
        if (age >= lifeTicks) {
            setVisible(false);
        }
    }

    @Override
    public void reset(PonderScene scene) {
        age = 0;
        setVisible(true);
    }

    /** @return l'âge en ticks, fraction comprise */
    protected float age(float partialTicks) {
        return Math.min(age + partialTicks, lifeTicks);
    }

    /** @return l'avancement, de 0 à 1 */
    protected float progress(float partialTicks) {
        return age(partialTicks) / lifeTicks;
    }

    /** @return l'opacité, de 0 à 1 */
    protected float fade(float partialTicks) {
        float now = age(partialTicks);
        return Mth.clamp(Math.min(now, lifeTicks - now) / FADE_TICKS, 0F, 1F);
    }
}
