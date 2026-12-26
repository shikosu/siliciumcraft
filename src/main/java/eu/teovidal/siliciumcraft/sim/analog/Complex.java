package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Nombre complexe {@code re + j·im}. En petits signaux, il porte à la fois l'amplitude et la phase d'une tension,
 * d'un courant ou d'une admittance.
 */
public record Complex(double re, double im) {

    public static final Complex ZERO = new Complex(0.0, 0.0);
    public static final Complex ONE = new Complex(1.0, 0.0);

    /** @return e^(re + j·im) */
    public static Complex exp(double re, double im) {
        double magnitude = Math.exp(re);
        return new Complex(magnitude * Math.cos(im), magnitude * Math.sin(im));
    }

    public Complex plus(Complex other) {
        return new Complex(re + other.re, im + other.im);
    }

    public Complex minus(Complex other) {
        return new Complex(re - other.re, im - other.im);
    }

    public Complex times(Complex other) {
        return new Complex(re * other.re - im * other.im, re * other.im + im * other.re);
    }

    public Complex times(double factor) {
        return new Complex(re * factor, im * factor);
    }

    /**
     * Quotient, calculé par la méthode de Smith : le plus grand des deux termes du diviseur sert d'échelle, donc aucun
     * carré ne déborde.
     */
    public Complex dividedBy(Complex other) {
        if (Math.abs(other.re) >= Math.abs(other.im)) {
            double ratio = other.im / other.re;
            double scale = other.re + other.im * ratio;
            return new Complex((re + im * ratio) / scale, (im - re * ratio) / scale);
        }
        double ratio = other.re / other.im;
        double scale = other.re * ratio + other.im;
        return new Complex((re * ratio + im) / scale, (im * ratio - re) / scale);
    }

    public Complex conjugate() {
        return new Complex(re, -im);
    }

    /** @return 1 / z */
    public Complex inverse() {
        return ONE.dividedBy(this);
    }

    /** @return le module */
    public double magnitude() {
        return Math.hypot(re, im);
    }

    /** @return l'argument, en radians, de −π à +π */
    public double angle() {
        return Math.atan2(im, re);
    }

    /** @return la racine carrée de partie réelle positive ou nulle */
    Complex squareRoot() {
        double magnitude = magnitude();
        if (magnitude == 0.0) {
            return ZERO;
        }
        // Le terme calculé par une somme est exact ; l'autre s'en déduit, au lieu d'une différence qui perdrait tout.
        double large = Math.sqrt((magnitude + Math.abs(re)) / 2.0);
        double small = Math.abs(im) / (2.0 * large);
        double real = re >= 0.0 ? large : small;
        double imaginary = re >= 0.0 ? small : large;
        return new Complex(real, Math.copySign(imaginary, im));
    }
}
