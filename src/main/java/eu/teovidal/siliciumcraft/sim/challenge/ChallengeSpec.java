package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;

/** Ce qu'un défi demande au circuit, et comment le banc le vérifie. */
public sealed interface ChallengeSpec permits LogicSpec, AnalogSpec {

    /** @return les ports imposés, entrées d'abord */
    List<ChallengePort> ports();

    /** @return l'étiquette de chaque port de ce sens, « A[8], B[8] » */
    default String labels(boolean inputs) {
        return String.join(", ", ports().stream().filter(port -> port.input() == inputs)
                .map(ChallengePort::label).toList());
    }
}
