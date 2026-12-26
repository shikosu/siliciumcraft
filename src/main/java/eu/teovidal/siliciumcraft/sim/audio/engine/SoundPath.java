package eu.teovidal.siliciumcraft.sim.audio.engine;

/**
 * Entrée et sortie d'un module que le son traverse, filtre ou ampli commandé. Entre les deux, le module travaille sur
 * place à 96 kHz.
 *
 * <pre>
 *   48 kHz ─► bornes ─► ×2 ─► [ ×2 ─► distorsion ─► ÷2 ] ─► ...module... ─► arrondi aux rails ─► ÷2 ─► 48 kHz
 * </pre>
 *
 * <p>La distorsion a sa propre cadence de 192 kHz. À 96 kHz, le rang 6 d'un sinus de 15 kHz (90 kHz) reviendrait à
 * 6 kHz, en pleine bande audible. Un étage qui ne déforme pas s'en passe.
 */
final class SoundPath {

    /** Le son est intact jusque-là, en hertz ; de 24 à 28 kHz il se replie entre 20 et 24 kHz, où on n'entend rien. */
    private static final double AUDIBLE_HZ = 2.0e4;
    private static final int SOUND_CELLS = 6;
    /** L'étage de distorsion laisse passer toute la bande du son à 48 kHz, et rejette 90 dB. */
    private static final double SHAPER_EDGE_HZ = ModuleVoice.RATE_HZ / 2.0;
    private static final int SHAPER_CELLS = 3;
    private static final int SHAPER_RATE_HZ = 2 * CellTable.CELL_RATE_HZ;

    /** Absente d'un chemin qui ne fait que suivre un autre, voir {@link #follower}. */
    private final Waveshaper shaper;
    /** Vrai si le signal passe par 192 kHz. */
    private final boolean oversampled;
    private final double[] clean = new double[ModuleVoice.MAX_BLOCK];
    private final double[] signal = new double[2 * ModuleVoice.MAX_BLOCK];
    private final double[] shaped = new double[4 * ModuleVoice.MAX_BLOCK];
    private final HalfBand up = new HalfBand(SOUND_CELLS, AUDIBLE_HZ, CellTable.CELL_RATE_HZ, ModuleVoice.MAX_BLOCK);
    private final HalfBand down = new HalfBand(SOUND_CELLS, AUDIBLE_HZ, CellTable.CELL_RATE_HZ, ModuleVoice.MAX_BLOCK);
    private final HalfBand shaperUp = new HalfBand(SHAPER_CELLS, SHAPER_EDGE_HZ, SHAPER_RATE_HZ, signal.length);
    private final HalfBand shaperDown = new HalfBand(SHAPER_CELLS, SHAPER_EDGE_HZ, SHAPER_RATE_HZ, signal.length);

    SoundPath(Waveshaper shaper) {
        this(shaper, !shaper.isLinear());
    }

    private SoundPath(Waveshaper shaper, boolean oversampled) {
        this.shaper = shaper;
        this.oversampled = oversampled;
    }

    /**
     * @return un chemin qui ne déforme pas mais retarde exactement comme celui-ci : pour monter une commande à 96 kHz
     *         par {@link #enter}, sans images et à l'heure du son
     */
    SoundPath follower() {
        return new SoundPath(null, oversampled);
    }

    /**
     * Lit le son et le déforme.
     *
     * @param audio {@code count} échantillons à 48 kHz, en volts, jamais modifiés
     * @return {@code 2·count} échantillons à 96 kHz, à traiter sur place avant {@link #leave}
     */
    double[] enter(double[] audio, int count) {
        for (int i = 0; i < count; i++) {
            clean[i] = SampleGuard.jack(audio[i]);
        }
        up.up(clean, signal, count);
        if (oversampled) {
            shaperUp.up(signal, shaped, 2 * count);
            shape(shaped, 4 * count);
            shaperDown.down(shaped, signal, 2 * count);
        } else {
            shape(signal, 2 * count);
        }
        return signal;
    }

    private void shape(double[] volts, int count) {
        if (shaper != null) {
            shaper.process(volts, count);
        }
    }

    /** Rend le son à 48 kHz, entre les rails. */
    void leave(double[] output, int count) {
        SampleGuard.softLimit(signal, 2 * count);
        down.down(signal, output, count);
        for (int i = 0; i < count; i++) {
            output[i] = SampleGuard.clampToRails(output[i]); // le filtre peut dépasser d'un rien
        }
    }

    /** @return le retard de l'entrée à la sortie dans le grave, sans compter le filtre du module, en secondes */
    double delayS() {
        double shaperS = oversampled ? shaperUp.roundTripSamples() / SHAPER_RATE_HZ : 0.0;
        return up.roundTripSamples() / CellTable.CELL_RATE_HZ + shaperS;
    }
}
