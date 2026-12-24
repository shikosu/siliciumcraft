package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings.Cable;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings.Level;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings.Pot;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un rack : ses modules et ses réglages, toujours cohérents entre eux. Immuable : chaque geste donne un nouvel état,
 * que d'autres fils peuvent lire sans précaution.
 *
 * @param modules  un par emplacement, vide si l'emplacement est libre
 * @param settings réglages qui portent tous sur un module, une entrée ou un bouton qui existent
 */
public record RackState(List<Optional<RackModule>> modules, RackSettings settings) {

    /** Tension d'une porte ouverte, en volts ; une porte n'a que deux états. */
    public static final double GATE_OPEN_V = 5.0;
    /** Puissance que le convertisseur ±12 V du rack peut donner aux modules : 500 mA sur chaque rail, en watts. */
    public static final double MAX_POWER_W = 12.0;

    /** Écarte les réglages qui ne correspondent à rien : un module a pu être retiré, ou la sauvegarde être abîmée. */
    public RackState {
        modules = List.copyOf(modules);
        if (modules.size() != RackSettings.SLOTS) {
            throw new IllegalArgumentException(modules.size() + " emplacements au lieu de " + RackSettings.SLOTS);
        }
        List<Optional<RackModule>> placed = modules;
        settings = new RackSettings(
                kept(settings.cables(), cable -> hasOrigin(placed, cable.from())
                        && hasInput(placed, cable.to(), cable.input())),
                kept(settings.levels(), level -> hasInput(placed, level.slot(), level.input())
                        && allowed(level.input(), level.volts())),
                kept(settings.pots(), pot -> hasPot(placed, pot.slot(), pot.index())),
                keptTaps(placed, settings.taps()),
                settings.outputSlot() != RackSettings.NO_OUTPUT && placed.get(settings.outputSlot()).isPresent()
                        ? settings.outputSlot() : RackSettings.NO_OUTPUT,
                settings.volume());
    }

    /** @return les emplacements vides et les réglages d'un rack neuf */
    public static RackState empty() {
        return new RackState(Collections.nCopies(RackSettings.SLOTS, Optional.empty()), RackSettings.EMPTY);
    }

    /** @return le rack avec ce module ; ses cordons et ses boutons partent avec l'ancien */
    public RackState withModule(int slot, Optional<RackModule> module) {
        List<Optional<RackModule>> changed = new ArrayList<>(modules);
        changed.set(slot, module);
        return new RackState(changed, new RackSettings(
                kept(settings.cables(), cable -> cable.from() != slot && cable.to() != slot),
                kept(settings.levels(), level -> level.slot() != slot),
                kept(settings.pots(), pot -> pot.slot() != slot), settings.taps().withConverter(slot, 0),
                settings.outputSlot() == slot ? RackSettings.NO_OUTPUT : settings.outputSlot(), settings.volume()));
    }

    /** @return le rack après ce geste ; vide si le geste est impossible */
    public Optional<RackState> edit(RackEdit edit) {
        return switch (edit) {
            case RackEdit.Plug plug when hasOrigin(modules, plug.from()) && hasInput(modules, plug.to(), plug.input()) -> {
                List<Cable> cables = replaced(settings.cables(),
                        cable -> cable.to() == plug.to() && cable.input() == plug.input(),
                        new Cable(plug.from(), plug.to(), plug.input()));
                yield with(cables, without(settings.levels(),
                        level -> level.slot() == plug.to() && level.input() == plug.input()), settings.pots());
            }
            case RackEdit.Unplug unplug -> with(without(settings.cables(),
                    cable -> cable.to() == unplug.to() && cable.input() == unplug.input()), settings.levels(),
                    settings.pots());
            case RackEdit.PlugOutput plug when plug.from() == RackSettings.NO_OUTPUT || hasModule(plug.from()) ->
                    with(plug.from(), settings.volume());
            case RackEdit.SetLevel set when hasInput(modules, set.slot(), set.input())
                    && settings.source(set.slot(), set.input()).isEmpty() && allowed(set.input(), set.volts()) -> {
                List<Level> levels = replaced(settings.levels(),
                        level -> level.slot() == set.slot() && level.input() == set.input(),
                        new Level(set.slot(), set.input(), set.volts() + 0.0)); // −0,0 devient 0,0
                yield with(settings.cables(), levels, settings.pots());
            }
            case RackEdit.TurnPot turn when hasPot(modules, turn.slot(), turn.index()) && isShare(turn.position()) -> {
                List<Pot> pots = replaced(settings.pots(),
                        pot -> pot.slot() == turn.slot() && pot.index() == turn.index(),
                        new Pot(turn.slot(), turn.index(), turn.position()));
                yield with(settings.cables(), settings.levels(), pots);
            }
            case RackEdit.SetVolume set when isShare(set.volume()) -> with(settings.outputSlot(), set.volume());
            case RackEdit.TapConverter tap when isSlot(tap.slot()) && firstRanks(tap.slot()).contains(tap.firstRank()) ->
                    with(settings.taps().withConverter(tap.slot(), tap.firstRank()));
            case RackEdit.TapGate tap when tap.gate() >= 0 && tap.gate() < BusTaps.GATES
                    && tap.rank() >= 0 && tap.rank() < BusTaps.CONDUCTORS ->
                    with(settings.taps().withGate(tap.gate(), tap.rank()));
            default -> Optional.empty();
        };
    }

    /**
     * @param signal signal d'une entrée
     * @return vrai si un bouton la règle quand elle n'a pas de cordon ; une entrée de son reste au silence
     */
    public static boolean hasKnob(JackSignal signal) {
        return signal != JackSignal.AUDIO;
    }

    /** @return la plus basse tension que le bouton de cette entrée peut donner, en volts */
    public static double lowestV(JackSignal signal) {
        return signal == JackSignal.PITCH ? -RackSettings.MAX_LEVEL_V : 0.0;
    }

    private static boolean allowed(JackSignal signal, double volts) {
        return signal == JackSignal.GATE ? volts == 0.0 || volts == GATE_OPEN_V
                : hasKnob(signal) && volts >= lowestV(signal) && volts <= RackSettings.MAX_LEVEL_V;
    }

    /** @return la position de chaque bouton de circuit d'un module, dans l'ordre de {@link RackModule#pots} */
    public List<Double> positions(int slot) {
        RackModule module = modules.get(slot).orElseThrow();
        List<Double> positions = new ArrayList<>();
        for (int pot = 0; pot < module.pots().size(); pot++) {
            positions.add(module.drawnPosition(pot));
        }
        settings.pots().stream().filter(pot -> pot.slot() == slot)
                .forEach(pot -> positions.set(pot.index(), pot.position()));
        return List.copyOf(positions);
    }

    /**
     * @return les premiers conducteurs possibles pour le convertisseur de cet emplacement : 0, 8, 16 ou 24 sur 8 bits,
     *         0, 8 ou 16 sur 16 bits ; vide si ce n'est pas un convertisseur
     */
    public List<Integer> firstRanks(int slot) {
        return firstRanks(modules, slot);
    }

    private static List<Integer> firstRanks(List<Optional<RackModule>> modules, int slot) {
        if (!(modules.get(slot).map(RackModule::module).orElse(null) instanceof AudioModule.Converter converter)) {
            return List.of();
        }
        List<Integer> ranks = new ArrayList<>();
        for (int rank = 0; rank + converter.bitV().size() <= BusTaps.CONDUCTORS; rank += BusTaps.CONVERTER_STEP) {
            ranks.add(rank);
        }
        return ranks;
    }

    private static BusTaps keptTaps(List<Optional<RackModule>> modules, BusTaps taps) {
        BusTaps kept = taps;
        for (int slot = 0; slot < modules.size(); slot++) {
            int rank = taps.converters().get(slot);
            if (rank != 0 && !firstRanks(modules, slot).contains(rank)) {
                kept = kept.withConverter(slot, 0);
            }
        }
        return kept;
    }

    /** @return le signal qui part d'ici, un emplacement occupé ou une prise du panneau */
    public JackSignal signalFrom(int origin) {
        return RackSource.of(origin).map(RackSource::signal)
                .orElseGet(() -> modules.get(origin).orElseThrow().output());
    }

    /** @return la puissance que les modules prennent aux rails, en watts, potentiomètres à leur position dessinée */
    public double powerW() {
        return modules.stream().flatMap(Optional::stream).mapToDouble(module ->
                Math.max(0.0, module.module().powerW())).sum();
    }

    /** @return vrai si les modules demandent plus que les rails ne donnent : le rack se tait */
    public boolean isOverloaded() {
        return !(powerW() <= MAX_POWER_W);
    }

    // ---- Outils -------------------------------------------------------------------------------------------

    private Optional<RackState> with(List<Cable> cables, List<Level> levels, List<Pot> pots) {
        return Optional.of(new RackState(modules,
                new RackSettings(cables, levels, pots, settings.taps(), settings.outputSlot(),
                        settings.volume())));
    }

    private Optional<RackState> with(int outputSlot, double volume) {
        return Optional.of(new RackState(modules, new RackSettings(settings.cables(), settings.levels(),
                settings.pots(), settings.taps(), outputSlot, volume)));
    }

    private Optional<RackState> with(BusTaps taps) {
        return Optional.of(new RackState(modules, new RackSettings(settings.cables(), settings.levels(),
                settings.pots(), taps, settings.outputSlot(), settings.volume())));
    }

    private static boolean hasOrigin(List<Optional<RackModule>> modules, int origin) {
        return RackSource.of(origin).isPresent() || isSlot(origin) && modules.get(origin).isPresent();
    }

    private boolean hasModule(int slot) {
        return isSlot(slot) && modules.get(slot).isPresent();
    }

    private static boolean hasInput(List<Optional<RackModule>> modules, int slot, JackSignal input) {
        return isSlot(slot) && modules.get(slot).filter(module -> module.inputs().contains(input)).isPresent();
    }

    private static boolean hasPot(List<Optional<RackModule>> modules, int slot, int index) {
        return isSlot(slot) && index >= 0
                && modules.get(slot).filter(module -> index < module.pots().size()).isPresent();
    }

    private static boolean isSlot(int slot) {
        return slot >= 0 && slot < RackSettings.SLOTS;
    }

    private static boolean isShare(double value) {
        return value >= 0.0 && value <= 1.0;
    }

    private static <T> List<T> kept(List<T> all, Predicate<T> wanted) {
        return all.stream().filter(wanted).toList();
    }

    private static <T> List<T> without(List<T> all, Predicate<T> removed) {
        return kept(all, removed.negate());
    }

    /** Met à la même place, sinon à la fin : un geste qui ne change rien rend des réglages égaux. */
    private static <T> List<T> replaced(List<T> all, Predicate<T> old, T value) {
        List<T> changed = new ArrayList<>(all);
        for (int i = 0; i < changed.size(); i++) {
            if (old.test(changed.get(i))) {
                changed.set(i, value);
                return changed;
            }
        }
        changed.add(value);
        return changed;
    }
}
