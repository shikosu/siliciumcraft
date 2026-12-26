package eu.teovidal.siliciumcraft.challenge;

import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;

/** Réponse du serveur à un plan présenté au banc de défis. */
public sealed interface ChallengeOutcome {

    /**
     * @param measures   ce que le banc a mesuré
     * @param before     records du joueur avant cet essai ; vides s'il n'avait jamais réussi
     * @param copied     vrai si un autre joueur a déjà présenté ce circuit : il compte pour le joueur, pas pour le
     *                   classement
     * @param experience points reçus ; 0 si le défi était déjà réussi
     */
    record Passed(Measures measures, Measures before, boolean copied, int experience) implements ChallengeOutcome {
    }

    record Failed(ChallengeFailure failure) implements ChallengeOutcome {
    }

    /** Bogue du banc ; le journal du serveur en a la trace. */
    record Crashed() implements ChallengeOutcome {
    }

    /** L'essai n'a pas eu lieu. */
    record NotStarted(Reason reason) implements ChallengeOutcome {

        public enum Reason {
            /** Plus de plan de ce genre à cet endroit de l'inventaire. */
            NO_PLAN,
            /** Ce joueur a déjà un essai en cours. */
            BUSY,
            /** Trop de joueurs attendent. */
            QUEUE_FULL
        }
    }
}
