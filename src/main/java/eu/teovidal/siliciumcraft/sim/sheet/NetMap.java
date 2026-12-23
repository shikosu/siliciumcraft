package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.UnionFind;

/**
 * Équipotentielles d'une feuille : quels fils et quelles broches sont reliés ensemble.
 *
 * <p>Une <b>extrémité</b> (bout de fil ou broche) posée sur un fil s'y connecte. Deux fils qui se
 * croisent sans extrémité au croisement ne se touchent pas, comme dans LTspice :
 * <pre>
 *      │              │              │
 *   ───┼───  séparés  ├───  reliés   ●───  broche posée au milieu d'un fil : reliée
 *      │              │              │
 * </pre>
 */
public final class NetMap {

    private final List<WireSegment> wires;
    /** Équipotentielle de chaque fil, dans l'ordre de {@link #wires}. */
    private final int[] netOfWire;
    /** Équipotentielle de chaque extrémité. */
    private final Map<GridPoint, Integer> netOfPoint;
    private final int netCount;

    private NetMap(List<WireSegment> wires, int[] netOfWire, Map<GridPoint, Integer> netOfPoint,
                   int netCount) {
        this.wires = wires;
        this.netOfWire = netOfWire;
        this.netOfPoint = netOfPoint;
        this.netCount = netCount;
    }

    /**
     * @param pins   positions des broches
     * @param wires  fils de la feuille
     * @param labels groupes de broches reliées par leur nom, sans fil (toutes les masses, tous les
     *               VCC…) ; chacune doit figurer dans {@code pins}
     */
    public static NetMap of(Collection<GridPoint> pins, List<WireSegment> wires,
                            Collection<? extends Collection<GridPoint>> labels) {
        Set<GridPoint> endpoints = new LinkedHashSet<>(pins);
        for (WireSegment wire : wires) {
            endpoints.add(wire.start());
            endpoints.add(wire.end());
        }

        // Éléments à regrouper : d'abord les fils, puis les extrémités.
        UnionFind groups = new UnionFind(wires.size() + endpoints.size());
        Map<GridPoint, Integer> elementOf = new HashMap<>();
        // Les extrémités, rangées par ligne et par colonne : chaque fil ne regarde que celles de sa droite.
        Map<Integer, TreeMap<Integer, Integer>> rows = new HashMap<>();
        Map<Integer, TreeMap<Integer, Integer>> columns = new HashMap<>();
        for (GridPoint point : endpoints) {
            int element = wires.size() + elementOf.size();
            elementOf.put(point, element);
            rows.computeIfAbsent(point.y(), y -> new TreeMap<>()).put(point.x(), element);
            columns.computeIfAbsent(point.x(), x -> new TreeMap<>()).put(point.y(), element);
        }
        for (int i = 0; i < wires.size(); i++) {
            WireSegment wire = wires.get(i);
            boolean horizontal = wire.y1() == wire.y2();
            // Les deux bouts du fil sont des extrémités : sa ligne (ou sa colonne) existe.
            TreeMap<Integer, Integer> line = horizontal ? rows.get(wire.y1()) : columns.get(wire.x1());
            for (int element : line.subMap(horizontal ? wire.x1() : wire.y1(), true,
                    horizontal ? wire.x2() : wire.y2(), true).values()) {
                groups.join(i, element);
            }
        }
        for (Collection<GridPoint> label : labels) {
            Integer first = null;
            for (GridPoint point : label) {
                int element = elementOf.get(point);
                if (first == null) {
                    first = element;
                } else {
                    groups.join(first, element);
                }
            }
        }

        // Numérote les groupes 0, 1, 2… dans l'ordre où on les rencontre.
        Map<Integer, Integer> netOfRoot = new HashMap<>();
        int[] netOfWire = new int[wires.size()];
        for (int i = 0; i < netOfWire.length; i++) {
            netOfWire[i] = numberOf(groups.root(i), netOfRoot);
        }
        Map<GridPoint, Integer> netOfPoint = new HashMap<>();
        for (GridPoint point : endpoints) {
            netOfPoint.put(point, numberOf(groups.root(elementOf.get(point)), netOfRoot));
        }
        return new NetMap(List.copyOf(wires), netOfWire, netOfPoint, netOfRoot.size());
    }

    private static int numberOf(int root, Map<Integer, Integer> netOfRoot) {
        Integer known = netOfRoot.putIfAbsent(root, netOfRoot.size());
        return known != null ? known : netOfRoot.size() - 1;
    }

    /** @return le nombre d'équipotentielles, numérotées à partir de 0 */
    public int netCount() {
        return netCount;
    }

    /** @return l'équipotentielle du fil n° {@code wireIndex} */
    public int netOfWire(int wireIndex) {
        return netOfWire[wireIndex];
    }

    /**
     * Équipotentielle visible en un point : broche, bout de fil, ou milieu d'un fil. Au
     * croisement de deux fils non reliés, c'est celle du premier.
     */
    public OptionalInt netAt(GridPoint point) {
        Integer net = netOfPoint.get(point);
        if (net != null) {
            return OptionalInt.of(net);
        }
        for (int i = 0; i < netOfWire.length; i++) {
            if (wires.get(i).contains(point)) {
                return OptionalInt.of(netOfWire[i]);
            }
        }
        return OptionalInt.empty();
    }
}
