package eu.teovidal.siliciumcraft.sim.invention;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;

/**
 * Circuit du joueur posé sur le banc de test, avec le rôle de ses broches. La masse est
 * toujours le nœud 0.
 *
 * @param circuit circuit <b>sans aucune source</b> : c'est le banc qui alimente et qui commande
 * @param inputs  broches d'entrée, dans l'ordre (1 à 4)
 * @param output  broche de sortie
 * @param supply  broche VCC
 * @param ratings limites de chaque composant du circuit, dans le même ordre
 * @param refs    repère du composant du schéma à l'origine de chacun, pour désigner la pièce d'un refus
 */
public record GateUnderTest(Circuit circuit, List<Node> inputs, Node output, Node supply,
                            List<Ratings> ratings, List<String> refs) {

    /** Nombre maximal d'entrées d'une porte (docs/05). */
    public static final int MAX_INPUTS = 4;

    public GateUnderTest {
        Objects.requireNonNull(circuit, "circuit");
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(supply, "supply");
        inputs = List.copyOf(inputs);
        ratings = List.copyOf(ratings);
        refs = List.copyOf(refs);
        if (ratings.size() != circuit.components().size() || refs.size() != ratings.size()) {
            throw new IllegalArgumentException("Il faut des limites et un repère pour chaque composant");
        }
        if (inputs.isEmpty() || inputs.size() > MAX_INPUTS) {
            throw new IllegalArgumentException(
                    "Une porte a de 1 à " + MAX_INPUTS + " entrées, pas " + inputs.size());
        }
        Set<Node> pins = new HashSet<>(inputs);
        pins.add(output);
        pins.add(supply);
        if (pins.size() != inputs.size() + 2 || pins.contains(Node.GROUND)) {
            throw new IllegalArgumentException(
                    "Deux broches sont reliées entre elles, ou une broche est reliée à la masse");
        }
    }

    /** Circuit sans schéma : les composants n'ont pas de repère. */
    public GateUnderTest(Circuit circuit, List<Node> inputs, Node output, Node supply,
                         List<Ratings> ratings) {
        this(circuit, inputs, output, supply, ratings,
                Collections.nCopies(circuit.components().size(), ""));
    }

    /** Circuit dont les composants sont indestructibles. */
    public GateUnderTest(Circuit circuit, List<Node> inputs, Node output, Node supply) {
        this(circuit, inputs, output, supply,
                Collections.nCopies(circuit.components().size(), Ratings.NONE));
    }
}
