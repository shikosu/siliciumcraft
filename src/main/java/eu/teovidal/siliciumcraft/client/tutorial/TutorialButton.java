package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.createmod.catnip.gui.ScreenOpener;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Ajoute le bouton « ? » dans le coin des écrans qui sont des {@link TutorialSubject}. */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
public final class TutorialButton {

    public static final String TOOLTIP_KEY = "screen.siliciumcraft.tutorial.open";

    public static final int SIZE = 12;
    private static final int MARGIN = 5;

    private TutorialButton() {
        // Classe utilitaire : pas d'instance.
    }

    @SubscribeEvent
    static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen
                && screen instanceof TutorialSubject subject) {
            event.addListener(create(screen, subject, screen.getGuiLeft() + screen.getXSize() - SIZE - MARGIN,
                    screen.getGuiTop() + MARGIN - 1));
        }
    }

    /** Le même bouton, pour un écran sans menu : à lui de le placer. */
    public static Button create(Screen screen, TutorialSubject subject, int x, int y) {
        return Button.builder(Component.literal("?"), button -> open(screen, subject))
                .bounds(x, y, SIZE, SIZE).tooltip(Tooltip.create(Component.translatable(TOOLTIP_KEY))).build();
    }

    /** Ferme d'abord le menu : sinon le serveur le croirait encore ouvert pendant tout le tutoriel. */
    private static void open(Screen screen, TutorialSubject subject) {
        screen.onClose();
        ScreenOpener.open(PonderUI.of(new ItemStack(subject.tutorialSubject())));
    }
}
