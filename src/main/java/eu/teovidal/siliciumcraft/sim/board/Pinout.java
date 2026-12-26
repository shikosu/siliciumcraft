package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Brochage d'une carte : l'emplacement de chaque port.
 *
 * <p>Un conducteur porte au plus une entrée et une sortie. Les deux à la fois forment une broche
 * bidirectionnelle, comme le bus de données d'une mémoire.
 *
 * @param slots emplacement de chaque port, trié par nom
 */
public record Pinout(Map<String, PinSlot> slots) {

    public static final Pinout EMPTY = new Pinout(Map.of());

    /** Faces essayées dans cet ordre : les entrées à gauche, les sorties à droite, comme un schéma. */
    private static final List<BoardFace> INPUT_FACES = List.of(
            BoardFace.LEFT, BoardFace.FRONT, BoardFace.BOTTOM, BoardFace.TOP, BoardFace.RIGHT);
    private static final List<BoardFace> OUTPUT_FACES = List.of(
            BoardFace.RIGHT, BoardFace.TOP, BoardFace.FRONT, BoardFace.BOTTOM, BoardFace.LEFT);

    public Pinout {
        slots = Collections.unmodifiableMap(new TreeMap<>(slots));
    }

    /** Conducteurs occupés, un masque par face et par sens. */
    private static final class Occupancy {
        private final Map<BoardFace, Integer> inputs = new EnumMap<>(BoardFace.class);
        private final Map<BoardFace, Integer> outputs = new EnumMap<>(BoardFace.class);

        /** @return {@code false}, sans rien réserver, si l'emplacement ne convient pas */
        boolean claim(BoardPort port, PinSlot slot) {
            Map<BoardFace, Integer> used = port.input() ? inputs : outputs;
            if (!slot.holds(port.width())
                    || (used.getOrDefault(slot.face(), 0) & slot.mask(port.width())) != 0) {
                return false;
            }
            used.merge(slot.face(), slot.mask(port.width()), (a, b) -> a | b);
            return true;
        }

        /** Replace un port qui ne tient plus à son rang : sur sa face d'avant d'abord, sinon ailleurs. */
        Optional<PinSlot> place(BoardPort port, PinSlot former) {
            if (former != null) {
                for (int rank = 0; rank + port.width() <= PinSlot.CONDUCTORS; rank++) {
                    PinSlot slot = new PinSlot(former.face(), rank);
                    if ((used(former.face()) & slot.mask(port.width())) == 0) {
                        return reserve(port, slot);
                    }
                }
            }
            return place(port);
        }

        /** Place automatiquement un port, sans jamais superposer une entrée et une sortie. */
        Optional<PinSlot> place(BoardPort port) {
            List<BoardFace> faces = port.input() ? INPUT_FACES : OUTPUT_FACES;
            // Une face entière si possible : la redstone ne lit et n'écrit que le rang 0.
            for (BoardFace face : faces) {
                if (used(face) == 0) {
                    return reserve(port, new PinSlot(face, 0));
                }
            }
            for (BoardFace face : faces) {
                for (int rank = 0; rank + port.width() <= PinSlot.CONDUCTORS; rank++) {
                    PinSlot slot = new PinSlot(face, rank);
                    if ((used(face) & slot.mask(port.width())) == 0) {
                        return reserve(port, slot);
                    }
                }
            }
            return Optional.empty();
        }

        private Optional<PinSlot> reserve(BoardPort port, PinSlot slot) {
            claim(port, slot);
            return Optional.of(slot);
        }

        private int used(BoardFace face) {
            return inputs.getOrDefault(face, 0) | outputs.getOrDefault(face, 0);
        }
    }

    /** @return {@code true} si chaque port, et lui seul, a un emplacement qui convient */
    public boolean fits(List<BoardPort> ports) {
        Occupancy occupancy = new Occupancy();
        return slots.size() == ports.size() && ports.stream().allMatch(port ->
                slots.containsKey(port.name()) && occupancy.claim(port, slots.get(port.name())));
    }

    /**
     * Adapte le brochage à un circuit : les emplacements qui conviennent toujours sont gardés, les
     * autres ports sont placés automatiquement. Les ports les plus étroits gardent leur place en premier :
     * une sortie élargie à 8 bits se déplace, et non ses voisines.
     *
     * @return vide si les ports ne tiennent pas sur les faces d'une carte
     */
    public Optional<Pinout> complete(List<BoardPort> ports) {
        Occupancy occupancy = new Occupancy();
        Map<String, PinSlot> placed = new TreeMap<>();
        List<BoardPort> inputs = new ArrayList<>();
        List<BoardPort> outputs = new ArrayList<>();
        for (BoardPort port : ports.stream().sorted(Comparator.comparingInt(BoardPort::width)).toList()) {
            PinSlot slot = slots.get(port.name());
            if (slot != null && occupancy.claim(port, slot)) {
                placed.put(port.name(), slot);
            } else {
                (port.input() ? inputs : outputs).add(port);
            }
        }
        // À tour de rôle : sinon de nombreuses entrées prendraient toutes les faces.
        for (int i = 0; i < Math.max(inputs.size(), outputs.size()); i++) {
            for (List<BoardPort> waiting : List.of(inputs, outputs)) {
                if (i < waiting.size()) {
                    Optional<PinSlot> slot = occupancy.place(waiting.get(i), slots.get(waiting.get(i).name()));
                    if (slot.isEmpty()) {
                        return Optional.empty();
                    }
                    placed.put(waiting.get(i).name(), slot.get());
                }
            }
        }
        return Optional.of(new Pinout(placed));
    }

    /** @return les ports de ce brochage que {@code next} met sur une autre face, par nom */
    public List<String> changedFaces(Pinout next) {
        return slots.entrySet().stream()
                .filter(entry -> next.slots.containsKey(entry.getKey())
                        && next.slots.get(entry.getKey()).face() != entry.getValue().face())
                .map(Map.Entry::getKey).toList();
    }

    /** @return ce brochage, complété et corrigé par les emplacements de {@code over} */
    public Pinout overlaid(Pinout over) {
        Map<String, PinSlot> merged = new TreeMap<>(slots);
        merged.putAll(over.slots);
        return new Pinout(merged);
    }

    public Pinout with(String port, PinSlot slot) {
        Map<String, PinSlot> changed = new TreeMap<>(slots);
        changed.put(port, slot);
        return new Pinout(changed);
    }
}
