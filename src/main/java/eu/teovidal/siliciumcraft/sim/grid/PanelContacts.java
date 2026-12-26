package eu.teovidal.siliciumcraft.sim.grid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.UnionFind;

/**
 * Allège les contacts entre un panneau et les câbles qui le longent. Des câbles déjà reliés entre eux n'ont besoin que
 * d'<b>un</b> contact avec le panneau : sans cela, un câble derrière chaque afficheur ferait autant de jonctions que
 * d'afficheurs, et dépasserait le plafond du solveur ({@link GridSolver#MAX_JUNCTIONS}).
 *
 * <p>Ne change pas qui est relié à qui. La résistance négligée est celle de contacts en parallèle, d'un demi-bloc de
 * câble chacun.
 */
public final class PanelContacts {

    private PanelContacts() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param panel pour chaque nœud, vrai si c'est un panneau
     * @param links tronçons, les contacts à garder de préférence en premier
     * @return les tronçons sans panneau, puis un seul par panneau et par groupe de câbles
     */
    public static List<GridNetlist.Link> reduce(boolean[] panel, List<GridNetlist.Link> links) {
        UnionFind clusters = new UnionFind(panel.length);
        List<GridNetlist.Link> kept = new ArrayList<>();
        for (GridNetlist.Link link : links) {
            if (!panel[link.nodeA()] && !panel[link.nodeB()]) {
                clusters.join(link.nodeA(), link.nodeB());
                kept.add(link);
            }
        }
        Set<Long> contacts = new HashSet<>();
        for (GridNetlist.Link link : links) {
            boolean first = panel[link.nodeA()];
            if (first || panel[link.nodeB()]) {
                int display = first ? link.nodeA() : link.nodeB();
                int cable = first ? link.nodeB() : link.nodeA();
                if (contacts.add((long) display << 32 | clusters.root(cable))) {
                    kept.add(link);
                }
            }
        }
        return kept;
    }
}
