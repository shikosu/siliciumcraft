package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.List;
import java.util.concurrent.CancellationException;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.LinearRegulator;
import eu.teovidal.siliciumcraft.sim.analog.NonlinearComponent;
import eu.teovidal.siliciumcraft.sim.analog.OpAmp;
import eu.teovidal.siliciumcraft.sim.analog.Ota;
import eu.teovidal.siliciumcraft.sim.analog.Transformer;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;

/**
 * Travail de calcul d'un essai, et son plafond. Un nombre de pas ne suffit pas : selon le circuit, un pas coûte de
 * 10 µs à 400 µs, et bien plus quand Newton peine. On compte donc chaque itération de Newton à son prix :
 *
 * <pre>
 *   itération = fixe + ligne·n + élimination·n³ + Σ prix des composants          n : taille de la matrice
 * </pre>
 *
 * L'unité est la nanoseconde de la machine de mesure (Core i5-14400F, Java 21). Ce n'est pas une horloge : le compte
 * ne dépend que du schéma, et le même module donne partout le même verdict.
 */
final class WorkBudget {

    /** Plafond d'un essai : huit secondes et demie de la machine de mesure, dix au plus avec l'erreur du modèle. */
    static final long MAX_WORK_NS = 8_500_000_000L;

    // Prix mesurés sur des chaînes de 7 à 57 lignes et des empilements de 15 à 240 composants.
    private static final double ITERATION_NS = 700.0;
    private static final double ROW_NS = 110.0;
    /** Élimination de Gauss : n³/3 soustractions. */
    private static final double ELIMINATION_NS = 0.06;
    private static final double LINEAR_NS = 20.0;
    private static final double INDUCTOR_NS = 45.0;
    private static final double TRANSFORMER_NS = 90.0;
    private static final double JUNCTION_NS = 130.0;
    private static final double REGULATOR_NS = 250.0;
    private static final double OTA_NS = 450.0;
    private static final double OP_AMP_NS = 500.0;
    /** Un point d'une courbe, dans une transformée de Fourier : un sinus et un cosinus. */
    private static final double TRANSFORM_POINT_NS = 25.0;

    private final long iterationNs;
    private long spentNs;
    private int steps;

    /**
     * @param size       nombre de lignes de la matrice : nœuds sans la masse, et sources de tension
     * @param components composants de la carte
     */
    WorkBudget(int size, List<Component> components) {
        double ns = ITERATION_NS + ROW_NS * size + ELIMINATION_NS * size * size * size;
        for (Component component : components) {
            ns += switch (component) {
                case OpAmp opAmp -> OP_AMP_NS;
                case Ota ota -> OTA_NS;
                case LinearRegulator regulator -> REGULATOR_NS;
                case Transformer transformer -> TRANSFORMER_NS;
                case Inductor inductor -> INDUCTOR_NS;
                case NonlinearComponent junction -> JUNCTION_NS;
                default -> LINEAR_NS;
            };
        }
        this.iterationNs = Math.round(ns);
    }

    /**
     * Compte une itération de Newton. C'est aussi là que l'essai s'interrompt, quand le serveur ferme : un seul pas
     * peut en demander des milliers.
     *
     * @throws RejectedException     si le plafond est atteint
     * @throws CancellationException si le fil est interrompu
     */
    void spendIteration() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Essai interrompu");
        }
        spend(iterationNs);
    }

    /** Compte des transformées de Fourier : nombre de courbes lues, points de chacune. */
    void spendTransforms(int count, int points) {
        spend(Math.round(TRANSFORM_POINT_NS * count * points));
    }

    private void spend(long ns) {
        spentNs += ns;
        if (spentNs > MAX_WORK_NS) {
            throw new RejectedException(Reason.TRIAL_TOO_LONG);
        }
    }

    void countStep() {
        steps++;
    }

    /** @return les pas du solveur depuis le début de l'essai */
    int steps() {
        return steps;
    }

    /** @return le travail déjà fait, en nanosecondes de la machine de mesure */
    long spentNs() {
        return spentNs;
    }
}
