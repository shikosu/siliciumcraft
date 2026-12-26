package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.OptionalInt;
import java.util.Set;

/**
 * Gestes d'édition communs aux feuilles électroniques et logiques : ce que les deux écrans font de
 * la même façon. Composants et fils sont désignés par leur numéro dans les listes de la feuille.
 */
public interface SheetEditing {

    Set<Integer> selectedParts();

    Set<Integer> selectedWires();

    /** @return le composant sélectionné, s'il est le seul élément sélectionné */
    OptionalInt singlePart();

    boolean hasSelection();

    void clearSelection();

    void selectPart(int index);

    void selectWire(int index);

    void togglePartSelection(int index);

    void selectRect(double x1, double y1, double x2, double y2);

    OptionalInt partAt(double x, double y);

    OptionalInt wireAt(double x, double y);

    boolean addWire(GridPoint from, GridPoint to, boolean horizontalFirst);

    boolean move(int dx, int dy);

    boolean rotate();

    boolean flip();

    boolean delete();

    boolean duplicate();

    boolean canUndo();

    boolean canRedo();

    void undo();

    void redo();
}
