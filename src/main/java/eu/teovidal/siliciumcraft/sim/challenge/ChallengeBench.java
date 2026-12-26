package eu.teovidal.siliciumcraft.sim.challenge;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Point d'entrée des bancs de défis. Un essai dure de quelques millisecondes à quelques secondes : à appeler sur un
 * fil à part, qu'on peut interrompre ({@link java.util.concurrent.CancellationException}).
 */
public final class ChallengeBench {

    private ChallengeBench() {
    }

    /**
     * Essaie un circuit logique.
     *
     * @param seed graine des essais aléatoires ; le serveur en change à chaque fois
     */
    public static ChallengeVerdict run(Challenge challenge, LogicDesign design, long seed) {
        return run(challenge, design, seed, LogicBench.MAX_WORK);
    }

    static ChallengeVerdict run(Challenge challenge, LogicDesign design, long seed, long maxWork) {
        if (!(challenge.spec() instanceof LogicSpec spec)) {
            throw new IllegalArgumentException(challenge.id() + " n'est pas un défi logique");
        }
        return judged(challenge, () -> LogicBench.run(spec, design, seed, maxWork));
    }

    /** Essaie un circuit électronique. Rien n'y est tiré au sort. */
    public static ChallengeVerdict run(Challenge challenge, SchematicDesign design) {
        return run(challenge, design, AnalogRig.MAX_WORK_NS);
    }

    static ChallengeVerdict run(Challenge challenge, SchematicDesign design, long maxWorkNs) {
        if (!(challenge.spec() instanceof AnalogSpec spec)) {
            throw new IllegalArgumentException(challenge.id() + " n'est pas un défi analogique");
        }
        return judged(challenge, () -> AnalogBench.run(spec, design, maxWorkNs));
    }

    private interface Trial {
        ChallengeVerdict.Passed run();
    }

    private static ChallengeVerdict judged(Challenge challenge, Trial trial) {
        try {
            ChallengeVerdict.Passed passed = trial.run();
            return new ChallengeVerdict.Passed(passed.measures().only(challenge.metrics()), passed.signature());
        } catch (ChallengeException failed) {
            return new ChallengeVerdict.Failed(failed.failure());
        } catch (ErcException refused) {
            return new ChallengeVerdict.Failed(new ChallengeFailure.Refused(refused.issue()));
        }
    }
}
