package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Feuille principale prête à simuler, avec de quoi revenir au dessin.
 *
 * @param netlist netlist à plat, tous sous-circuits compris
 * @param nets    équipotentielles de la feuille principale
 * @param wires   fils de chaque équipotentielle, bit de poids faible d'abord
 * @param clocks  port d'entrée de chaque horloge de l'éditeur, et sa demi-période en picosecondes
 */
public record CompiledLogic(Netlist netlist, NetMap nets, List<List<Wire>> wires,
                            Map<String, Long> clocks) {

    public CompiledLogic {
        wires = List.copyOf(wires);
        clocks = Map.copyOf(clocks);
    }

    /** @return les fils visibles en ce point de la feuille, bit de poids faible d'abord */
    public List<Wire> wiresAt(GridPoint point) {
        OptionalInt net = nets.netAt(point);
        return net.isPresent() ? wires.get(net.getAsInt()) : List.of();
    }

    /** @return le nom du port d'une horloge de l'éditeur ; « # » est interdit dans un repère */
    public static String clockPortName(String ref) {
        return "#" + ref;
    }

    /** @return le nom du port 1 bit d'une entrée ou d'une sortie : « A », ou « A[3] » pour un bus */
    public static String portName(String ref, int width, int bit) {
        return width == 1 ? ref : ref + "[" + bit + "]";
    }
}
