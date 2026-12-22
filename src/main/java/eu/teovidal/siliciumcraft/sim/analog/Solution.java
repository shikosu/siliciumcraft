package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Map;

/**
 * Solution du système MNA à un instant donné (point de fonctionnement DC ou
 * un pas de temps du transitoire) : les tensions de tous les nœuds (masse
 * comprise, à 0 V) et le courant de chaque source de tension.
 *
 * <p>Convention : le courant d'une source de tension est compté <b>entrant par
 * sa borne +</b> ; il est négatif quand la source débite dans le circuit.
 *
 * <p>Les clés des tables sont des records, comparés <i>par valeur</i>. Deux
 * sources strictement identiques entre les mêmes nœuds donneraient de toute
 * façon un système singulier, rejeté avant d'arriver ici.
 *
 * @param nodeVoltagesV   tension de chaque nœud, en volts
 * @param sourceCurrentsA courant de chaque source de tension, en ampères
 */
public record Solution(Map<Node, Double> nodeVoltagesV,
                         Map<VoltageSource, Double> sourceCurrentsA) {

    /** Copies défensives : le résultat reste immuable même si l'appelant modifie ses tables. */
    public Solution {
        nodeVoltagesV = Map.copyOf(nodeVoltagesV);
        sourceCurrentsA = Map.copyOf(sourceCurrentsA);
    }

    /**
     * @param node nœud du circuit résolu
     * @return tension du nœud par rapport à la masse, en volts
     */
    public double voltage(Node node) {
        Double volts = nodeVoltagesV.get(node);
        if (volts == null) {
            throw new IllegalArgumentException("Nœud " + node.index() + " absent de la solution");
        }
        return volts;
    }

    /**
     * @param source source de tension du circuit résolu
     * @return courant de la source, en ampères (entrant par la borne +)
     */
    public double current(VoltageSource source) {
        Double amps = sourceCurrentsA.get(source);
        if (amps == null) {
            throw new IllegalArgumentException("Source absente de la solution : " + source);
        }
        return amps;
    }
}
