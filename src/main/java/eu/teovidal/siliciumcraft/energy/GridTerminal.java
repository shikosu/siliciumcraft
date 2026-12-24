package eu.teovidal.siliciumcraft.energy;

/**
 * Ce qu'un appareil présente au réseau à un instant donné, entre sa prise et la masse
 * (modèles de {@code docs/03-ENERGIE.md}).
 *
 * <p>Interface scellée : le {@code switch} de {@link GridNetwork} traite forcément tous
 * les cas, le compilateur le vérifie.
 */
public sealed interface GridTerminal {

    /** Appareil débranché ou à l'arrêt : aucun courant. */
    GridTerminal OPEN = new Open();

    /**
     * Source de Thévenin.
     *
     * @param emfV        force électromotrice E en volts
     * @param internalOhm résistance interne en ohms
     */
    record Source(double emfV, double internalOhm) implements GridTerminal {
    }

    /**
     * Charge résistive.
     *
     * @param ohms résistance équivalente en ohms
     */
    record Load(double ohms) implements GridTerminal {

        /** @return charge définie par sa plaque signalétique : R_eq = U_nom² / P_nom */
        public static Load fromRating(double nominalV, double nominalW) {
            return new Load(nominalV * nominalV / nominalW);
        }
    }

    /** Circuit ouvert ; utiliser l'instance unique {@link #OPEN}. */
    record Open() implements GridTerminal {
    }
}
