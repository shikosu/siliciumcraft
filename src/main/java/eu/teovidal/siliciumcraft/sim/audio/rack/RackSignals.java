package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.board.BusWord;

/**
 * Ce qui entre dans le rack depuis le monde, à un instant.
 *
 * @param bus réunion de ce qui touche ses broches
 * @param key dernière touche du bloc clavier relié
 */
public record RackSignals(BusWord bus, Key key) {

    public static final RackSignals NONE = new RackSignals(BusWord.NONE, Key.INITIAL);

    /**
     * @param semitone hauteur en demi-tons, 0 au do du milieu ; elle reste quand on lâche : la fin de la note est juste
     * @param open     vrai tant qu'une touche est enfoncée
     */
    public record Key(int semitone, boolean open) {

        /** La plus haute et la plus basse note : ±5 V. */
        public static final int MAX_SEMITONE = 60;
        private static final double SEMITONES_PER_V = 12.0;

        public static final Key INITIAL = new Key(0, false);

        public Key {
            if (Math.abs(semitone) > MAX_SEMITONE || semitone == Integer.MIN_VALUE) {
                throw new IllegalArgumentException("Note hors du clavier : " + semitone);
            }
        }

        public double pitchV() {
            return semitone / SEMITONES_PER_V;
        }
    }

    public RackSignals with(BusWord newBus) {
        return new RackSignals(newBus, key);
    }

    public RackSignals with(Key newKey) {
        return new RackSignals(bus, newKey);
    }

    /** @return vrai si un cordon part d'une porte du panneau dont le conducteur est à 1 */
    public boolean opensPatchedGate(RackSettings settings) {
        int highs = highs(bus);
        return settings.cables().stream().map(cable -> RackSource.of(cable.from())).flatMap(Optional::stream)
                .anyMatch(source -> switch (source) {
                    case GATE_A -> (highs >>> settings.taps().gates().get(0) & 1) != 0;
                    case GATE_B -> (highs >>> settings.taps().gates().get(1) & 1) != 0;
                    case KEYBOARD_PITCH, KEYBOARD_GATE -> false;
                });
    }

    /** @return les conducteurs à 1 pour de bon ; un conducteur à X, à Z ou en conflit vaut 0 */
    static int highs(BusWord bus) {
        return bus.high() & ~bus.low() & ~bus.unknown();
    }
}
