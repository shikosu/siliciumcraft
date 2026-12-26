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
    /** Câbles entourés de blocs qui touchent l'air de la salle : on les suit une fois le volume connu. */
    private final Set<Pos> inlets = new HashSet<>();
    private final ArrayDeque<Pos> pendingInlets = new ArrayDeque<>();
    /** Groupe de câbles reliés en cours de lecture : cases à lire, entrées et sorties déjà comptées. */
    private final ArrayDeque<Conduit> group = new ArrayDeque<>();
    private final Set<Pos> traced = new HashSet<>();
    private int groupInlets;
    private int groupOutlets;
    /** Entrées des groupes déjà lus en entier. */
    private int settledInlets;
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
            } else if (!group.isEmpty()) {
                read += follow(probe, group.peek());
            } else if (!pendingInlets.isEmpty()) {
                trace(pendingInlets.poll());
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
            inlets.add(pos);
            pendingInlets.add(pos);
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

    private void trace(Pos cable) {
        if (traced.add(cable)) {
            group.add(new Conduit(cable));
        }
    }

    /**
     * Lit la voisine suivante d'un câble entouré de blocs. L'air passe d'un bout à l'autre d'un groupe de câbles
     * reliés : il n'y a pas plus de fuites que d'entrées dans la salle, ni que de sorties dehors. Un câble posé au sol
     * sous une machine ne mène nulle part et ne fuit pas ; un trou vers une ligne qui se ramifie compte une fois.
     *
     * @return le nombre de cases lues : 0 ou 1
     */
    private int follow(Probe probe, Conduit conduit) {
        if (conduit.side == SIDES.length) {
            group.poll();
            settle(conduit);
            return 0;
        }
        int[] side = SIDES[conduit.side++];
        Pos pos = new Pos(conduit.pos.x() + side[0], conduit.pos.y() + side[1], conduit.pos.z() + side[2]);
        if (volume.contains(pos) || traced.contains(pos)) {
            return 0;
        }
        switch (probe.cell(pos)) {
            case AIR, UNLOADED -> conduit.leadsOut = true;
            case POROUS -> trace(pos);
            case WALL, DOOR, OPEN_DOOR -> {
                // Une porte échange de l'air pour son compte.
            }
        }
        return 1;
    }

    /** Compte un câble lu en entier, puis son groupe si c'était le dernier. */
    private void settle(Conduit conduit) {
        groupInlets += inlets.contains(conduit.pos) ? 1 : 0;
        groupOutlets += conduit.leadsOut ? 1 : 0;
        if (group.isEmpty()) {
            leaks += Math.min(groupInlets, groupOutlets);
            settledInlets += groupInlets;
            groupInlets = 0;
            groupOutlets = 0;
        } else if (traced.size() > MAX_CELLS) {
            // Des câbles enterrés peuvent aller très loin : au-delà, chaque entrée qui reste compte comme une fuite.
            leaks += inlets.size() - settledInlets;
            group.clear();
            pendingInlets.clear();
        }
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
