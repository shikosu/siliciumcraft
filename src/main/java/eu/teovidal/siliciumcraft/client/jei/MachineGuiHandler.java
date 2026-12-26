package eu.teovidal.siliciumcraft.client.jei;

import java.util.Collection;
import java.util.List;

import eu.teovidal.siliciumcraft.client.screen.MachineScreen;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import net.minecraft.client.renderer.Rect2i;

/**
 * L'écran d'une machine vu par JEI : cliquer sur la barre de progression ouvre les recettes, et la liste
 * d'items de JEI s'écarte du volet des pièces à souder, qui dépasse de la fenêtre.
 */
final class MachineGuiHandler implements IGuiContainerHandler<MachineScreen> {

    @Override
    public List<Rect2i> getGuiExtraAreas(MachineScreen screen) {
        return screen.partsPanel().stream().toList();
    }

    @Override
    public Collection<IGuiClickableArea> getGuiClickableAreas(MachineScreen screen, double mouseX, double mouseY) {
        Rect2i bar = MachineScreen.PROGRESS_BAR;
        return List.of(IGuiClickableArea.createBasic(bar.getX(), bar.getY(), bar.getWidth(), bar.getHeight(),
                MachineRecipeCategory.type(screen.getMenu().kind())));
    }
}
