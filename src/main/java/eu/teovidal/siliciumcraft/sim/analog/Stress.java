package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Ce qu'un composant subit à un instant, en valeurs positives. À comparer à ses {@link Ratings}.
 *
 * @param powerW   puissance dissipée en chaleur, en watts
 * @param currentA courant principal, en ampères (collecteur ou drain pour un transistor)
 * @param voltageV tension principale, en volts (V_CE, V_DS, tension inverse d'une diode)
 * @param controlV tension de commande, en volts (|V_GS|, ou V_EB en inverse) ; 0 sans commande
 */
public record Stress(double powerW, double currentA, double voltageV, double controlV) {

    /** Composant qu'on ne surveille pas : les sources sont des appareils protégés. */
    public static final Stress NONE = new Stress(0.0, 0.0, 0.0, 0.0);

    /** @return les plus grandes des deux valeurs, grandeur par grandeur */
    Stress max(Stress other) {
        return new Stress(Math.max(powerW, other.powerW), Math.max(currentA, other.currentA),
                Math.max(voltageV, other.voltageV), Math.max(controlV, other.controlV));
    }
}
