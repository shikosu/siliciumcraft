package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Annuler et refaire, par instantanés. Les états sont immuables : en garder 100 ne recopie que des
 * références, pas des schémas entiers.
 *
 * @param <T> type d'un état, <b>immuable</b>
 */
public final class History<T> {

    /** Nombre d'étapes que l'on peut annuler. */
    public static final int MAX_UNDO = 100;

    private final Deque<T> past = new ArrayDeque<>();
    private final Deque<T> future = new ArrayDeque<>();
    private T present;

    public History(T initial) {
        this.present = initial;
    }

    public T present() {
        return present;
    }

    /** Enregistre un nouvel état. Un état égal au présent est ignoré. */
    public void push(T state) {
        if (state.equals(present)) {
            return;
        }
        past.push(present);
        if (past.size() > MAX_UNDO) {
            past.removeLast();
        }
        future.clear();
        present = state;
    }

    public boolean canUndo() {
        return !past.isEmpty();
    }

    public boolean canRedo() {
        return !future.isEmpty();
    }

    /** Revient à l'état précédent ; sans effet s'il n'y en a pas. */
    public void undo() {
        if (canUndo()) {
            future.push(present);
            present = past.pop();
        }
    }

    /** Rétablit l'état annulé ; sans effet s'il n'y en a pas. */
    public void redo() {
        if (canRedo()) {
            past.push(present);
            present = future.pop();
        }
    }
}
