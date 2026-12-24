package eu.teovidal.siliciumcraft.client.jei;

import eu.teovidal.siliciumcraft.client.screen.AssemblyScreen;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import java.util.Collection;
import java.util.List;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import net.minecraft.client.renderer.Rect2i;

/** Écran d'une machine de ligne vu par JEI, comme {@link MachineGuiHandler} pour celles de l'atelier. */
final class AssemblyGuiHandler implements IGuiContainerHandler<AssemblyScreen> {

    @Override
    public List<Rect2i> getGuiExtraAreas(AssemblyScreen screen) {
        return screen.partsPanel().stream().toList();
    }

    @Override
    public Collection<IGuiClickableArea> getGuiClickableAreas(AssemblyScreen screen, double mouseX, double mouseY) {
        Rect2i bar = AssemblyScreen.PROGRESS_BAR;
        return List.of(IGuiClickableArea.createBasic(bar.getX(), bar.getY(), bar.getWidth(), bar.getHeight(),
                AssemblyRecipeCategory.type(ModBlocks.assemblyOf(screen.getMenu().kind()))));
    }
}
