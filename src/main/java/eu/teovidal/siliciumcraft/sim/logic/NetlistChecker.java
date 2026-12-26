package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayList;
import java.util.List;

/**
 * Vérification des règles de conception d'une netlist : boucles combinatoires et
 * sortance. Les erreurs qui empêchent la simulation sont, elles, refusées dès
 * {@link NetlistCompiler#compile}.
 */
public final class NetlistChecker {

    private NetlistChecker() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param netlist netlist à vérifier
     * @return les défauts trouvés, dans un ordre déterministe ; liste vide si tout va bien
     */
    public static List<DesignWarning> check(Netlist netlist) {
        List<DesignWarning> warnings = new ArrayList<>();
        for (List<Gate> loop : CombinationalGraph.of(netlist).loops()) {
            warnings.add(new DesignWarning.CombinationalLoop(loop));
        }

        // Charge d'un fil = nombre d'entrées de portes reliées. Une porte qui lit deux
        // fois le même fil compte pour deux : ce sont deux grilles à piloter.
        int[] loads = new int[netlist.wires().size()];
        for (Gate gate : netlist.gates()) {
            for (Wire input : gate.inputs()) {
                loads[input.index()]++;
            }
        }
        for (Gate gate : netlist.gates()) {
            int load = loads[gate.output().index()];
            if (load > gate.specs().fanOut()) {
                warnings.add(new DesignWarning.FanOutExceeded(gate, load));
            }
        }
        return warnings;
    }
}
