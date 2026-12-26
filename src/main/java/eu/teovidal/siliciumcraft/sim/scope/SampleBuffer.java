package eu.teovidal.siliciumcraft.sim.scope;

/**
 * Mémoire de l'oscilloscope : un tableau circulaire de points datés, une valeur par voie. Les dates
 * sont croissantes mais pas régulières, car le solveur choisit son pas. N'est utilisée que par un fil.
 */
public final class SampleBuffer {

    private final double[] times;
    private final double[][] values;
    private long count;

    public SampleBuffer(int channels, int capacity) {
        this.times = new double[capacity];
        this.values = new double[channels][capacity];
    }

    /**
     * @param timeS date du point, après celle du précédent
     * @param point valeur de chaque voie
     */
    public void add(double timeS, double[] point) {
        int slot = (int) (count % times.length);
        times[slot] = timeS;
        for (int channel = 0; channel < values.length; channel++) {
            values[channel][slot] = point[channel];
        }
        count++;
    }

    public int channels() {
        return values.length;
    }

    /** @return le nombre de points gardés */
    public int size() {
        return (int) Math.min(count, times.length);
    }

    /** @return la date du point de rang {@code index}, 0 étant le plus ancien */
    public double timeS(int index) {
        return times[slot(index)];
    }

    public double value(int channel, int index) {
        return values[channel][slot(index)];
    }

    /** @return la date du dernier point ; 0 sans aucun point */
    public double newestS() {
        return count == 0 ? 0.0 : timeS(size() - 1);
    }

    /** @return le rang du premier point daté de {@code timeS} ou après ; {@link #size} s'il n'y en a pas */
    public int indexAt(double timeS) {
        int low = 0;
        int high = size();
        while (low < high) {
            int middle = (low + high) / 2;
            if (timeS(middle) < timeS) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private int slot(int index) {
        return (int) ((count - size() + index) % times.length);
    }
}
