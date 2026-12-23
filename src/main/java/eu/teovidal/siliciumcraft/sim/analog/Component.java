package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Composant d'un circuit analogique.
 *
 * <p>Chaque composant ajoute son <b>tampon</b> (<i>stamp</i>) dans la matrice G
 * et le vecteur b du système {@code G·x = b}, sans rien savoir des autres
 * composants (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §2).
 *
 * <p>L'interface est {@code sealed} : la liste des implémentations est fermée et
 * connue du compilateur. Ajouter un composant exige de le déclarer dans
 * {@code permits}, et tout {@code switch} à motifs sur {@code Component} devra
 * alors le traiter (le compilateur vérifie l'exhaustivité).
 *
 * <p>Trois familles ont un comportement en plus : {@link ReactiveComponent} (à
 * mémoire : condensateur, bobine, relais, transformateur), {@link NonlinearComponent}
 * (à linéariser : diodes, transistors, triode) et {@link EvolvingComponent} (à
 * grandeur mécanique ou thermique : relais, tubes).
 */
public sealed interface Component
        permits Resistor, VoltageSource, CurrentSource, ReactiveComponent, NonlinearComponent,
        EvolvingComponent {

    /**
     * Ajoute la contribution de ce composant à G et b.
     *
     * @param system système en cours d'assemblage
     */
    void stamp(MnaSystem system);

    /**
     * Ce que le composant subit dans cette solution. Un composant à mémoire doit être dans son état
     * à la fin du pas qui a donné la solution.
     */
    Stress stress(Solution solution);
}
