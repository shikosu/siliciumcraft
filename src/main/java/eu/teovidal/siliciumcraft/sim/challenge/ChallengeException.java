package eu.teovidal.siliciumcraft.sim.challenge;

/** Fin anticipée d'un essai ; reste dans ce paquetage, où elle devient un {@link ChallengeVerdict.Failed}. */
final class ChallengeException extends RuntimeException {

    private final transient ChallengeFailure failure;

    ChallengeException(ChallengeFailure failure) {
        super(failure.toString(), null, false, false); // sans pile : ce n'est pas un bogue
        this.failure = failure;
    }

    ChallengeException(ChallengeFailure.Rule rule, String detail) {
        this(new ChallengeFailure.Broken(rule, detail));
    }

    ChallengeFailure failure() {
        return failure;
    }
}
