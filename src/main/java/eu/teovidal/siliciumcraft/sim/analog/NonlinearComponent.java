package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Composant non linéaire (diode, transistors, régulateur, AOP, OTA) : son courant n'est pas
 * proportionnel à sa tension, il ne peut donc pas s'écrire tel quel dans
 * {@code G·x = b}.
 *
 * <p>On le remplace par sa <b>tangente</b> autour d'un point de fonctionnement
 * supposé : une conductance en parallèle avec une source de courant. C'est ce
 * modèle tangent que {@link #stamp} écrit. {@link MnaSolver} résout, recalcule la
 * tangente au point obtenu avec {@link #linearize}, et recommence : c'est la
 * méthode de Newton-Raphson (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §5).
 *
 * <p>Comme pour {@link ReactiveComponent}, les composants restent immuables :
 * {@link #linearize} renvoie un nouveau record.
 */
public sealed interface NonlinearComponent extends Component permits Diode, Mosfet, Bjt, Triode,
        VacuumDiode, Zener, LinearRegulator, OpAmp, RailSource, Ota, Jfet {

    /**
     * Calcule le composant linéarisé autour de la solution qui vient d'être trouvée.
     * La variation du point de fonctionnement peut être limitée pour éviter que
     * l'exponentielle ne diverge.
     *
     * @param solution solution du système linéarisé à l'itération courante
     * @return un composant identique, dont le point de fonctionnement est à jour
     */
    NonlinearComponent linearize(Solution solution);

    /**
     * Écart entre la tension supposée pour calculer la tangente et celle que donne
     * la solution (la plus grande, si le composant en a plusieurs). S'il est nul, la tangente a été prise au bon endroit : la
     * solution du système linéarisé est aussi celle du circuit réel.
     *
     * @param solution solution obtenue avec la tangente actuelle
     * @return écart absolu, en volts
     */
    double linearizationErrorV(Solution solution);

    /** Plafond de {@link #linearizedAt} ; une jonction partie de 0 V arrive en une dizaine de fois. */
    int MAX_LINEARIZATIONS = 100;

    /**
     * Le composant au point de fonctionnement de cette solution, même loin du sien : {@link #linearize} n'avance que
     * d'un pas limité, on la répète donc jusqu'à y être.
     *
     * @return un composant identique, dont la tangente est prise au bon endroit, ou au plus près si le plafond est
     *         atteint
     */
    default NonlinearComponent linearizedAt(Solution solution) {
        NonlinearComponent component = this;
        for (int i = 0; i < MAX_LINEARIZATIONS
                && component.linearizationErrorV(solution) >= MnaSolver.NEWTON_TOLERANCE_V; i++) {
            component = component.linearize(solution);
        }
        return component;
    }
}
