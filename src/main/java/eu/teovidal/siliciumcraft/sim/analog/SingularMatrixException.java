package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Levée quand le système {@code G·x = b} n'a pas de solution unique : un pivot
 * s'annule pendant la décomposition LU.
 *
 * <p>Causes typiques en électronique :
 * <ul>
 *   <li>un nœud (ou un sous-réseau) <b>flottant</b>, sans chemin vers la masse ;</li>
 *   <li>deux sources de tension en parallèle, ou une source en court-circuit.</li>
 * </ul>
 *
 * <p>Exception <i>non vérifiée</i> ({@code RuntimeException}) : Java distingue les
 * exceptions vérifiées (à déclarer avec {@code throws}) des autres ; C# n'a que
 * le second modèle.
 */
public class SingularMatrixException extends RuntimeException {

    private final int column;

    /**
     * @param column      colonne où le pivot s'annule : si elle est inférieure au
     *                    nombre de nœuds hors masse n, c'est la tension du nœud
     *                    {@code column + 1} ; sinon le courant de la source de
     *                    tension numéro {@code column - n}
     * @param pivotAbs    valeur absolue du meilleur pivot trouvé
     * @param thresholdAbs seuil sous lequel un pivot est considéré nul
     */
    public SingularMatrixException(int column, double pivotAbs, double thresholdAbs) {
        super("Matrice singulière : pivot nul à la colonne " + column + " (|pivot| = " + pivotAbs
                + " <= seuil " + thresholdAbs + "). Causes probables : nœud ou sous-réseau flottant"
                + " (sans chemin vers la masse), sources de tension en parallèle ou en court-circuit.");
        this.column = column;
    }

    /** @return la colonne où le pivot s'est annulé (voir le constructeur) */
    public int column() {
        return column;
    }
}
