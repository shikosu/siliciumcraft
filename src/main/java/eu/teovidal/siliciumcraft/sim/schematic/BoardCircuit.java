package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Circuit d'une carte, avec ce que la carte elle-même y ajoute :
 *
 * <pre>
 *   composants du joueur │ isolement de chaque nœud │ [ R, I ] de chaque entrée │ source VCC
 * </pre>
 *
 * Une entrée est pilotée par une source de Norton, une résistance en parallèle avec une source de
 * courant. Contrairement à une source de tension, elle n'ajoute aucune inconnue au système, et on la
 * débranche en changeant ses valeurs.
 *
 * @param circuit     circuit complet
 * @param origins     composant du schéma à l'origine de chacun des <b>premiers</b> composants du circuit
 * @param ratings     leurs limites, dans le même ordre
 * @param supplyIndex indice de la source VCC ; vide si le schéma n'utilise pas VCC
 * @param inputs      indice de la résistance de chaque entrée ; sa source de courant est à l'indice suivant
 * @param outputs     nœud de chaque sortie
 * @param supply      alimentation de la carte, choisie par la technologie du schéma
 */
public record BoardCircuit(Circuit circuit, List<Part> origins, List<Ratings> ratings,
                           OptionalInt supplyIndex, Map<String, Integer> inputs,
                           Map<String, Node> outputs, BoardSupply supply) {

    /**
     * Isolement du circuit imprimé entre un nœud et la masse, en ohms. Il donne une tension définie à
     * un nœud que rien ne pilote, sur le schéma ou parce qu'un composant a grillé.
     */
    public static final double INSULATION_OHM = 1.0e9;

    /** Résistance de sortie de l'appareil qui pilote une entrée, en ohms (ordre de grandeur CMOS). */
    private static final double DRIVER_OHM = 50.0;

    /**
     * Sur une carte à relais, chaque sortie est ramenée à la masse : sinon un contact ouvert (1 GΩ) et
     * l'isolement (1 GΩ) y laisseraient la moitié de VCC.
     */
    private static final double RELAY_PULL_DOWN_OHM = 1.0e6;

    public BoardCircuit {
        origins = List.copyOf(origins);
        ratings = List.copyOf(ratings);
        inputs = Map.copyOf(inputs);
        outputs = Map.copyOf(outputs);
    }

    /** Circuit d'une carte logique, alimentée en 5 V. */
    public BoardCircuit(Circuit circuit, List<Part> origins, List<Ratings> ratings, OptionalInt supplyIndex,
                        Map<String, Integer> inputs, Map<String, Node> outputs) {
        this(circuit, origins, ratings, supplyIndex, inputs, outputs, BoardSupply.LOGIC_5V);
    }

    /** Complète le circuit du joueur avec ce que la carte ajoute. */
    static BoardCircuit of(Circuit circuit, List<Part> origins, List<Ratings> ratings, Node supply,
                           Map<String, Node> inputs, Map<String, Node> outputs, BoardSupply boardSupply) {
        for (int index = 1; index < circuit.nodeCount(); index++) {
            circuit.add(new Resistor(new Node(index), Node.GROUND, INSULATION_OHM));
        }
        Map<String, Integer> inputIndex = new HashMap<>();
        inputs.forEach((name, node) -> {
            inputIndex.put(name, circuit.components().size());
            circuit.add(floating(node));
            circuit.add(new CurrentSource(Node.GROUND, node, 0.0));
        });
        if (boardSupply == BoardSupply.RELAY_12V) {
            outputs.values().stream().distinct().filter(node -> !node.isGround())
                    .forEach(node -> circuit.add(new Resistor(node, Node.GROUND, RELAY_PULL_DOWN_OHM)));
        }
        OptionalInt supplyIndex = OptionalInt.empty();
        if (supply != null) {
            supplyIndex = OptionalInt.of(circuit.components().size());
            circuit.add(new VoltageSource(supply, Node.GROUND, 0.0));
        }
        return new BoardCircuit(circuit, origins, ratings, supplyIndex, inputIndex, outputs, boardSupply);
    }

    /** @return la résistance d'une entrée que personne ne pilote */
    public static Resistor floating(Node node) {
        return new Resistor(node, Node.GROUND, INSULATION_OHM);
    }

    /** @return la résistance d'une entrée pilotée */
    public static Resistor driving(Node node) {
        return new Resistor(node, Node.GROUND, DRIVER_OHM);
    }

    /** @return la source de courant qui, avec {@link #driving}, impose cette tension à vide */
    public static CurrentSource drive(Node node, double volts) {
        return new CurrentSource(Node.GROUND, node, volts / DRIVER_OHM);
    }

    /**
     * Puissance fournie au circuit par une entrée pilotée, en watts. La carte la prend au réseau : un signal
     * de redstone ou de bus ne porte pas d'énergie. Un courant absorbé par l'entrée ne lui rend rien.
     *
     * @param volts tension imposée à vide
     * @param nodeV tension de l'entrée
     */
    public static double driverPowerW(double volts, double nodeV) {
        return Math.max(0.0, volts * (volts - nodeV) / DRIVER_OHM);
    }

    /** @return pourquoi ce circuit ne se calcule pas, avec le composant à montrer s'il est connu */
    public ErcIssue explain(RuntimeException failure) {
        if (failure instanceof NonConvergenceException newton) {
            Part part = origins.get(newton.componentIndex()); // seuls ceux du joueur sont non linéaires
            return new ErcIssue(ErcIssue.Code.NOT_CONVERGED, new GridPoint(part.x(), part.y()), part.ref());
        }
        return new ErcIssue(ErcIssue.Code.NUMERICAL, new GridPoint(0, 0), "");
    }
}
