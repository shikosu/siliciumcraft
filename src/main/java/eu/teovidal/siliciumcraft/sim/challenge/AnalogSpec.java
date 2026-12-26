package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.board.BoardSupply;

/**
 * Cahier des charges d'un circuit électronique. Ses broches sont des étiquettes d'entrée et de sortie, nommées
 * {@link #INPUT} et {@link #OUTPUT}.
 *
 * @param ports  broches imposées
 * @param supply alimentation demandée, donc technologie du schéma
 * @param trial  essais du banc
 */
public record AnalogSpec(List<ChallengePort> ports, BoardSupply supply, Trial trial) implements ChallengeSpec {

    public static final String INPUT = "IN";
    public static final String OUTPUT = "OUT";

    /** Circuit qui ne fait que fournir une tension ou un signal. */
    static final List<ChallengePort> OUTPUT_ONLY = List.of(ChallengePort.out(OUTPUT, 1));
    /** Circuit qui transforme un signal. */
    static final List<ChallengePort> INPUT_AND_OUTPUT =
            List.of(ChallengePort.in(INPUT, 1), ChallengePort.out(OUTPUT, 1));

    public AnalogSpec {
        ports = List.copyOf(ports);
    }

    /** Suite d'essais d'un défi. */
    @FunctionalInterface
    interface Trial {

        /**
         * @return les grandeurs mesurées, sauf le nombre de composants, que le banc compte lui-même
         * @throws ChallengeException si le circuit sort des tolérances
         */
        Map<Metric, Double> run(AnalogRig rig);
    }
}
