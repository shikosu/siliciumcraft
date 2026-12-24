package eu.teovidal.siliciumcraft.client.rack;

/**
 * Note de la gamme tempérée désignée par une tension de hauteur : 0 V est le do du milieu, 1/12 V un demi-ton.
 *
 * @param degree demi-tons au-dessus du do de son octave, de 0 à 11
 * @param octave octave comptée depuis celle du do du milieu
 * @param cents  écart à cette note, en centièmes de demi-ton, de −50 à 50
 */
public record Note(int degree, int octave, int cents) {

    private static final int CENTS_PER_SEMITONE = 100;

    public static Note of(double volts) {
        long cents = Math.round(volts * Knobs.SEMITONES_PER_V * CENTS_PER_SEMITONE);
        int semitones = (int) Math.floorDiv(cents + CENTS_PER_SEMITONE / 2, (long) CENTS_PER_SEMITONE);
        return new Note(Math.floorMod(semitones, Knobs.SEMITONES_PER_V),
                Math.floorDiv(semitones, Knobs.SEMITONES_PER_V),
                (int) (cents - (long) semitones * CENTS_PER_SEMITONE));
    }
}
