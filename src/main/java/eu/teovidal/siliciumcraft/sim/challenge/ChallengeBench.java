package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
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
        return judged(challenge, LogicValidator.validate(design),
                () -> LogicBench.run(spec, design, seed, maxWork));
    }

    /** Essaie un circuit électronique. Rien n'y est tiré au sort. */
    public static ChallengeVerdict run(Challenge challenge, SchematicDesign design) {
        return run(challenge, design, AnalogRig.MAX_WORK_NS);
    }

    static ChallengeVerdict run(Challenge challenge, SchematicDesign design, long maxWorkNs) {
        if (!(challenge.spec() instanceof AnalogSpec spec)) {
            throw new IllegalArgumentException(challenge.id() + " n'est pas un défi analogique");
        }
        return judged(challenge, DesignValidator.validate(design),
                () -> AnalogBench.run(spec, design, maxWorkNs));
    }

    private interface Trial {
        ChallengeVerdict.Passed run();
    }

    /** @param issues défauts de structure : un plan venu d'un client modifié peut en avoir */
    private static ChallengeVerdict judged(Challenge challenge, List<ErcIssue> issues, Trial trial) {
        if (!issues.isEmpty()) {
            return new ChallengeVerdict.Failed(new ChallengeFailure.Refused(issues.getFirst()));
        }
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
