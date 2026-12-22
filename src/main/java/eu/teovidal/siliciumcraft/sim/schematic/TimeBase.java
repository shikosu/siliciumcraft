package eu.teovidal.siliciumcraft.sim.schematic;

/**
 * Base de temps de l'oscilloscope : une position du bouton « s/div », dans la suite 1-2-5.
 *
 * @param index position, de 0 (1 ns/div) à {@link #LAST} (1 s/div)
 */
public record TimeBase(int index) {

    /** Divisions visibles en largeur. */
    public static final int DIVISIONS = 10;
    /** Pas de simulation par division : fixe la finesse de la trace. */
    public static final int STEPS_PER_DIVISION = 200;
    /** Échantillons gardés par voie : tout l'écran. */
    public static final int SAMPLES = DIVISIONS * STEPS_PER_DIVISION;

    /** Dernière position : 1 s/div. */
    public static final int LAST = 27;
    /** 1 ms/div. */
    public static final TimeBase DEFAULT = new TimeBase(18);

    private static final int[] SERIES = {1, 2, 5};
    private static final int FIRST_DECADE = -9; // 1 ns

    public TimeBase {
        if (index < 0 || index > LAST) {
            throw new IllegalArgumentException("Base de temps invalide (0 à " + LAST + ") : " + index);
        }
    }

    /** @return la durée d'une division, en secondes */
    public double divisionS() {
        return SERIES[index % SERIES.length] * Math.pow(10, FIRST_DECADE + index / SERIES.length);
    }

    /** @return le pas de temps de la simulation, en secondes */
    public double timeStepS() {
        return divisionS() / STEPS_PER_DIVISION;
    }

    public TimeBase slower() {
        return index == LAST ? this : new TimeBase(index + 1);
    }

    public TimeBase faster() {
        return index == 0 ? this : new TimeBase(index - 1);
    }
}
