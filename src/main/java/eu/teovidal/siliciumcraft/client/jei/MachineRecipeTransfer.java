package eu.teovidal.siliciumcraft.client.jei;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;

/**
 * Le bouton « + » de JEI, qui range les ingrédients dans la machine ouverte. JEI fait le travail ; il faut
 * seulement lui dire quels emplacements remplir. Un plan ou un jeu de masques n'en fait pas partie : JEI ne
 * sait pas lequel des plans du joueur il faut, et graver le mauvais gâcherait des matières.
 *
 * @param kind la machine
 */
record MachineRecipeTransfer(MachineKind kind) implements IRecipeTransferInfo<MachineMenu, MachineRecipe> {

    @Override
    public Class<? extends MachineMenu> getContainerClass() {
        return MachineMenu.class;
    }

    @Override
    public Optional<MenuType<MachineMenu>> getMenuType() {
        return Optional.of(ModMenus.MACHINE.get());
    }

    @Override
    public RecipeType<MachineRecipe> getRecipeType() {
        return MachineRecipeCategory.type(kind);
    }

    /** Toutes les machines partagent un seul menu ; et les pièces à souder dépendent du plan du joueur. */
    @Override
    public boolean canHandle(MachineMenu menu, MachineRecipe recipe) {
        return menu.kind() == kind && kind != MachineKind.SOLDERING_STATION;
    }

    @Override
    public List<Slot> getRecipeSlots(MachineMenu menu, MachineRecipe recipe) {
        return IntStream.range(0, kind.outputSlot()).filter(slot -> !recipe.input(slot).kept())
                .mapToObj(menu.slots::get).toList();
    }

    @Override
    public List<Slot> getInventorySlots(MachineMenu menu, MachineRecipe recipe) {
        return menu.slots.subList(kind.slotCount(), menu.slots.size());
    }
}
