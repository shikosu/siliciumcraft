package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Jonction PN : la caractéristique exponentielle commune à la diode et au
 * transistor bipolaire, avec ses deux précautions numériques.
 *
 * <pre>
 *   I(V) = I_S · (exp(V / nV_T) − 1) + G_min · V
 * </pre>
 *
 * @param saturationCurrentA courant de saturation I_S, en ampères
 * @param slopeV             n·V_T en volts : hausse de tension qui multiplie le courant par e
 */
record Junction(double saturationCurrentA, double slopeV) {

    /** Tension thermique V_T = k·T/q à 300 K, en volts (docs/04 §5). */
    static final double THERMAL_VOLTAGE_V = 25.85e-3;

    /**
     * Conductance de fuite en parallèle de chaque jonction, en siemens (décision D16).
     * Sans elle, un nœud situé entre deux jonctions bloquées ne serait relié à rien et
     * la matrice deviendrait singulière. SPICE fait de même, avec 1e-12 S.
     */
    static final double GMIN_S = 1.0e-9;

    /**
     * Hausse de tension acceptée sans limitation, en multiples de n·V_T (sans
     * unité). Au-delà, la tangente est trop loin de l'exponentielle pour être fiable.
     */
    private static final double MAX_FREE_RISE = 2.0;

    /** @return le courant I(V), en ampères */
    double currentA(double voltageV) {
        // expm1(x) = exp(x) − 1, calculé sans perte de précision quand x est proche de 0.
        return saturationCurrentA * Math.expm1(voltageV / slopeV) + GMIN_S * voltageV;
    }

    /** @return la pente dI/dV au point V, en siemens */
    double conductanceS(double voltageV) {
        return saturationCurrentA / slopeV * Math.exp(voltageV / slopeV) + GMIN_S;
    }

    /**
     * Limitation de jonction. Une tangente presque plate (jonction bloquée) peut
     * annoncer plusieurs volts aux bornes ; exp(5 V / 45 mV) vaut alors ~1e48. On
     * avance donc seulement jusqu'à la tension où la <b>vraie</b> exponentielle
     * fournit le courant prévu par la tangente :
     * <pre>
     *   exp(δ / nV_T) = 1 + Δ / nV_T    ⇒    δ = nV_T · ln(1 + Δ / nV_T)
     * </pre>
     * avec Δ la hausse demandée et δ la hausse accordée. Une baisse n'est jamais
     * limitée : l'exponentielle y décroît, elle ne peut pas diverger.
     *
     * @param fromV   tension de la tangente actuelle, en volts
     * @param targetV tension demandée par la solution, en volts
     * @return tension à utiliser pour la prochaine tangente, en volts
     */
    double limitRiseV(double fromV, double targetV) {
        // En inverse, on mesure la hausse depuis 0 V : l'exponentielle est négligeable en dessous.
        double startV = Math.max(fromV, 0.0);
        double riseV = targetV - startV;
        if (riseV <= MAX_FREE_RISE * slopeV) {
            return targetV;
        }
        return startV + slopeV * Math.log1p(riseV / slopeV); // log1p(x) = ln(1 + x)
    }
}
