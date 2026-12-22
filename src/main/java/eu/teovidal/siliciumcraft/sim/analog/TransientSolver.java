package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.List;

/**
 * Solveur transitoire à pas fixe, en Euler implicite (stable, du premier ordre).
 *
 * <p>À chaque appel de {@link #step()} :
 * <ol>
 *   <li>on assemble et on résout {@code G·x = b} avec les modèles compagnons
 *       des condensateurs et des bobines (état du pas précédent) ; s'il y a des
 *       composants non linéaires, {@link MnaSolver#solve} itère en partant de leur
 *       point de fonctionnement au pas précédent ;</li>
 *   <li>chaque composant à mémoire est remplacé par son état suivant
 *       ({@link ReactiveComponent#advance}).</li>
 * </ol>
 *
 * <p>Le solveur travaille sur une <b>copie</b> de la liste de composants : le
 * {@link Circuit} d'origine n'est jamais modifié, on peut donc en lancer
 * plusieurs simulations indépendantes.
 *
 * <p>Pour l'instant G est reconstruite et refactorisée à chaque pas. Pour un
 * circuit linéaire à pas fixe, elle est constante : factoriser une seule fois
 * est l'optimisation prévue par {@code docs/04-SIMULATION-ANALOGIQUE.md} §6.
 */
public final class TransientSolver {

    private final int nodeCount;
    private final List<VoltageSource> sources;
    private final List<Component> components;
    private final double timeStepS;
    private long stepCount;

    /**
     * @param circuit   circuit à simuler ; les conditions initiales sont celles
     *                  des condensateurs et des bobines
     * @param timeStepS pas de temps Δt en secondes (fini et strictement positif)
     */
    public TransientSolver(Circuit circuit, double timeStepS) {
        if (!(timeStepS > 0.0) || Double.isInfinite(timeStepS)) {
            throw new IllegalArgumentException(
                    "Pas de temps invalide (fini et > 0 requis) : " + timeStepS + " s");
        }
        this.nodeCount = circuit.nodeCount();
        this.sources = circuit.voltageSources();
        this.components = new ArrayList<>(circuit.components());
        this.timeStepS = timeStepS;
    }

    /**
     * Avance d'un pas de temps.
     *
     * @return la solution à l'instant {@link #timeS()} (après l'avance)
     * @throws SingularMatrixException si le système n'a pas de solution unique
     * @throws NonConvergenceException si Newton-Raphson ne converge pas ; l'instant et
     *                                 l'état des composants à mémoire sont alors inchangés
     */
    public Solution step() {
        Solution solution = MnaSolver.solve(nodeCount, components, sources, timeStepS);
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof ReactiveComponent reactive) {
                components.set(i, reactive.advance(solution, timeStepS));
            }
        }
        stepCount++;
        return solution;
    }

    /** @return l'instant atteint, en secondes (0 avant le premier pas) */
    public double timeS() {
        // Un produit plutôt qu'une somme répétée : pas de dérive d'arrondi cumulée.
        return stepCount * timeStepS;
    }

    /** @return le pas de temps, en secondes */
    public double timeStepS() {
        return timeStepS;
    }
}
