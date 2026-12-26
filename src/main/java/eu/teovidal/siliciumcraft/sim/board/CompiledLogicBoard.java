package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.logic.DesignWarning;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.NetlistChecker;
import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.PartPath;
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
 * @param quartz  oscillateurs de la carte, dans l'ordre du plan
 */
public record CompiledLogicBoard(Netlist netlist, List<BoardPort> ports, List<Quartz> quartz)
        implements CompiledBoard {

    /** Oscillateur : le port de la netlist qu'il pilote, et sa demi-période en picosecondes. */
    public record Quartz(String port, long halfPeriodPs) {
    }

    /** Portes en transistors discrets : au-delà, il faut passer à la puce de silicium. */
    public static final int MAX_DISCRETE_GATES = 4_096;
    /** Portes d'une carte, puces comprises : borne la mémoire et la sauvegarde. */
    public static final int MAX_GATES = 32_768;
    /** Quartz d'une carte : chaque front les parcourt tous. */
    public static final int MAX_QUARTZ = 16;

    public CompiledLogicBoard {
        ports = List.copyOf(ports);
        quartz = List.copyOf(quartz);
    }

    @Override
    public LogicBoard start(Pinout pinout) {
        return new LogicBoard(this, pinout);
    }

    @Override
    public LogicBoard resume(Pinout pinout, BoardState state) {
        if (state instanceof BoardState.Logic logic) {
            return new LogicBoard(this, pinout, logic);
        }
        throw new IllegalArgumentException("Ce n'est pas l'état d'une carte logique");
    }

    /**
     * Compile un plan et vérifie qu'on peut en faire une carte. Peut demander plus d'une seconde pour
     * un très gros plan : à ne pas appeler sur le fil du serveur.
     *
     * @throws ErcException si le plan est incomplet, trop grand, ou si une sortie pilote trop d'entrées
     */
    static CompiledLogicBoard compile(LogicDesign design) {
        CompiledLogicBoard board = compileDie(design);
        if (board.quartz().size() > MAX_QUARTZ) {
            throw refused(Code.TOO_LARGE, board.quartz().size() + " > " + MAX_QUARTZ);
        }
        int discreteGates = PartsList.of(design).discreteGates();
        if (discreteGates > MAX_DISCRETE_GATES) {
            throw refused(Code.TOO_LARGE, discreteGates + " > " + MAX_DISCRETE_GATES);
        }
        return board;
    }

    /**
     * Vérifie un plan avant d'en graver une puce : les mêmes règles que pour une carte, sauf la limite de
     * transistors discrets. Mieux vaut le savoir avant d'avoir usé des wafers. Même durée que
     * {@link #compile}.
     *
     * @throws ErcException comme {@link #compile}
     */
    public static CompiledLogicBoard compileDie(LogicDesign design) {
        // Sans les brouillons : ils ne sont pas dans l'empreinte, qui sert de clé à ce résultat.
        Netlist netlist = SheetCompiler.compile(design.placedOnly()).netlist();
        if (netlist.gates().size() > MAX_GATES) {
            throw refused(Code.TOO_LARGE, netlist.gates().size() + " > " + MAX_GATES);
        }
        for (DesignWarning warning : NetlistChecker.check(netlist)) {
            if (warning instanceof DesignWarning.FanOutExceeded excess) {
                throw new ErcException(PartPath.issue(design, Code.FAN_OUT, excess.gate().name(),
                        excess.load() + " > " + excess.gate().specs().fanOut()));
            }
        }
        return new CompiledLogicBoard(netlist, BoardPort.of(design), quartz(design));
    }

    private static List<Quartz> quartz(LogicDesign design) {
        List<Quartz> quartz = new ArrayList<>();
        for (LogicPart part : design.sheet().parts()) {
            if (part.element() instanceof LogicElement.Clock clock && clock.quartz()) {
                quartz.add(new Quartz(CompiledLogic.clockPortName(part.ref()), clock.halfPeriodPs()));
            }
        }
        return quartz;
    }

    private static ErcException refused(Code code, String detail) {
        return new ErcException(new ErcIssue(code, new GridPoint(0, 0), detail));
    }
}
