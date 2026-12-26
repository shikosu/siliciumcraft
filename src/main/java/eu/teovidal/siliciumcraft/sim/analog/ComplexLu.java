package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Décomposition LU d'une matrice complexe, avec pivot partiel : la même que {@link MnaSolver#factor}, avec les mêmes
 * seuils (décisions D26 et D28). Les parties réelle et imaginaire sont dans deux tableaux de {@code double}, sans
 * aucun objet créé dans les boucles.
 *
 * <p>La taille d'un nombre est ici |re| + |im|, moins chère que le module et assez proche (au pire √2 fois plus).
 */
final class ComplexLu {

    private final double[][] re;
    private final double[][] im;
    private final int[] rowOrder;

    /**
     * @param re partie réelle, <b>détruite</b>
     * @param im partie imaginaire, <b>détruite</b>
     * @throws SingularMatrixException si un pivot est inutilisable
     */
    ComplexLu(double[][] re, double[][] im) {
        this.re = re;
        this.im = im;
        this.rowOrder = new int[re.length];
        for (int i = 0; i < rowOrder.length; i++) {
            rowOrder[i] = i;
        }
        for (int k = 0; k < rowOrder.length; k++) {
            choosePivot(k);
            eliminateBelow(k);
        }
    }

    private double size(int row, int column) {
        return Math.abs(re[row][column]) + Math.abs(im[row][column]);
    }

    private void choosePivot(int k) {
        int pivotRow = k;
        double pivotSize = size(k, k);
        for (int i = k + 1; i < rowOrder.length; i++) {
            double candidate = size(i, k);
            if (candidate > pivotSize) {
                pivotSize = candidate;
                pivotRow = i;
            }
        }
        if (size(k, k) >= MnaSolver.DIAGONAL_PREFERENCE_REL * pivotSize) {
            pivotRow = k;
            pivotSize = size(k, k);
        }
        double subtracted = 0.0;
        for (int j = 0; j < k; j++) {
            subtracted += size(pivotRow, j) * size(j, k);
        }
        if (!(pivotSize > MnaSolver.PIVOT_NOISE_REL * subtracted)) { // forme qui rejette aussi NaN
            throw MnaSolver.numericalFailure("pivot " + pivotSize + " à la colonne " + k + " en petits signaux");
        }
        if (pivotRow != k) {
            double[] rowRe = re[k];
            double[] rowIm = im[k];
            re[k] = re[pivotRow];
            im[k] = im[pivotRow];
            re[pivotRow] = rowRe;
            im[pivotRow] = rowIm;
            int index = rowOrder[k];
            rowOrder[k] = rowOrder[pivotRow];
            rowOrder[pivotRow] = index;
        }
    }

    private void eliminateBelow(int k) {
        int n = rowOrder.length;
        double[] pivotRe = re[k];
        double[] pivotIm = im[k];
        Complex inverse = new Complex(pivotRe[k], pivotIm[k]).inverse();
        for (int i = k + 1; i < n; i++) {
            double[] rowRe = re[i];
            double[] rowIm = im[i];
            if (rowRe[k] == 0.0 && rowIm[k] == 0.0) {
                continue; // fréquent : un nœud n'a que quelques voisins
            }
            double lRe = rowRe[k] * inverse.re() - rowIm[k] * inverse.im();
            double lIm = rowRe[k] * inverse.im() + rowIm[k] * inverse.re();
            rowRe[k] = lRe;
            rowIm[k] = lIm;
            for (int j = k + 1; j < n; j++) {
                rowRe[j] -= lRe * pivotRe[j] - lIm * pivotIm[j];
                rowIm[j] -= lRe * pivotIm[j] + lIm * pivotRe[j];
            }
        }
    }

    /**
     * Résout le système pour un second membre réel : la source d'essai sert de référence de phase.
     *
     * @param b    second membre (non modifié)
     * @param xRe  reçoit la partie réelle de la solution
     * @param xIm  reçoit sa partie imaginaire
     * @throws SingularMatrixException si le résultat n'est pas fini
     */
    void solve(double[] b, double[] xRe, double[] xIm) {
        int n = rowOrder.length;
        for (int i = 0; i < n; i++) {
            double sumRe = b[rowOrder[i]];
            double sumIm = 0.0;
            for (int j = 0; j < i; j++) {
                sumRe -= re[i][j] * xRe[j] - im[i][j] * xIm[j];
                sumIm -= re[i][j] * xIm[j] + im[i][j] * xRe[j];
            }
            xRe[i] = sumRe;
            xIm[i] = sumIm;
        }
        for (int i = n - 1; i >= 0; i--) {
            double sumRe = xRe[i];
            double sumIm = xIm[i];
            for (int j = i + 1; j < n; j++) {
                sumRe -= re[i][j] * xRe[j] - im[i][j] * xIm[j];
                sumIm -= re[i][j] * xIm[j] + im[i][j] * xRe[j];
            }
            Complex x = new Complex(sumRe, sumIm).dividedBy(new Complex(re[i][i], im[i][i]));
            xRe[i] = x.re();
            xIm[i] = x.im();
            if (!Double.isFinite(x.re() + x.im())) {
                throw MnaSolver.numericalFailure("résultat non fini à la colonne " + i + " en petits signaux");
            }
        }
    }
}
