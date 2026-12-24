package eu.teovidal.siliciumcraft.client.screen;

import java.util.Random;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.Viewport;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Animation d'un composant qui grille : un éclair, des étincelles, le symbole qui noircit et
 * s'efface, puis de la fumée. Elle ne dépend que de l'heure : rien n'est à mettre à jour entre deux
 * images. Les longueurs sont en pas de grille, donc l'effet suit le zoom.
 */
final class BurnEffect {

    private static final long DURATION_MS = 1600;
    private static final double FLASH_END = 0.12;
    private static final double SPARKS_END = 0.45;
    private static final double CHAR_END = 0.7;
    private static final int SPARKS = 14;
    private static final int PUFFS = 7;

    private static final int FLASH = 0xFFF3C0;
    private static final int ARC = 0xBFE4FF;
    private static final int SPARK = 0xFFB03A;
    private static final int CHARRED = 0x6B3A22;
    private static final int SMOKE = 0x9A9A9A;

    /** Fumée d'un composant qui chauffe sans avoir encore grillé : période d'une bouffée. */
    private static final long PUFF_PERIOD_MS = 1100;

    private final Part part;
    private final boolean breakdown;
    private final long startMs = Util.getMillis();

    /** @param breakdown {@code true} pour un claquage (arc bleuté), {@code false} pour une surchauffe */
    BurnEffect(Part part, boolean breakdown) {
        this.part = part;
        this.breakdown = breakdown;
    }

    boolean isOver() {
        return Util.getMillis() - startMs > DURATION_MS;
    }

    void playSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                breakdown ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIRE_EXTINGUISH,
                breakdown ? 1.6F : 1.2F, 0.6F));
    }

    /** À appeler dans {@link CanvasPainter#draw}. */
    void draw(CanvasPainter painter, Viewport view) {
        double t = (Util.getMillis() - startMs) / (double) DURATION_MS;
        if (t >= 1) {
            return;
        }
        double step = view.step();
        double x = view.screenX(part.x());
        double y = view.screenY(part.y());
        Random random = new Random(part.hashCode()); // mêmes étincelles à chaque image

        if (t < CHAR_END) {
            painter.symbol(part, x, y, step, withAlpha(CHARRED, 1 - t / CHAR_END));
        }
        if (t < FLASH_END) {
            double open = t / FLASH_END;
            painter.disc(x, y, step * (0.6 + 1.8 * open), withAlpha(breakdown ? ARC : FLASH,
                    0.85 * (1 - open)));
        }
        if (t < SPARKS_END) {
            drawSparks(painter, random, x, y, step, t / SPARKS_END);
        }
        for (int i = 0; i < PUFFS; i++) {
            double delay = 0.45 * i / PUFFS;
            drawPuff(painter, x + (random.nextDouble() - 0.5) * step, y, step,
                    (t - delay) / (1 - delay), random.nextDouble() - 0.5);
        }
    }

    /** Chaque étincelle part dans une direction et retombe : une parabole. */
    private void drawSparks(CanvasPainter painter, Random random, double x, double y, double step,
                            double age) {
        double width = CanvasPainter.stroke(step);
        for (int i = 0; i < SPARKS; i++) {
            double angle = 2 * Math.PI * (i + random.nextDouble()) / SPARKS;
            double reach = (2 + 2.5 * random.nextDouble()) * step;
            double tail = Math.max(0, age - 0.15);
            painter.line(x + Math.cos(angle) * reach * tail,
                    y + (Math.sin(angle) * tail + 0.9 * tail * tail) * reach,
                    x + Math.cos(angle) * reach * age,
                    y + (Math.sin(angle) * age + 0.9 * age * age) * reach,
                    width, withAlpha(breakdown ? ARC : SPARK, 1 - age));
        }
    }

    /** Filet de fumée d'un composant au-delà de sa limite permanente. */
    static void drawSmoke(CanvasPainter painter, double x, double y, double step) {
        for (int i = 0; i < 3; i++) {
            long now = Util.getMillis() + i * PUFF_PERIOD_MS / 3;
            drawPuff(painter, x, y, step * 0.7, now % PUFF_PERIOD_MS / (double) PUFF_PERIOD_MS,
                    now / PUFF_PERIOD_MS % 2 == 0 ? 0.4 : -0.4);
        }
    }

    /** Une bouffée monte, grossit, dérive et s'efface ; {@code age} de 0 à 1. */
    private static void drawPuff(CanvasPainter painter, double x, double y, double step, double age,
                                 double drift) {
        if (age <= 0 || age >= 1) {
            return;
        }
        painter.disc(x + drift * age * 2 * step, y - (0.5 + 3 * age) * step, step * (0.3 + 0.7 * age),
                withAlpha(SMOKE, 0.45 * (1 - age)));
    }

    private static int withAlpha(int rgb, double alpha) {
        return (int) Math.round(255 * Math.clamp(alpha, 0, 1)) << 24 | rgb;
    }
}
