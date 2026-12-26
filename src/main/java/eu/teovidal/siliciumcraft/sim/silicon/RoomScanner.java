package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Détection d'une salle : remplissage par diffusion à partir de la case soufflée par un filtre. Le
 * balayage avance par tranches ({@link #advance}) : une grande pièce retarde sa détection, jamais le tick.
 *
 * <p>Le monde est vu à travers une {@link Probe} : cette classe ne connaît pas Minecraft.
 */
public final class RoomScanner {

    /** Volume maximal d'une salle, en cases (1 case = 1 m³). */
    public static final int MAX_CELLS = 4096;

    /** Position d'une case. */
    public record Pos(int x, int y, int z) {
    }

    /** Les six voisins d'une case. */
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Nature d'une case. */
    public enum Cell {
        /** Fait partie du volume (air, machine, câble posé dans la pièce). */
        AIR,
        WALL,
        /** Porte ou trappe fermée. */
        DOOR,
        OPEN_DOOR,
        /** Câble entouré de blocs : il fuit s'il mène hors de la salle. */
        POROUS,
        /** Chunk non chargé : on ne peut rien dire. */
        UNLOADED
    }

    public enum Result {
        SCANNING,
        /** Volume fermé : c'est une salle. */
        ENCLOSED,
        /** Ouvert sur le ciel. */
        OPEN,
        TOO_LARGE,
        UNLOADED,
        /** La case soufflée n'est pas de l'air. */
        BLOCKED
    }

    /** Lecture du monde. */
    public interface Probe {
        Cell cell(Pos pos);

        /** @return vrai si cette case d'air n'a rien au-dessus d'elle : elle est dehors */
        boolean outside(Pos pos);
    }

    /** Passage possible à travers la porte {@code door} vers la case {@code far}. */
    public record Doorway(Pos door, Pos far) {
    }

    /** Case à lire, avec la case d'air par laquelle on l'a atteinte. */
    private record Visit(Pos pos, Pos from) {
    }

    /** Câble entouré de blocs, dont on lit les voisines une à une. */
    private static final class Conduit {
        private final Pos pos;
        /** Câbles entourés de blocs qui le prolongent. */
        private final List<Pos> next = new ArrayList<>();
        private int side;
        private boolean leadsOut;

        Conduit(Pos pos) {
            this.pos = pos;
        }
    }

    private final Pos start;
    private final ArrayDeque<Visit> pending = new ArrayDeque<>();
    /** Portes dont il reste à lire l'autre côté. */
    private final ArrayDeque<Doorway> pendingDoors = new ArrayDeque<>();
    /** Câbles à suivre jusqu'à l'air libre, une fois le volume connu. */
    private final ArrayDeque<Conduit> conduits = new ArrayDeque<>();
    private int followed;
    private final Set<Pos> seen = new HashSet<>();
    private final Set<Pos> volume = new LinkedHashSet<>();
    private final List<Doorway> doorways = new ArrayList<>();
    private int leaks;
    private Result result = Result.SCANNING;

    public RoomScanner(Pos start) {
        this.start = start;
        seen.add(start);
        pending.add(new Visit(start, start));
    }

    /**
     * Lit au plus {@code maxCells} cases.
     *
     * @return le nombre de cases lues
     */
    public int advance(Probe probe, int maxCells) {
        int read = 0;
        while (result == Result.SCANNING && read < maxCells) {
            if (!pending.isEmpty()) {
                read++;
                visit(probe, pending.poll());
            } else if (!pendingDoors.isEmpty()) {
                read++;
                lookBehind(probe, pendingDoors.poll());
            } else if (!conduits.isEmpty()) {
                read += follow(probe, conduits.peek());
            } else {
                // Une porte qui donne sur la pièce elle-même n'échange rien.
                doorways.removeIf(doorway -> volume.contains(doorway.far()));
                result = Result.ENCLOSED;
            }
        }
        return read;
    }

    private void visit(Probe probe, Visit visit) {
        Pos pos = visit.pos();
        Cell cell = probe.cell(pos);
        if (cell == Cell.UNLOADED) {
            result = Result.UNLOADED;
        } else if (cell != Cell.AIR && pos.equals(start)) {
            result = Result.BLOCKED;
        } else if (cell == Cell.POROUS) {
            conduits.add(new Conduit(pos));
        } else if (cell == Cell.DOOR || cell == Cell.OPEN_DOOR) {
            Pos from = visit.from();
            pendingDoors.add(new Doorway(pos, new Pos(2 * pos.x() - from.x(), 2 * pos.y() - from.y(),
                    2 * pos.z() - from.z())));
        } else if (cell == Cell.AIR) {
            expand(probe, pos);
        }
    }

    private void expand(Probe probe, Pos pos) {
        if (probe.outside(pos)) {
            result = Result.OPEN;
            return;
        }
        if (volume.size() == MAX_CELLS) {
            result = Result.TOO_LARGE;
            return;
        }
        volume.add(pos);
        for (int[] side : SIDES) {
            Pos next = new Pos(pos.x() + side[0], pos.y() + side[1], pos.z() + side[2]);
            if (seen.add(next)) {
                pending.add(new Visit(next, pos));
            }
        }
    }

    /**
     * Lit la voisine suivante d'un câble entouré de blocs. S'il touche de l'air qui n'est pas celui de la salle, il
     * fuit et on s'arrête là ; sinon on passe aux câbles qui le prolongent. Un câble posé au sol sous une machine ne
     * mène nulle part : il ne fuit pas.
     *
     * @return le nombre de cases lues : 0 ou 1
     */
    private int follow(Probe probe, Conduit conduit) {
        if (conduit.side == SIDES.length) {
            conduits.poll();
            if (conduit.leadsOut) {
                leaks++;
            } else if (++followed == MAX_CELLS) {
                // Un câble enterré peut être très long : au-delà, on le compte comme une fuite.
                leaks += conduits.size() + (conduit.next.isEmpty() ? 0 : 1);
                conduits.clear();
            } else {
                conduit.next.stream().filter(seen::add).forEach(pos -> conduits.add(new Conduit(pos)));
            }
            return 0;
        }
        int[] side = SIDES[conduit.side++];
        Pos pos = new Pos(conduit.pos.x() + side[0], conduit.pos.y() + side[1], conduit.pos.z() + side[2]);
        if (volume.contains(pos)) {
            return 0;
        }
        switch (probe.cell(pos)) {
            case AIR, UNLOADED -> conduit.leadsOut = true;
            case POROUS -> conduit.next.add(pos);
            case WALL, DOOR, OPEN_DOOR -> {
                // Une porte échange de l'air pour son compte.
            }
        }
        return 1;
    }

    private void lookBehind(Probe probe, Doorway doorway) {
        Cell far = probe.cell(doorway.far());
        if (far == Cell.AIR || far == Cell.POROUS || far == Cell.OPEN_DOOR) {
            doorways.add(doorway);
        }
    }

    public Pos start() {
        return start;
    }

    public Result result() {
        return result;
    }

    /** @return les cases du volume ; complet seulement si {@link Result#ENCLOSED} */
    public Set<Pos> volume() {
        return Collections.unmodifiableSet(volume);
    }

    public List<Doorway> doorways() {
        return Collections.unmodifiableList(doorways);
    }

    /** @return le nombre de câbles qui percent la paroi ; complet seulement si {@link Result#ENCLOSED} */
    public int leaks() {
        return leaks;
    }
}
