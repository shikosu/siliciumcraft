package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Tout ce qu'un joueur règle sur la façade d'un rack : c'est ce qui est enregistré et diffusé. Ces données ne disent
 * rien des modules posés ; seul {@link RackState} sait si un cordon ou un bouton existe vraiment.
 *
 * @param cables     cordons, un par entrée au plus
 * @param levels     tension des entrées sans cordon ; celles qui manquent sont à 0 V
 * @param pots       potentiomètres de circuit tournés ; ceux qui manquent sont à leur position dessinée
 * @param taps       conducteurs du bus lus par les convertisseurs et par les portes du panneau
 * @param outputSlot emplacement branché à la prise de sortie, ou {@link #NO_OUTPUT}
 * @param volume     volume de sortie, de 0 à 1
 */
public record RackSettings(List<Cable> cables, List<Level> levels, List<Pot> pots, BusTaps taps,
        int outputSlot, double volume) {

    /** Emplacements d'un rack. */
    public static final int SLOTS = 8;
    /** Un module a trois entrées au plus : la porte, l'accent et la hauteur d'une percussion. */
    public static final int MAX_INPUTS = 3 * SLOTS;
    public static final int MAX_POTS = RackModule.MAX_POTS * SLOTS;
    public static final int NO_OUTPUT = -1;

    /** Plus grande tension réglable à la main, en volts. */
    public static final double MAX_LEVEL_V = 5.0;
    private static final double DEFAULT_VOLUME = 0.5;

    public static final RackSettings EMPTY =
            new RackSettings(List.of(), List.of(), List.of(), BusTaps.INITIAL, NO_OUTPUT, DEFAULT_VOLUME);

    /**
     * @param from  départ : un emplacement, dont on prend la sortie, ou une prise du panneau ({@link RackSource#origin})
     * @param to    emplacement qui reçoit ; ce peut être le même
     * @param input entrée de {@code to}
     */
    public record Cable(int from, int to, JackSignal input) {

        public Cable {
            if (from < 0 || from >= RackSource.ORIGINS) {
                throw new IllegalArgumentException("Il n'y a pas de départ de cordon " + from);
            }
            requireSlot(to);
        }
    }

    /** @param volts tension réglée à la main sur une entrée sans cordon */
    public record Level(int slot, JackSignal input, double volts) {

        public Level {
            requireSlot(slot);
            if (!(Math.abs(volts) <= MAX_LEVEL_V)) { // écrit ainsi, NaN est refusé aussi
                throw new IllegalArgumentException("Tension d'une entrée hors limites : " + volts);
            }
        }
    }

    /**
     * @param index    rang dans {@link RackModule#pots}
     * @param position de 0 à 1
     */
    public record Pot(int slot, int index, double position) {

        public Pot {
            requireSlot(slot);
            if (index < 0 || index >= RackModule.MAX_POTS) {
                throw new IllegalArgumentException("Il n'y a pas de potentiomètre " + index);
            }
            requireShare(position, "Position");
        }
    }

    public RackSettings {
        cables = List.copyOf(cables);
        levels = List.copyOf(levels);
        pots = List.copyOf(pots);
        requireShare(volume, "Volume");
        if (outputSlot != NO_OUTPUT) {
            requireSlot(outputSlot);
        }
        Set<Object> seen = new HashSet<>();
        cables.forEach(cable -> requireNew(seen, List.of(cable.to(), cable.input())));
        // Une entrée a un cordon ou un bouton, pas les deux.
        levels.forEach(level -> requireNew(seen, List.of(level.slot(), level.input())));
        pots.forEach(pot -> requireNew(seen, List.of(pot.slot(), pot.index())));
    }

    /** @return le départ du cordon branché sur cette entrée : un emplacement ou une prise du panneau */
    public OptionalInt source(int slot, JackSignal input) {
        return cables.stream().filter(cable -> cable.to() == slot && cable.input() == input)
                .mapToInt(Cable::from).findFirst();
    }

    /** @return la tension réglée sur une entrée sans cordon, en volts */
    public double levelV(int slot, JackSignal input) {
        return levels.stream().filter(level -> level.slot() == slot && level.input() == input)
                .mapToDouble(Level::volts).findFirst().orElse(0.0);
    }

    private static void requireNew(Set<Object> seen, Object key) {
        if (!seen.add(key)) {
            throw new IllegalArgumentException("Réglage en double : " + key);
        }
    }

    private static void requireSlot(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            throw new IllegalArgumentException("Il n'y a pas d'emplacement " + slot);
        }
    }

    private static void requireShare(double value, String name) {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(name + " hors de 0 à 1 : " + value);
        }
    }
}
