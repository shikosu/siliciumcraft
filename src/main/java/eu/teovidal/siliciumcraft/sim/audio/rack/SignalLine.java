package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;

/**
 * Un signal venu du monde : le mot du bus, ou la touche du clavier. Le fil du jeu y dépose des valeurs, le fil de calcul
 * les joue à leur heure. Chaque valeur est complète : en perdre une ne décale pas les suivantes.
 *
 * @param <T> valeur immuable
 */
final class SignalLine<T> {

    /**
     * Écart entre deux valeurs jouées, au moins : 10 ms. Arrivées ensemble, une porte ouverte et refermée
     * s'annuleraient, et la note serait perdue.
     */
    static final int SPACING_SAMPLES = ModuleVoice.RATE_HZ / 100;
    /** Valeurs en attente, au plus : 6 s de bus ; au-delà, seules les plus récentes comptent. */
    static final int MAX_WAITING = 128;

    private enum Kind { DATED, IMMEDIATE, FIRST }

    /** @param date sans objet si la valeur n'est pas datée */
    private record Event<T>(T value, long date, Kind kind) {
    }

    /**
     * @param due échantillon voulu ; pour une valeur immédiate, celui où elle est arrivée
     * @param at  échantillon où elle sera prise, un peu plus tard si d'autres la précèdent
     */
    private record Due<T>(T value, long due, long at, boolean dated) {
    }

    private final Queue<Event<T>> incoming = new ConcurrentLinkedQueue<>();

    // ---- Fil de calcul ----
    private EventClock clock = new EventClock();
    private final ArrayDeque<Due<T>> waiting = new ArrayDeque<>();
    private T value;
    /** Échantillon où la valeur actuelle a été prise. */
    private long since = -SPACING_SAMPLES;

    SignalLine(T initial) {
        value = initial;
    }

    // ---- Fil du jeu ------------------------------------------------------------------------------------------

    /** Oublie tout et repart de cette valeur : au début, ou quand rien n'a été calculé pendant un moment. */
    void begin(T first) {
        incoming.clear();
        incoming.add(new Event<>(first, 0L, Kind.FIRST));
    }

    /** @param date date de la valeur, par l'horloge de l'envoyeur, en échantillons */
    void at(long date, T next) {
        offer(new Event<>(next, date, Kind.DATED));
    }

    /** Joue une valeur tout de suite. Les valeurs datées encore en attente sont oubliées : elles étaient plus vieilles. */
    void now(T next) {
        offer(new Event<>(next, 0L, Kind.IMMEDIATE));
    }

    private void offer(Event<T> event) {
        if (incoming.size() >= MAX_WAITING) {
            incoming.clear();
        }
        incoming.add(event);
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /**
     * @param now prochain échantillon à calculer ; ne recule jamais
     * @return la valeur à jouer à partir de là, le même objet tant qu'elle ne change pas
     */
    T value(long now) {
        for (Event<T> event = incoming.poll(); event != null; event = incoming.poll()) {
            boolean dated = event.kind() == Kind.DATED;
            if (event.kind() == Kind.FIRST) {
                clock = new EventClock();
                waiting.clear();
            } else if (!dated) {
                waiting.removeIf(Due::dated);
            } else if (waiting.size() >= MAX_WAITING) {
                waiting.clear();
            }
            long due = dated ? clock.due(event.date(), now) : now;
            // L'horloge est repartie, ou l'envoyeur a changé : ce qui devait se jouer après cette valeur est plus vieux.
            while (dated && !waiting.isEmpty() && waiting.getLast().dated() && waiting.getLast().due() > due) {
                waiting.removeLast();
            }
            if (earliest() > now + EventClock.LOST_SAMPLES) {
                waiting.clear(); // trop de valeurs à la même date
            }
            waiting.add(new Due<>(event.value(), due, Math.max(due, earliest()), dated));
        }
        while (!waiting.isEmpty() && waiting.getFirst().at() <= now) {
            Due<T> next = waiting.removeFirst();
            value = next.value();
            since = next.at();
        }
        return value;
    }

    /** @return l'échantillon où une valeur de plus pourrait être prise, au plus tôt */
    private long earliest() {
        return (waiting.isEmpty() ? since : waiting.getLast().at()) + SPACING_SAMPLES;
    }
}
