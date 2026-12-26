package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PanelContactsTest {

    private static final double CABLE_OHM = 0.0112;

    /** Un panneau de 256 charges, un câble derrière chacune des 256, une lampe au bout et une source. */
    @Test
    @DisplayName("256 afficheurs en un nœud, avec un câble derrière chacun : une poignée de jonctions")
    void aBigPanelStaysFarBelowTheCeiling() {
        int tiles = 256;
        GridNetlist netlist = new GridNetlist();
        for (int node = 0; node <= tiles; node++) {
            netlist.addNode();
        }
        int panel = tiles;
        boolean[] isPanel = new boolean[tiles + 1];
        isPanel[panel] = true;
        List<GridNetlist.Link> links = new ArrayList<>();
        for (int cable = 0; cable < tiles; cable++) {
            links.add(new GridNetlist.Link(cable, panel, CABLE_OHM / 2));
            if (cable > 0) {
                links.add(new GridNetlist.Link(cable - 1, cable, CABLE_OHM));
            }
        }
        List<GridNetlist.Link> kept = PanelContacts.reduce(isPanel, links);
        assertEquals(tiles - 1 + 1, kept.size(), "les tronçons de câble et un seul contact");
        kept.forEach(link -> netlist.addLink(link.nodeA(), link.nodeB(), link.ohms()));
        for (int tile = 0; tile < tiles; tile++) {
            netlist.addLoad(panel, 2400.0);
        }
        netlist.addLoad(tiles - 1, 14.4); // la lampe témoin
        netlist.addSource(tiles - 1, 12.0, 0.1);

        GridSolution solution = GridSolver.solve(netlist);

        assertTrue(solution.voltageV(panel) > 9.0, "panneau : " + solution.voltageV(panel));
        assertTrue(solution.voltageV(tiles - 1) > 9.0, "lampe : " + solution.voltageV(tiles - 1));
    }

    @Test
    @DisplayName("Deux groupes de câbles séparés gardent chacun leur contact : le panneau les relie toujours")
    void separateCableGroupsKeepOneContactEach() {
        boolean[] isPanel = {true, false, false, false};
        List<GridNetlist.Link> links = List.of(new GridNetlist.Link(1, 0, 1), new GridNetlist.Link(2, 0, 1),
                new GridNetlist.Link(3, 0, 1), new GridNetlist.Link(1, 2, 1));

        assertEquals(List.of(links.get(3), links.get(0), links.get(2)), PanelContacts.reduce(isPanel, links));
    }
}
