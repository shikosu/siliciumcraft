package eu.teovidal.siliciumcraft.client.rack;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Correspondance entre les gestes et les valeurs des boutons ronds. */
public final class Knobs {

    /** Demi-tons par volt : 1 V par octave. */
    public static final int SEMITONES_PER_V = 12;
    /** Glissement qui parcourt toute la course, en pixels d'interface. */
    public static final double DRAG_RANGE_PIXELS = 100.0;
    /** Un réglage fin va dix fois moins vite. */
    public static final double FINE = 0.1;
    /** Crans de molette sur toute la course, hors hauteur (un cran y vaut un demi-ton). */
    private static final int WHEEL_NOTCHES = 50;

    /**
     * @param initial valeur de départ, rendue par un double-clic
     */
    public record Range(double min, double max, double initial) {

        public double clamp(double value) {
            return Math.clamp(value, min, max);
        }

        /** @return la place d'une valeur dans la course, de 0 à 1 */
        public double share(double value) {
            return (clamp(value) - min) / (max - min);
        }
    }

    private Knobs() {
    }

    public static Range range(RackState state, Control knob) {
        return switch (knob) {
            case Control.Level level -> new Range(RackState.lowestV(level.signal()), RackSettings.MAX_LEVEL_V, 0.0);
            case Control.Pot pot -> new Range(0.0, 1.0,
                    state.modules().get(pot.slot()).orElseThrow().drawnPosition(pot.index()));
            case Control.Volume volume -> new Range(0.0, 1.0, RackSettings.EMPTY.volume());
            default -> throw new IllegalArgumentException("Pas un bouton : " + knob);
        };
    }

    public static double value(RackState state, Control knob) {
        return switch (knob) {
            case Control.Level level -> state.settings().levelV(level.slot(), level.signal());
            case Control.Pot pot -> state.positions(pot.slot()).get(pot.index());
            case Control.Volume volume -> state.settings().volume();
            default -> throw new IllegalArgumentException("Pas un bouton : " + knob);
        };
    }

    public static RackEdit edit(Control knob, double value) {
        return switch (knob) {
            case Control.Level level -> new RackEdit.SetLevel(level.slot(), level.signal(), value);
            case Control.Pot pot -> new RackEdit.TurnPot(pot.slot(), pot.index(), value);
            case Control.Volume volume -> new RackEdit.SetVolume(value);
            default -> throw new IllegalArgumentException("Pas un bouton : " + knob);
        };
    }

    private static boolean isPitch(Control knob) {
        return knob instanceof Control.Level level && level.signal() == JackSignal.PITCH;
    }

    /** @return la valeur à appliquer : une hauteur s'aimante au demi-ton, sauf en réglage fin */
    public static double snapped(Control knob, double value, boolean fine) {
        return isPitch(knob) && !fine ? (double) Math.round(value * SEMITONES_PER_V) / SEMITONES_PER_V : value;
    }

    /**
     * @param notches crans de molette ou appuis sur une flèche, positifs vers le haut
     * @return la valeur après ces crans
     */
    public static double stepped(Range range, Control knob, double value, double notches, boolean fine) {
        double step = isPitch(knob) ? 1.0 / SEMITONES_PER_V : (range.max() - range.min()) / WHEEL_NOTCHES;
        double moved = value + notches * step * (fine ? FINE : 1.0);
        return range.clamp(snapped(knob, moved, fine));
    }

    /** Glissement d'un bouton : la valeur non aimantée est gardée, pour que de petits pas s'additionnent. */
    public static final class Drag {

        private final Control knob;
        private final Range range;
        private double raw;
        private double value;

        public Drag(Control knob, Range range, double value) {
            this.knob = knob;
            this.range = range;
            this.raw = value;
            this.value = value;
        }

        public Control knob() {
            return knob;
        }

        /**
         * @param up pixels parcourus vers le haut depuis le dernier appel
         * @return vrai si la valeur a changé
         */
        public boolean move(double up, boolean fine) {
            if (up == 0.0) {
                return false;
            }
            raw = range.clamp(raw + up / DRAG_RANGE_PIXELS * (range.max() - range.min()) * (fine ? FINE : 1.0));
            double next = range.clamp(snapped(knob, raw, fine));
            boolean changed = next != value;
            value = next;
            return changed;
        }

        public double value() {
            return value;
        }
    }
}
