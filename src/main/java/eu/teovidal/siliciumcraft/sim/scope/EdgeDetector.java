package eu.teovidal.siliciumcraft.sim.scope;

import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings.Edge;

/**
 * Repère les fronts d'un signal lu point par point, avec une hystérésis contre le bruit : après un
 * front, le signal doit repasser de {@code hysteresis} de l'autre côté du niveau avant qu'un nouveau
 * front compte.
 */
final class EdgeDetector {

    /** +1 pour un front montant, −1 pour un front descendant : on ne cherche alors que des montées. */
    private final double sign;
    private final double level;
    private final double hysteresis;
    private boolean armed;
    private double previousTimeS;
    private double previousValue;

    EdgeDetector(double level, double hysteresis, Edge edge) {
        this.sign = edge == Edge.RISING ? 1.0 : -1.0;
        this.level = sign * level;
        this.hysteresis = hysteresis;
    }

    /** @return l'instant du front, interpolé entre ce point et le précédent ; {@code NaN} s'il n'y en a pas */
    double feed(double timeS, double value) {
        double v = sign * value;
        double edgeS = Double.NaN;
        if (Double.isNaN(v)) {
            armed = false;
        } else if (v < level - hysteresis) {
            armed = true;
        } else if (armed && v >= level) {
            armed = false;
            // Armé, et aucun front depuis : le point précédent était sous le niveau.
            edgeS = previousTimeS + (timeS - previousTimeS) * (level - previousValue) / (v - previousValue);
        }
        previousTimeS = timeS;
        previousValue = v;
        return edgeS;
    }
}
