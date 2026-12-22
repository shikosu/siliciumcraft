package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Circuit prêt à simuler, avec de quoi revenir au dessin : quel nœud est sous ce point, quel
 * composant du schéma a produit celui-ci.
 *
 * @param circuit   circuit pour le solveur
 * @param nets      équipotentielles du dessin
 * @param nodeOfNet nœud de chaque équipotentielle ; absent si aucun composant n'y est relié
 * @param origins   composant du schéma à l'origine de chaque composant du circuit, dans le même ordre
 * @param ratings   limites de chaque composant du circuit, dans le même ordre
 */
public record ExtractedCircuit(Circuit circuit, NetMap nets, Map<Integer, Node> nodeOfNet,
                               List<Part> origins, List<Ratings> ratings) {

    public ExtractedCircuit {
        nodeOfNet = Map.copyOf(nodeOfNet);
        origins = List.copyOf(origins);
        ratings = List.copyOf(ratings);
    }

    /** @return le nœud électrique visible en ce point de la feuille */
    public Optional<Node> nodeAt(GridPoint point) {
        OptionalInt net = nets.netAt(point);
        return net.isPresent() ? Optional.ofNullable(nodeOfNet.get(net.getAsInt())) : Optional.empty();
    }

    /** @return la source de 0 V de l'ampèremètre dont ce point est le centre */
    public Optional<VoltageSource> ammeterAt(GridPoint point) {
        for (int i = 0; i < origins.size(); i++) {
            Part part = origins.get(i);
            if (part.kind().equals("ammeter") && part.x() == point.x() && part.y() == point.y()
                    && circuit.components().get(i) instanceof VoltageSource source) {
                return Optional.of(source);
            }
        }
        return Optional.empty();
    }

    /** Traduit un échec du solveur en défaut du schéma, placé au bon endroit. */
    public ErcIssue explain(SingularMatrixException failure) {
        Code code = switch (failure.kind()) {
            case FLOATING_NODES -> Code.FLOATING_NODE;
            case VOLTAGE_SOURCE_LOOP -> Code.SOURCE_LOOP;
            case NUMERICAL -> Code.NUMERICAL;
        };
        Map<Node, Part> partOfNode = new HashMap<>();
        for (Node node : failure.nodes()) {
            partAt(node).ifPresent(part -> partOfNode.put(node, part));
        }
        // La masse est rarement l'endroit intéressant : on montre d'abord un autre nœud.
        return failure.nodes().stream()
                .filter(node -> !node.isGround() && partOfNode.containsKey(node))
                .findFirst()
                .map(node -> issueOn(code, partOfNode.get(node)))
                .orElseGet(() -> issueOn(code, origins.isEmpty() ? null : origins.getFirst()));
    }

    /** Traduit un échec de convergence : montre le composant le plus loin du but. */
    public ErcIssue explain(NonConvergenceException failure) {
        return issueOn(Code.NOT_CONVERGED, origins.get(failure.componentIndex()));
    }

    private static ErcIssue issueOn(Code code, Part part) {
        return part == null ? new ErcIssue(code, new GridPoint(0, 0), "")
                : new ErcIssue(code, new GridPoint(part.x(), part.y()), part.ref());
    }

    /** @return un composant du schéma relié à ce nœud */
    private Optional<Part> partAt(Node node) {
        for (Part part : origins) {
            for (Pin pin : ComponentCatalog.find(part.kind()).orElseThrow().pins()) {
                if (nodeAt(part.positionOf(pin)).filter(node::equals).isPresent()) {
                    return Optional.of(part);
                }
            }
        }
        return Optional.empty();
    }
}
