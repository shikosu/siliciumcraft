package eu.teovidal.siliciumcraft.client.rack;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Les poussoirs de porte enfoncés sur la façade. Un appui trop bref est prolongé : le son lit le rack une fois par tick,
 * et une porte ouverte puis refermée entre deux lectures n'aurait jamais existé.
 */
public final class GatePushes {

    /**
     * Durée minimale d'une porte, en ticks. L'appui tombe entre deux ticks et la porte se ferme au début du dernier :
     * trois donnent deux lectures. Sous 20 images par seconde, le jeu peut enchaîner deux ticks sans lire l'appui.
     */
    public static final int SHORTEST_TICKS = 3;

    private final Consumer<Control.Level> close;
    /** Portes ouvertes, et depuis combien de ticks. */
    private final Map<Control.Level, Integer> ages = new LinkedHashMap<>();
    /** Celles que plus aucun doigt ne tient. */
    private final Set<Control.Level> released = new HashSet<>();

    /** @param close ferme une porte */
    public GatePushes(Consumer<Control.Level> close) {
        this.close = close;
    }

    public void press(Control.Level gate) {
        ages.put(gate, 0);
        released.remove(gate);
    }

    public void release(Control.Level gate) {
        released.add(gate);
        closeDue(SHORTEST_TICKS);
    }

    /** À appeler à chaque tick du jeu. */
    public void tick() {
        ages.replaceAll((gate, age) -> age + 1);
        closeDue(SHORTEST_TICKS);
    }

    /** Ferme tout sans attendre : l'écran disparaît, ou la fenêtre n'est plus active. */
    public void releaseAll() {
        released.addAll(ages.keySet());
        closeDue(0);
    }

    private void closeDue(int leastAge) {
        List<Control.Level> due = released.stream().filter(gate -> ages.getOrDefault(gate, leastAge) >= leastAge).toList();
        due.forEach(gate -> {
            released.remove(gate);
            ages.remove(gate);
            close.accept(gate);
        });
    }
}
