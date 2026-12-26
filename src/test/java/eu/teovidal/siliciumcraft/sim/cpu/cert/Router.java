package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Tire les fils d'une feuille, liaison par liaison, au plus court avec peu de coudes (A*). Les règles sont
 * celles du jeu : une extrémité posée sur un fil s'y connecte, deux fils qui se croisent ne se touchent pas.
 * Un fil ne passe donc sur aucune broche ni extrémité étrangère, ne longe aucun fil étranger, et ne tourne ni
 * ne s'arrête sur l'un d'eux.
 */
final class Router {

    private static final int HALF = LogicLimits.MAX_COORDINATE;
    private static final int SIDE = 2 * HALF + 1;
    /** Point étranger (broche ou extrémité), fil horizontal, fil vertical. */
    private static final byte POINT = 1;
    private static final byte FLAT = 2;
    private static final byte UPRIGHT = 4;
    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DY = {0, 0, 1, -1};
    /** Un coude coûte autant que ce nombre de pas de fil : un joueur évite les zigzags. */
    private static final int BEND = 12;

    private final String sheet;
    private final byte[] grid = new byte[SIDE * SIDE];
    /** Meilleur coût connu et état précédent, par case et par direction d'arrivée ; partagés, car gros. */
    private static final int[] cost = new int[SIDE * SIDE * 4];
    private static final int[] from = new int[SIDE * SIDE * 4];
    private static final int[] stamp = new int[SIDE * SIDE * 4];
    private static int search;

    Router(String sheet) {
        this.sheet = sheet;
    }

    void addPin(GridPoint pin) {
        grid[cell(pin)] |= POINT;
    }

    private static int cell(GridPoint point) {
        return (point.y() + HALF) * SIDE + point.x() + HALF;
    }

    private static GridPoint point(int cell) {
        return new GridPoint(cell % SIDE - HALF, cell / SIDE - HALF);
    }

    /** Relie ces broches en un arbre : la première, puis chaque suivante au fil déjà tiré. */
    List<WireSegment> route(List<GridPoint> pins) {
        Set<Integer> tree = new HashSet<>();
        tree.add(cell(pins.getFirst()));
        List<WireSegment> wires = new ArrayList<>();
        for (GridPoint pin : pins.subList(1, pins.size())) {
            if (!tree.contains(cell(pin))) {
                connect(pin, tree, wires);
            }
        }
        wires.forEach(this::occupy);
        return wires;
    }

    private void connect(GridPoint start, Set<Integer> tree, List<WireSegment> wires) {
        List<GridPoint> targets = tree.stream().map(Router::point).toList();
        int left = targets.stream().mapToInt(GridPoint::x).min().orElseThrow();
        int right = targets.stream().mapToInt(GridPoint::x).max().orElseThrow();
        int top = targets.stream().mapToInt(GridPoint::y).min().orElseThrow();
        int bottom = targets.stream().mapToInt(GridPoint::y).max().orElseThrow();
        search++;
        // File par coût total estimé : l'estimation ne diminue jamais, on avance donc case après case.
        List<ArrayDeque<int[]>> open = new ArrayList<>();
        for (int direction = 0; direction < 4; direction++) {
            int state = cell(start) * 4 + direction;
            stamp[state] = search;
            cost[state] = 0;
            from[state] = -1;
            push(open, 0, state, 0);
        }
        for (int bucket = 0; bucket < open.size(); bucket++) {
            while (!open.get(bucket).isEmpty()) {
                int[] next = open.get(bucket).pop();
                int state = next[0];
                if (next[1] != cost[state]) {
                    continue;
                }
                int cell = state / 4;
                if (tree.contains(cell)) {
                    trace(state, tree, wires);
                    return;
                }
                GridPoint here = point(cell);
                int arrived = state % 4;
                for (int direction = 0; direction < 4; direction++) {
                    boolean turn = direction != arrived && from[state] >= 0;
                    if (turn && ((arrived ^ direction) == 1 || (grid[cell] & (FLAT | UPRIGHT)) != 0)) {
                        continue;
                    }
                    int x = here.x() + DX[direction];
                    int y = here.y() + DY[direction];
                    if (Math.abs(x) > HALF || Math.abs(y) > HALF) {
                        continue;
                    }
                    int moved = (y + HALF) * SIDE + x + HALF;
                    boolean end = tree.contains(moved);
                    int blocking = DY[direction] == 0 ? FLAT : UPRIGHT;
                    if (end ? (grid[moved] & (FLAT | UPRIGHT)) != 0 : (grid[moved] & (POINT | blocking)) != 0) {
                        continue;
                    }
                    int reached = moved * 4 + direction;
                    int total = cost[state] + 1 + (turn ? BEND : 0);
                    if (stamp[reached] == search && cost[reached] <= total) {
                        continue;
                    }
                    stamp[reached] = search;
                    cost[reached] = total;
                    from[reached] = state;
                    int remaining = Math.max(0, Math.max(left - x, x - right)) + Math.max(0, Math.max(top - y, y - bottom));
                    push(open, total + remaining, reached, total);
                }
            }
        }
        throw new IllegalStateException(sheet + " : liaison impossible à tirer depuis " + start);
    }

    private static void push(List<ArrayDeque<int[]>> open, int estimate, int state, int total) {
        while (open.size() <= estimate) {
            open.add(new ArrayDeque<>());
        }
        open.get(estimate).push(new int[] {state, total});
    }

    /** Remonte le chemin, le découpe en segments et l'ajoute à l'arbre. */
    private void trace(int state, Set<Integer> tree, List<WireSegment> wires) {
        GridPoint corner = point(state / 4);
        int direction = state % 4;
        for (int at = state; at >= 0; at = from[at]) {
            tree.add(at / 4);
            if (from[at] < 0 || from[from[at]] >= 0 && from[at] % 4 != direction) {
                GridPoint here = point((from[at] < 0 ? at : from[at]) / 4);
                wires.add(new WireSegment(corner, here));
                corner = here;
                direction = from[at] < 0 ? direction : from[at] % 4;
            }
        }
    }

    private void occupy(WireSegment wire) {
        boolean flat = wire.y1() == wire.y2();
        for (int x = wire.x1(); x <= wire.x2(); x++) {
            for (int y = wire.y1(); y <= wire.y2(); y++) {
                grid[cell(new GridPoint(x, y))] |= flat ? FLAT : UPRIGHT;
            }
        }
        grid[cell(wire.start())] |= POINT;
        grid[cell(wire.end())] |= POINT;
    }
}
