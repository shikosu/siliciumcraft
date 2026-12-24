package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.Collections;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;

/**
 * Point de reprise d'une certification, pris entre deux tests. Il n'a de sens qu'avec le même plan, le même
 * tier et la même graine.
 *
 * @param nextTest       rang du prochain test à jouer ; les tests rv32ui puis le programme aléatoire
 * @param cyclesPerClass cycles comptés, un total par {@link InstrClass}
 * @param countPerClass  instructions comptées, un total par {@link InstrClass}
 * @param energyJ        énergie de commutation de ces cycles, en joules
 * @param work           calcul déjà dépensé, en événements et évaluations : le plafond vaut pour l'ensemble
 */
public record Checkpoint(int nextTest, List<Long> cyclesPerClass, List<Long> countPerClass, double energyJ,
                         long work) {

    private static final List<Long> ZEROS = Collections.nCopies(InstrClass.values().length, 0L);

    /** Début d'une certification. */
    public static final Checkpoint START = new Checkpoint(0, ZEROS, ZEROS, 0.0, 0);

    public Checkpoint {
        cyclesPerClass = List.copyOf(cyclesPerClass);
        countPerClass = List.copyOf(countPerClass);
        if (nextTest < 0 || nextTest > CertificationRun.TEST_COUNT || cyclesPerClass.size() != ZEROS.size()
                || countPerClass.size() != ZEROS.size() || !(energyJ >= 0.0) || work < 0) {
            throw new IllegalArgumentException("Point de reprise impossible");
        }
    }
}
