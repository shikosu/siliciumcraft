package eu.teovidal.siliciumcraft.menu;

import java.util.function.Consumer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Emplacements de l'inventaire du joueur, au bas d'un menu : trois rangées, puis la barre d'accès rapide. */
final class PlayerSlots {

    static final int GRID_X = 8;
    static final int SPACING = 18;
    static final int COLUMNS = 9;
    /** Hauteur occupée sous le haut de l'inventaire, marge comprise. */
    static final int HEIGHT = 82;

    private static final int ROWS = 3;
    private static final int HOTBAR_OFFSET_Y = 58;

    private PlayerSlots() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param top haut de la première rangée */
    static void add(Inventory inventory, int top, Consumer<Slot> addSlot) {
        add(inventory, top, 0, addSlot);
    }

    /** @param shiftX décalage vers la droite, pour une fenêtre plus large que d'habitude */
    static void add(Inventory inventory, int top, int shiftX, Consumer<Slot> addSlot) {
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot.accept(new Slot(inventory, column + (row + 1) * COLUMNS, GRID_X + shiftX + column * SPACING,
                        top + row * SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot.accept(new Slot(inventory, column, GRID_X + shiftX + column * SPACING, top + HOTBAR_OFFSET_Y));
        }
    }
}
