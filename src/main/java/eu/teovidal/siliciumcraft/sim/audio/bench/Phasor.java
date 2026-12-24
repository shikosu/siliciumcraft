package eu.teovidal.siliciumcraft.sim.audio.bench;

/** Nombre complexe {@code re + j·im}. */
record Phasor(double re, double im) {

    double magnitude() {
        return Math.hypot(re, im);
    }

    /** @return l'argument, en radians */
    double angle() {
        return Math.atan2(im, re);
    }
}
