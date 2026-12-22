package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.logic.DesignWarning;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.NetlistChecker;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Plan logique prêt à fonctionner sur une carte. Immuable : des cartes identiques le partagent.
 *
 * @param netlist portes et fils, hiérarchie aplatie
 * @param ports   ports du plan
 */
public record CompiledBoard(Netlist netlist, List<BoardPort> ports) {

    /** Portes d'une carte : au-delà, il faut passer à la puce de silicium. */
    public static final int MAX_GATES = 4_096;

    public CompiledBoard {
        ports = List.copyOf(ports);
    }

    /**
     * Compile un plan et vérifie qu'on peut en faire une carte. Peut demander plus d'une seconde pour
     * un très gros plan : à ne pas appeler sur le fil du serveur.
     *
     * @throws ErcException si le plan est incomplet, trop grand, ou si une sortie pilote trop d'entrées
     */
    public static CompiledBoard compile(LogicDesign design) {
        Netlist netlist = SheetCompiler.compile(design).netlist();
        if (netlist.gates().size() > MAX_GATES) {
            throw refused(Code.TOO_LARGE, netlist.gates().size() + " > " + MAX_GATES);
        }
        for (DesignWarning warning : NetlistChecker.check(netlist)) {
            if (warning instanceof DesignWarning.FanOutExceeded excess) {
                throw refused(Code.FAN_OUT, excess.gate().name() + " : " + excess.load() + " > "
                        + excess.gate().specs().fanOut());
            }
        }
        return new CompiledBoard(netlist, BoardPort.of(design));
    }

    private static ErcException refused(Code code, String detail) {
        return new ErcException(new ErcIssue(code, new GridPoint(0, 0), detail));
    }
}
