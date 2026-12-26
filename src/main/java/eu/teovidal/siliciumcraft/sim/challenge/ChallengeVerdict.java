package eu.teovidal.siliciumcraft.sim.challenge;

/** Résultat d'un essai au banc de défis. */
public sealed interface ChallengeVerdict {

    /**
     * Le circuit fait ce qui est demandé.
     *
     * @param signature empreinte du circuit, voir {@link CircuitSignature}
     */
    record Passed(Measures measures, String signature) implements ChallengeVerdict {
    }

    record Failed(ChallengeFailure failure) implements ChallengeVerdict {
    }
}
