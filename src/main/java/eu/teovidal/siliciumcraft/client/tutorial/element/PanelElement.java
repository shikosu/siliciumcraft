package eu.teovidal.siliciumcraft.client.tutorial.element;

import com.mojang.blaze3d.vertex.PoseStack;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Bulle dessinée par-dessus la scène, dont la pointe suit un point du décor quand la vue tourne. */
abstract class PanelElement extends TimedElement implements PonderOverlayElement {

    /** Profondeur des bulles : devant la scène, derrière les textes de Ponder (dont le fond est à 299). */
    private static final float DEPTH = 190F;
    /** Sous ce seuil, le jeu dessinerait le texte opaque au lieu de presque invisible. */
    private static final float MIN_FADE = 1F / 16;
    private static final int SLIDE_PX = 10;

    private final Vec3 target;
    private final Pointing pointing;

    /** @param pointing sens de la pointe : {@code DOWN} met la bulle au-dessus de sa cible */
    PanelElement(Vec3 target, Pointing pointing, int lifeTicks) {
        super(lifeTicks);
        this.target = target;
        this.pointing = pointing;
    }

    protected abstract int width(Font font);

    protected abstract int height(Font font);

    /** Dessine le contenu, l'origine étant le coin haut gauche de la bulle. */
    protected abstract void draw(GuiGraphics graphics, Font font, float partialTicks);

    @Override
    public void render(PonderScene scene, PonderUI screen, GuiGraphics graphics, float partialTicks) {
        float fade = fade(partialTicks);
        if (fade < MIN_FADE) {
            return;
        }
        Font font = screen.getFontRenderer();
        Vec2 anchor = scene.getTransform().sceneToScreen(target, partialTicks);
        float slide = SLIDE_PX * (1 - fade);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(
                anchor.x + (pointing == Pointing.LEFT ? slide : pointing == Pointing.RIGHT ? -slide : 0),
                anchor.y + (pointing == Pointing.UP ? slide : pointing == Pointing.DOWN ? -slide : 0), DEPTH);
        PonderUI.renderSpeechBox(graphics, 0, 0, width(font), height(font), false, pointing, true);
        pose.translate(0, 0, 100); // la bulle elle-même est dessinée 100 plus haut que son origine
        draw(graphics, font, partialTicks);
        pose.popPose();
    }
}
