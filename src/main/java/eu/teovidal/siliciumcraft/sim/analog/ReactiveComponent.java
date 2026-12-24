package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Composant à mémoire (condensateur, bobine, relais, transformateur) : son comportement à l'instant t
 * dépend d'un <b>état</b> hérité du pas précédent (tension aux bornes pour un
 * condensateur, courant pour une bobine).
 *
 * <p>En Euler implicite de pas Δt, chacun se ramène à une conductance équivalente
 * en parallèle avec une source de courant qui encode l'état (modèle compagnon,
 * voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §4). Le solveur n'a donc besoin
 * d'aucune inconnue supplémentaire : ces composants s'estampent comme une
 * résistance et une source de courant.
 *
 * <p>Les composants restent <b>immuables</b> (ce sont des données de design).
 * Après chaque pas, {@link TransientSolver} remplace chacun par le résultat de
 * {@link #advance}, un nouveau record dont l'état est mis à jour. C'est l'équivalent
 * de l'expression {@code with} d'un {@code record} C# : {@code cap with { VoltageV = … }}.
 */
public sealed interface ReactiveComponent extends Component permits Capacitor, Inductor, Relay,
        Transformer {

    /**
     * Calcule le composant à l'état suivant, à partir de la solution du pas qui
     * vient d'être résolu.
     *
     * @param solution  tensions des nœuds à la fin du pas
     * @param timeStepS durée du pas, en secondes
     * @return un composant identique dont l'état (tension ou courant) est à jour
     */
    ReactiveComponent advance(Solution solution, double timeStepS);

    /** @return l'état : tension d'un condensateur en volts, courant d'une bobine en ampères */
    double state();

    /** @return un composant identique, dans cet état */
    ReactiveComponent withState(double state);

    /** @throws IllegalArgumentException si la résistance série n'est pas finie et positive ou nulle */
    static void checkSeriesOhm(double ohms) {
        if (!(ohms >= 0.0) || Double.isInfinite(ohms)) {
            throw new IllegalArgumentException(
                    "Résistance série invalide (finie et >= 0 requis) : " + ohms + " Ω");
        }
    }
}
