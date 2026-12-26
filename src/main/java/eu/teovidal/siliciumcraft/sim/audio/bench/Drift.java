package eu.teovidal.siliciumcraft.sim.audio.bench;

/**
 * Dérive de la moyenne d'un signal périodique, le temps qu'un condensateur de liaison se charge. On la retire de la
 * courbe avant d'y lire la période, l'amplitude et la forme : un passage à mi-hauteur se décale sinon avec elle.
 *
 * <pre>
 *   moyenne(t) = moyenne finale + V·e^(−(t − T)/τ)          V : écart qui reste à l'instant T
 * </pre>
 *
 * @param atS       instant T, en secondes : la fin de la courbe
 * @param slopeVPerS pente à cet instant, en volts par seconde
 * @param tauS      constante de temps τ, en secondes ; infinie si on ne voit pas encore la dérive ralentir
 */
record Drift(double atS, double slopeVPerS, double tauS) {

    static final Drift NONE = new Drift(0.0, 0.0, Double.POSITIVE_INFINITY);

    /** Au-delà de cette part gardée d'une durée à la suivante, la courbure est trop faible pour donner τ. */
    private static final double STRAIGHT = 0.9;

    /**
     * Dérive qui passe par trois moyennes, prises sur trois durées égales et voisines.
     *
     * @param spanS chacune de ces durées, en secondes
     * @param endS  fin de la troisième
     */
    static Drift through(double firstV, double secondV, double thirdV, double spanS, double endS) {
        double lateV = thirdV - secondV;
        double kept = lateV / (secondV - firstV); // e^(−durée/τ)
        if (!(kept > 0.0 && kept < STRAIGHT)) {
            return new Drift(endS, (thirdV - firstV) / (2.0 * spanS), Double.POSITIVE_INFINITY);
        }
        double tauS = -spanS / Math.log(kept);
        // Moyenne de V·e^(−(t − T)/τ) sur la dernière durée : V·(τ/durée)·(1/kept − 1) ; sur la précédente, 1/kept fois plus.
        double restV = lateV / ((tauS / spanS) * (1.0 / kept - 1.0) * (1.0 - 1.0 / kept));
        return new Drift(endS, -restV / tauS, tauS);
    }

    boolean isStraight() {
        return Double.isInfinite(tauS);
    }

    /** @return ce qu'il faut retirer de la courbe à cet instant, en volts */
    double volts(double timeS) {
        return isStraight() ? slopeVPerS * (timeS - atS) : -slopeVPerS * tauS * Math.exp((atS - timeS) / tauS);
    }

    /** @return la courbe sans cette dérive, à partir d'un instant */
    Curve removeFrom(Curve curve, double fromS) {
        Curve flat = new Curve();
        for (int i = Math.max(0, curve.indexAt(fromS) - 1); i < curve.size(); i++) {
            flat.add(curve.timeS(i), curve.value(i) - volts(curve.timeS(i)));
        }
        return flat;
    }
}
