package eu.teovidal.siliciumcraft.client.rack;

import java.util.LinkedHashMap;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;

/**
 * Les touches enfoncées d'un clavier qui ne joue qu'une note à la fois : la dernière enfoncée gagne ; quand on la
 * lâche, la précédente encore tenue reprend sans fermer la porte. La hauteur reste quand on lâche tout.
 */
public final class HeldKeys {

    /** Note tenue par chaque source (touche de l'ordinateur ou souris), dans l'ordre des appuis. */
    private final Map<Integer, Integer> held = new LinkedHashMap<>();
    private int semitone = RackSignals.Key.INITIAL.semitone();

    /** @return ce que le clavier joue maintenant */
    public RackSignals.Key key() {
        return new RackSignals.Key(semitone, !held.isEmpty());
    }

    /** Appuie ; sans effet si cette source tient déjà une note (répétition automatique). */
    public void press(int source, int note) {
        if (held.putIfAbsent(source, note) == null) {
            semitone = note;
        }
    }

    /**
     * La souris glisse sur une autre touche : sa note change, devient la dernière, et la porte reste ouverte. Une souris
     * partie d'une touche muette l'ouvre en arrivant sur une touche qui joue.
     */
    public void slide(int source, int note) {
        held.remove(source);
        press(source, note);
    }

    public void release(int source) {
        if (held.remove(source) != null) {
            held.values().forEach(note -> semitone = note); // la dernière de la liste reste
        }
    }

    public void releaseAll() {
        held.clear();
    }

    /** @return vrai si cette note est tenue par une source */
    public boolean holds(int note) {
        return held.containsValue(note);
    }
}
