package eu.teovidal.siliciumcraft.sim.audio.bench;

/** Nombre complexe {@code re + j·im}. */
record Phasor(double re, double im) {

    /** @return e^(re + j·im) */
    static Phasor exp(double re, double im) {
        double magnitude = Math.exp(re);
        return new Phasor(magnitude * Math.cos(im), magnitude * Math.sin(im));
    }

    Phasor plus(Phasor other) {
        return new Phasor(re + other.re, im + other.im);
    }

    Phasor times(Phasor other) {
        return new Phasor(re * other.re - im * other.im, re * other.im + im * other.re);
    }

    Phasor times(double factor) {
        return new Phasor(re * factor, im * factor);
    }

    Phasor dividedBy(Phasor other) {
        return times(other.conjugate()).times(1.0 / (other.re * other.re + other.im * other.im));
    }

    Phasor conjugate() {
        return new Phasor(re, -im);
    }

    double magnitude() {
        return Math.hypot(re, im);
    }

    /** @return l'argument, en radians */
    double angle() {
        return Math.atan2(im, re);
    }
}
