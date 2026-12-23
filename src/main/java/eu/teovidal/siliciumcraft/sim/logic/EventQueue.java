package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * File des événements à venir : par date, puis dans l'ordre d'ajout. Les retards des portes ne prennent que
 * quelques valeurs, donc beaucoup d'événements partagent une date : seules les dates sont triées, et ajouter
 * ou retirer un événement d'une date déjà connue ne coûte presque rien.
 */
final class EventQueue<E> {

    private static final class Date<E> {
        final long timePs;
        final ArrayList<E> events = new ArrayList<>();
        /** Rang du premier événement pas encore retiré. */
        int head;

        Date(long timePs) {
            this.timePs = timePs;
        }
    }

    private final PriorityQueue<Date<E>> dates = new PriorityQueue<>(Comparator.comparingLong(date -> date.timePs));
    private final Map<Long, Date<E>> byTime = new HashMap<>();
    /** Dernière date servie par {@link #add} : les portes d'un même type visent souvent la même. */
    private Date<E> last;
    private int size;

    void add(long timePs, E event) {
        Date<E> date = last;
        if (date == null || date.timePs != timePs) {
            date = byTime.get(timePs);
            if (date == null) {
                date = new Date<>(timePs);
                byTime.put(timePs, date);
                dates.add(date);
            }
            last = date;
        }
        date.events.add(event);
        size++;
    }

    /** @return le prochain événement, ou {@code null} */
    E peek() {
        Date<E> date = dates.peek();
        return date == null ? null : date.events.get(date.head);
    }

    /** Retire le prochain événement. La file ne doit pas être vide. */
    void remove() {
        Date<E> date = dates.peek();
        date.events.set(date.head++, null);
        size--;
        if (date.head == date.events.size()) {
            dates.remove();
            forget(date);
        }
    }

    int size() {
        return size;
    }

    /** @return les événements, dans l'ordre où ils sortiront */
    List<E> toList() {
        List<E> all = new ArrayList<>(size);
        dates.stream().sorted(Comparator.comparingLong(date -> date.timePs))
                .forEach(date -> all.addAll(date.events.subList(date.head, date.events.size())));
        return all;
    }

    void removeIf(Predicate<E> dead) {
        List<Date<E>> emptied = new ArrayList<>();
        size = 0;
        for (Date<E> date : dates) {
            date.events.subList(0, date.head).clear();
            date.head = 0;
            date.events.removeIf(dead);
            size += date.events.size();
            if (date.events.isEmpty()) {
                emptied.add(date);
            }
        }
        emptied.forEach(date -> {
            dates.remove(date);
            forget(date);
        });
    }

    private void forget(Date<E> date) {
        byTime.remove(date.timePs);
        if (last == date) {
            last = null;
        }
    }
}
