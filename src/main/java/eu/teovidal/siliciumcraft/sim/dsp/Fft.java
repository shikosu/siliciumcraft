package eu.teovidal.siliciumcraft.sim.dsp;

/**
 * Transformée de Fourier rapide, en base 2 : les tables d'onde du moteur audio (sens inverse) et le
 * spectre de l'oscilloscope (sens direct).
 */
public final class Fft {

    private Fft() {
    }

    /** Remplace x_n par X_k = Σ x_n·e^(−j2πkn/N). N est une puissance de 2. */
    public static void forward(double[] real, double[] imaginary) {
        transform(real, imaginary, -1.0);
    }

    /** Remplace X_k par x_n = Σ X_k·e^(+j2πkn/N), sans division par N. N est une puissance de 2. */
    public static void inverse(double[] real, double[] imaginary) {
        transform(real, imaginary, 1.0);
    }

    private static void transform(double[] real, double[] imaginary, double sign) {
        int n = real.length;
        if (Integer.bitCount(n) != 1 || imaginary.length != n) {
            throw new IllegalArgumentException("Deux tableaux de la même puissance de 2 sont requis : "
                    + n + " et " + imaginary.length);
        }
        for (int i = 1, j = 0; i < n; i++) { // permutation par inversion des bits
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) {
                j ^= bit;
            }
            j |= bit;
            if (i < j) {
                double re = real[i];
                double im = imaginary[i];
                real[i] = real[j];
                imaginary[i] = imaginary[j];
                real[j] = re;
                imaginary[j] = im;
            }
        }
        for (int size = 2; size <= n; size <<= 1) {
            int half = size / 2;
            for (int k = 0; k < half; k++) {
                double angle = sign * 2.0 * Math.PI * k / size;
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                for (int top = k; top < n; top += size) {
                    int bottom = top + half;
                    double re = real[bottom] * cos - imaginary[bottom] * sin;
                    double im = real[bottom] * sin + imaginary[bottom] * cos;
                    real[bottom] = real[top] - re;
                    imaginary[bottom] = imaginary[top] - im;
                    real[top] += re;
                    imaginary[top] += im;
                }
            }
        }
    }
}
