package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.createmod.catnip.gui.ScreenOpener;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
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

    private static final int SIZE = 12;
    private static final int MARGIN = 5;

    private TutorialButton() {
        // Classe utilitaire : pas d'instance.
    }

    @SubscribeEvent
    static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen
                && screen instanceof TutorialSubject subject) {
            event.addListener(Button.builder(Component.literal("?"), button -> open(screen, subject))
                    .bounds(screen.getGuiLeft() + screen.getXSize() - SIZE - MARGIN, screen.getGuiTop() + MARGIN - 1,
                            SIZE, SIZE)
                    .tooltip(Tooltip.create(Component.translatable(TOOLTIP_KEY)))
                    .build());
        }
    }

    /** Ferme d'abord le menu : sinon le serveur le croirait encore ouvert pendant tout le tutoriel. */
    private static void open(AbstractContainerScreen<?> screen, TutorialSubject subject) {
        screen.onClose();
        ScreenOpener.open(PonderUI.of(new ItemStack(subject.tutorialSubject())));
    }
}
