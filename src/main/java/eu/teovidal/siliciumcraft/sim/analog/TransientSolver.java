package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Solveur transitoire en Euler implicite (stable, du premier ordre). Le pas est constant, sauf si
 * l'appelant le change entre deux pas ({@link #setTimeStepS}).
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
 * <p>Si Newton-Raphson ne converge pas sur un pas (front trop raide pour Δt), le pas est
 * coupé en deux moitiés, elles-mêmes recoupées si besoin, comme prévu par
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §5. L'appelant ne voit que le pas demandé.
 *
 * <p>Les composants évolutifs ({@link EvolvingComponent} : relais, tubes) sont refusés : à pas fixe,
 * leur armature ou leur filament ne bougerait pas. Utiliser {@link AdaptiveSolver}.
 *
 * <p>Pour l'instant G est reconstruite et refactorisée à chaque pas. Pour un
 * circuit linéaire à pas fixe, elle est constante : factoriser une seule fois
 * est l'optimisation prévue par {@code docs/04-SIMULATION-ANALOGIQUE.md} §6.
 */
public final class TransientSolver {

    /**
     * Nombre maximal de divisions par 2 d'un pas qui ne converge pas (sans unité). À 6, un
     * pas est découpé au plus en 64, donc le coût d'un appel à {@link #step()} reste borné.
     */
    private static final int MAX_STEP_HALVINGS = 6;

    private final int nodeCount;
    private final List<VoltageSource> sources;
    /** Composants dans leur état courant ; la liste est remplacée en bloc à chaque avance. */
    private List<Component> components;
    private double timeStepS;
    /** Instant du dernier changement de pas, et nombre de pas faits depuis. */
    private double timeOriginS;
    private long stepCount;

    /**
     * @param circuit   circuit à simuler ; les conditions initiales sont celles
     *                  des condensateurs et des bobines
     * @param timeStepS pas de temps Δt en secondes (fini et strictement positif)
     * @throws IllegalArgumentException si le circuit contient un composant évolutif
     */
    public TransientSolver(Circuit circuit, double timeStepS) {
        this.nodeCount = circuit.nodeCount();
        this.sources = circuit.voltageSources();
        this.components = List.copyOf(circuit.components());
        for (Component component : components) {
            if (component instanceof EvolvingComponent) {
                throw new IllegalArgumentException("TransientSolver ne simule pas les composants évolutifs ("
                        + component.getClass().getSimpleName() + ") : utiliser AdaptiveSolver");
            }
        }
        setTimeStepS(timeStepS);
    }

    /**
     * Change le pas de temps à partir du prochain {@link #step()}.
     *
     * @param newTimeStepS pas de temps Δt en secondes (fini et strictement positif)
     */
    public void setTimeStepS(double newTimeStepS) {
        if (!(newTimeStepS > 0.0) || Double.isInfinite(newTimeStepS)) {
            throw new IllegalArgumentException(
                    "Pas de temps invalide (fini et > 0 requis) : " + newTimeStepS + " s");
        }
        timeOriginS = timeS();
        stepCount = 0;
        timeStepS = newTimeStepS;
    }

    /**
     * Avance d'un pas de temps.
     *
     * @return la solution à l'instant {@link #timeS()} (après l'avance)
     * @throws SingularMatrixException si le système n'a pas de solution unique
     * @throws NonConvergenceException si Newton-Raphson ne converge pas, même avec un pas
     *                                 réduit ; l'état du solveur est alors inchangé
     */
    public Solution step() {
        List<Component> stateBefore = components;
        try {
            Solution solution = advance(timeS(), timeStepS, MAX_STEP_HALVINGS);
            stepCount++;
            return solution;
        } catch (RuntimeException failure) {
            components = stateBefore; // une première moitié de pas avait pu aboutir
            throw failure;
        }
    }

    /**
     * Avance de {@code durationS} à partir de {@code startS}, en coupant l'intervalle en deux
     * si Newton-Raphson ne converge pas.
     */
    private Solution advance(double startS, double durationS, int halvingsLeft) {
        List<Component> next = new ArrayList<>(components);
        Solution solution;
        try {
            // Euler implicite : tout est évalué à la fin du pas, y compris les sources variables.
            solution = MnaSolver.solve(nodeCount, next, sources, durationS, startS + durationS);
        } catch (NonConvergenceException tooSteep) {
            if (halvingsLeft == 0) {
                throw tooSteep;
            }
            double halfS = durationS / 2.0;
            advance(startS, halfS, halvingsLeft - 1);
            return advance(startS + halfS, halfS, halvingsLeft - 1);
        }
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i) instanceof ReactiveComponent reactive) {
                next.set(i, reactive.advance(solution, durationS));
            }
        }
        components = next;
        return solution;
    }

    /** @return les composants dans leur état courant, dans l'ordre du circuit */
    public List<Component> components() {
        return Collections.unmodifiableList(components);
    }

    /** @return l'instant atteint, en secondes (0 avant le premier pas) */
    public double timeS() {
        // Un produit plutôt qu'une somme répétée : pas de dérive d'arrondi cumulée.
        return timeOriginS + stepCount * timeStepS;
    }

    /** @return le pas de temps, en secondes */
    public double timeStepS() {
        return timeStepS;
    }
}
