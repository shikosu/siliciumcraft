package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Levée quand la méthode de Newton-Raphson n'a pas convergé dans le nombre
 * d'itérations autorisé. Le solveur s'arrête toujours : il ne boucle jamais sans
 * fin et ne renvoie jamais une solution approximative sans le dire.
 */
public class NonConvergenceException extends RuntimeException {

    /**
     * @param iterations nombre d'itérations effectuées
     * @param errorV     plus grand écart de linéarisation restant, en volts
     * @param toleranceV écart maximal accepté, en volts
     */
    public NonConvergenceException(int iterations, double errorV, double toleranceV) {
        super("Non convergé après " + iterations + " itérations de Newton : écart restant "
                + errorV + " V (toléré : " + toleranceV + " V).");
    }
}
