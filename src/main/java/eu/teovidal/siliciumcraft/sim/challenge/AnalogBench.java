package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/**
 * Banc des défis analogiques. Il part de la carte telle qu'elle serait dans le monde
 * ({@link CircuitExtractor#forBoard}), avec la capacité de ses grilles et l'isolement du circuit imprimé.
 *
 * <p>Un composant qui grillerait à la longue fait rater le défi.
 */
final class AnalogBench {

    private AnalogBench() {
    }

    /**
     * @throws ChallengeException                                            si le circuit rate le défi
     * @throws eu.teovidal.siliciumcraft.sim.schematic.ErcException si le schéma est incorrect
     */
    static ChallengeVerdict.Passed run(AnalogSpec spec, SchematicDesign design, long maxWorkNs) {
        BoardSupply supply = Technology.of(design).supply();
        if (supply != spec.supply()) {
            throw new ChallengeException(ChallengeFailure.Rule.WRONG_SUPPLY,
                    supplyText(supply) + " ≠ " + supplyText(spec.supply()));
        }
        checkPorts(spec, design);
        AnalogRig rig = new AnalogRig(CircuitExtractor.forBoard(design), maxWorkNs);
        Map<Metric, Double> values = new EnumMap<>(spec.trial().run(rig));
        values.put(Metric.PARTS, (double) PartsList.of(design).total());
        return new ChallengeVerdict.Passed(new Measures(values), CircuitSignature.of(design, spec.ports()));
    }

    /** @return « 5 V » ou « ±12 V » */
    static String supplyText(BoardSupply supply) {
        return (supply.hasNegativeRail() ? "±" : "") + Math.round(supply.nominalV()) + " V";
    }

    private static void checkPorts(AnalogSpec spec, SchematicDesign design) {
        List<BoardPort> found = new ArrayList<>(BoardPort.of(design));
        List<String> missing = spec.ports().stream().filter(port -> !found.removeIf(port::matches))
                .map(ChallengePort::label).toList();
        if (!missing.isEmpty()) {
            throw new ChallengeException(ChallengeFailure.Rule.MISSING_PORTS, String.join(", ", missing));
        }
        List<String> extra = new ArrayList<>(found.stream().filter(BoardPort::input).map(BoardPort::name).toList());
        design.parts().stream().filter(part -> part.kind().equals("jack")).forEach(jack -> extra.add(jack.ref()));
        if (!extra.isEmpty()) {
            throw new ChallengeException(ChallengeFailure.Rule.EXTRA_INPUTS, String.join(", ", extra));
        }
    }
}
