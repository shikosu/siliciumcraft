package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Optional;

/**
 * Valeurs propres d'une matrice réelle quelconque, par l'algorithme QR.
 *
 * <pre>
 *   1. équilibrage     A ← D⁻¹·A·D, D diagonale        lignes et colonnes de même taille
 *   2. Hessenberg      A ← L⁻¹·A·L                     plus rien sous la première sous-diagonale
 *   3. QR décalé       A − s·I = Q·R, A ← R·Q + s·I    la dernière sous-diagonale tend vers 0
 * </pre>
 *
 * Aucune de ces étapes ne change les valeurs propres. À la fin, elles sont sur la diagonale. Le calcul de l'étape 3 est
 * complexe : un seul décalage par itération suffit alors, même pour une paire conjuguée.
 */
final class Eigenvalues {

    /** Itérations admises pour isoler une valeur propre ; il en faut 2 ou 3 en général. */
    private static final int MAX_ITERATIONS = 60;
    /** Toutes les dix itérations sans succès, un décalage arbitraire casse un éventuel cycle. */
    private static final int STALL_PERIOD = 10;
    /** Précision relative d'un {@code double}. */
    private static final double EPSILON = Math.ulp(1.0);
    /** Passes d'équilibrage : il s'arrête presque toujours avant. */
    private static final int MAX_BALANCING_PASSES = 20;
    /** Un équilibrage qui gagne moins que cette fraction (sans unité) n'est pas fait. */
    private static final double BALANCING_GAIN = 0.95;

    private Eigenvalues() {
    }

    /**
     * @param matrix matrice carrée, <b>détruite</b>
     * @return ses valeurs propres, dans un ordre quelconque ; vide si le calcul n'aboutit pas
     */
    static Optional<Complex[]> of(double[][] matrix) {
        for (double[] row : matrix) {
            for (double value : row) {
                if (!Double.isFinite(value)) {
                    return Optional.empty();
                }
            }
        }
        balance(matrix);
        reduceToHessenberg(matrix);
        int n = matrix.length;
        Complex[][] h = new Complex[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                h[i][j] = new Complex(matrix[i][j], 0.0);
            }
        }
        return triangularize(h);
    }

    /** Chaque échelle est une puissance de 2 : la mise à l'échelle n'ajoute aucun arrondi. */
    private static void balance(double[][] a) {
        int n = a.length;
        boolean changed = true;
        for (int pass = 0; changed && pass < MAX_BALANCING_PASSES; pass++) {
            changed = false;
            for (int i = 0; i < n; i++) {
                double column = 0.0;
                double row = 0.0;
                for (int j = 0; j < n; j++) {
                    if (j != i) {
                        column += Math.abs(a[j][i]);
                        row += Math.abs(a[i][j]);
                    }
                }
                if (column == 0.0 || row == 0.0) {
                    continue;
                }
                double scale = Math.scalb(1.0, Math.getExponent(Math.sqrt(row / column)));
                if (column * scale + row / scale < BALANCING_GAIN * (column + row)) {
                    changed = true;
                    for (int j = 0; j < n; j++) {
                        a[i][j] /= scale;
                        a[j][i] *= scale;
                    }
                }
            }
        }
    }

    /** Élimination de Gauss sous la sous-diagonale ; chaque opération sur les lignes est compensée sur les colonnes. */
    private static void reduceToHessenberg(double[][] a) {
        int n = a.length;
        for (int k = 0; k < n - 2; k++) {
            int pivot = k + 1;
            for (int i = k + 2; i < n; i++) {
                if (Math.abs(a[i][k]) > Math.abs(a[pivot][k])) {
                    pivot = i;
                }
            }
            if (a[pivot][k] == 0.0) {
                continue;
            }
            if (pivot != k + 1) {
                double[] row = a[pivot];
                a[pivot] = a[k + 1];
                a[k + 1] = row;
                for (double[] line : a) {
                    double value = line[pivot];
                    line[pivot] = line[k + 1];
                    line[k + 1] = value;
                }
            }
            for (int i = k + 2; i < n; i++) {
                double multiplier = a[i][k] / a[k + 1][k];
                if (multiplier == 0.0) {
                    continue;
                }
                a[i][k] = 0.0;
                for (int j = k + 1; j < n; j++) {
                    a[i][j] -= multiplier * a[k + 1][j];
                }
                for (double[] line : a) {
                    line[k + 1] += multiplier * line[i];
                }
            }
        }
    }

    private static Optional<Complex[]> triangularize(Complex[][] h) {
        int last = h.length - 1;
        int iterations = 0;
        while (last > 0) {
            int first = last;
            while (first > 0 && !negligible(h, first)) {
                first--;
            }
            if (first > 0) {
                h[first][first - 1] = Complex.ZERO;
            }
            if (first == last) {
                last--;
                iterations = 0;
                continue;
            }
            if (++iterations > MAX_ITERATIONS) {
                return Optional.empty();
            }
            Complex shift = iterations % STALL_PERIOD == 0
                    ? h[last][last].plus(new Complex(h[last][last - 1].magnitude(), 0.0)) : wilkinsonShift(h, last);
            rotate(h, first, last, shift);
        }
        Complex[] values = new Complex[h.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = h[i][i];
        }
        return Optional.of(values);
    }

    private static boolean negligible(Complex[][] h, int row) {
        double neighbours = h[row][row].magnitude() + h[row - 1][row - 1].magnitude();
        return h[row][row - 1].magnitude() <= EPSILON * neighbours;
    }

    /** @return la valeur propre du dernier bloc 2×2 la plus proche de son dernier terme */
    private static Complex wilkinsonShift(Complex[][] h, int last) {
        Complex corner = h[last][last];
        Complex half = h[last - 1][last - 1].minus(corner).times(0.5);
        Complex product = h[last - 1][last].times(h[last][last - 1]);
        Complex root = half.times(half).plus(product).squareRoot();
        Complex plus = half.plus(root);
        Complex minus = half.minus(root);
        Complex larger = plus.magnitude() >= minus.magnitude() ? plus : minus;
        // Les deux racines ont pour produit −product : la petite se déduit de la grande, sans perte de précision.
        return larger.magnitude() == 0.0 ? corner : corner.minus(product.dividedBy(larger));
    }

    /** Une itération QR sur le bloc {@code first..last}, par rotations de Givens. */
    private static void rotate(Complex[][] h, int first, int last, Complex shift) {
        for (int i = first; i <= last; i++) {
            h[i][i] = h[i][i].minus(shift);
        }
        double[] cosine = new double[last];
        Complex[] sine = new Complex[last];
        for (int k = first; k < last; k++) {
            Complex a = h[k][k];
            Complex b = h[k + 1][k];
            double norm = Math.hypot(a.magnitude(), b.magnitude());
            if (norm == 0.0) {
                cosine[k] = 1.0;
                sine[k] = Complex.ZERO;
                continue;
            }
            // Rotation unitaire [ c  s ; −s* c ] qui annule b, avec c réel.
            Complex unit = a.magnitude() == 0.0 ? Complex.ONE : a.times(1.0 / a.magnitude());
            cosine[k] = a.magnitude() / norm;
            sine[k] = unit.times(conjugate(b)).times(1.0 / norm);
            for (int j = k; j <= last; j++) {
                Complex top = h[k][j];
                Complex bottom = h[k + 1][j];
                h[k][j] = top.times(cosine[k]).plus(sine[k].times(bottom));
                h[k + 1][j] = bottom.times(cosine[k]).minus(conjugate(sine[k]).times(top));
            }
        }
        for (int k = first; k < last; k++) {
            for (int i = first; i <= Math.min(k + 1, last); i++) {
                Complex left = h[i][k];
                Complex right = h[i][k + 1];
                h[i][k] = left.times(cosine[k]).plus(conjugate(sine[k]).times(right));
                h[i][k + 1] = right.times(cosine[k]).minus(sine[k].times(left));
            }
        }
        for (int i = first; i <= last; i++) {
            h[i][i] = h[i][i].plus(shift);
        }
    }

    private static Complex conjugate(Complex z) {
        return new Complex(z.re(), -z.im());
    }
}
