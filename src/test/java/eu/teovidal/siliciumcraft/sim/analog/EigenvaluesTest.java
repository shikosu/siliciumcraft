package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Valeurs propres de matrices dont on les connaît à l'avance, et nombres complexes. */
class EigenvaluesTest {

    /** Vérifie que chaque valeur attendue est trouvée une fois, à une tolérance absolue. */
    private static void assertSpectrum(Complex[] expected, double[][] matrix, double tolerance) {
        List<Complex> found = new ArrayList<>(List.of(Eigenvalues.of(matrix).orElseThrow()));
        assertEquals(expected.length, found.size());
        for (Complex value : expected) {
            Complex nearest = found.stream()
                    .min((a, b) -> Double.compare(a.minus(value).magnitude(), b.minus(value).magnitude()))
                    .orElseThrow();
            assertEquals(0.0, nearest.minus(value).magnitude(), tolerance, value + " attendu, " + found);
            found.remove(nearest);
        }
    }

    private static Complex real(double value) {
        return new Complex(value, 0.0);
    }

    @Test
    @DisplayName("Petites matrices : diagonale, rotation, compagnon, nulle")
    void knownSmallMatrices() {
        assertSpectrum(new Complex[] {real(3.0)}, new double[][] {{3.0}}, 0.0);
        assertSpectrum(new Complex[] {real(1.0), real(4.0), real(6.0)},
                new double[][] {{1.0, 2.0, 3.0}, {0.0, 4.0, 5.0}, {0.0, 0.0, 6.0}}, 1.0e-14);
        assertSpectrum(new Complex[] {new Complex(0.0, 1.0), new Complex(0.0, -1.0)},
                new double[][] {{0.0, -1.0}, {1.0, 0.0}}, 1.0e-15);
        // Compagnon de x³ − 6x² + 11x − 6 = (x − 1)(x − 2)(x − 3).
        assertSpectrum(new Complex[] {real(1.0), real(2.0), real(3.0)},
                new double[][] {{6.0, -11.0, 6.0}, {1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}}, 1.0e-12);
        assertSpectrum(new Complex[] {real(0.0), real(0.0)}, new double[2][2], 0.0);
        // Permutation circulaire : les racines quatrièmes de 1, toutes de même module.
        assertSpectrum(new Complex[] {real(1.0), real(-1.0), new Complex(0.0, 1.0), new Complex(0.0, -1.0)},
                new double[][] {{0, 0, 0, 1}, {1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 1, 0}}, 1.0e-14);
    }

    @Test
    @DisplayName("Matrices de 30 lignes mélangées au hasard, échelles de 1e-6 à 1e6")
    void shuffledMatrices() {
        Random random = new Random(42);
        for (int trial = 0; trial < 50; trial++) {
            int n = 30;
            double[][] a = new double[n][n];
            Complex[] expected = new Complex[n];
            for (int i = 0; i < n; i += 2) { // blocs 2×2 [ σ −ω ; ω σ ], de valeurs propres σ ± jω
                double sigma = random.nextGaussian();
                double omega = random.nextGaussian();
                a[i][i] = sigma;
                a[i + 1][i + 1] = sigma;
                a[i][i + 1] = -omega;
                a[i + 1][i] = omega;
                expected[i] = new Complex(sigma, omega);
                expected[i + 1] = new Complex(sigma, -omega);
            }
            // Changements de base élémentaires : ligne i += k·ligne j, puis colonne j −= k·colonne i.
            for (int step = 0; step < 60; step++) {
                int i = random.nextInt(n);
                int j = random.nextInt(n);
                double k = random.nextDouble() - 0.5;
                if (i == j) {
                    continue;
                }
                for (int c = 0; c < n; c++) {
                    a[i][c] += k * a[j][c];
                }
                for (int r = 0; r < n; r++) {
                    a[r][j] -= k * a[r][i];
                }
            }
            // Unités mélangées, comme des volts et des ampères.
            for (int i = 0; i < n; i++) {
                double scale = Math.pow(10.0, random.nextInt(13) - 6);
                for (int j = 0; j < n; j++) {
                    a[i][j] *= scale;
                    a[j][i] /= scale;
                }
            }
            assertSpectrum(expected, a, 1.0e-8);
        }
    }

    @Test
    @DisplayName("Matrice avec un NaN : pas de réponse, et pas de boucle sans fin")
    void rejectsNonFinite() {
        assertTrue(Eigenvalues.of(new double[][] {{Double.NaN, 1.0}, {1.0, 0.0}}).isEmpty());
        assertTrue(Eigenvalues.of(new double[][] {{Double.POSITIVE_INFINITY}}).isEmpty());
    }

    @Test
    @DisplayName("Complexes : quotient sans débordement, racine carrée")
    void complexArithmetic() {
        Complex z = new Complex(3.0, -4.0);
        assertEquals(5.0, z.magnitude());
        Complex quotient = z.dividedBy(new Complex(1.0, 2.0)); // (3 − 4j)(1 − 2j)/5 = −1 − 2j
        assertEquals(-1.0, quotient.re(), 1.0e-15);
        assertEquals(-2.0, quotient.im(), 1.0e-15);
        Complex huge = new Complex(1.0e200, 1.0e200);
        assertEquals(1.0, huge.dividedBy(huge).re(), 1.0e-15);
        assertEquals(1.0e-200, new Complex(0.0, 1.0e200).inverse().magnitude(), 1.0e-215);
        for (Complex square : List.of(z, new Complex(-4.0, 0.0), new Complex(-4.0, -1.0e-9), Complex.ONE,
                Complex.ZERO)) {
            Complex root = square.squareRoot();
            assertTrue(root.re() >= 0.0);
            assertEquals(0.0, root.times(root).minus(square).magnitude(), 1.0e-15 * (1.0 + square.magnitude()));
        }
    }
}
