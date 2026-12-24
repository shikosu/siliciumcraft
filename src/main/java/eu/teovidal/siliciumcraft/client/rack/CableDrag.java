package eu.teovidal.siliciumcraft.client.rack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;

/**
 * Un cordon qu'on tient : de la prise saisie à celle où on le lâche.
 *
 * <p>Une prise du panneau ne va pas à la prise de sortie du rack : ce geste ne fait rien.
 *
 * @param anchor prise où l'autre bout reste branché : une sortie, ou une entrée pas encore alimentée
 * @param pulled entrée (ou prise de sortie du rack) dont on a arraché ce cordon
 */
public record CableDrag(Control anchor, Optional<Control> pulled) {

    /** @return le cordon pris en saisissant une prise ; vide si ce n'en est pas une */
    public static Optional<CableDrag> grab(Control jack, RackSettings settings) {
        if (!jack.isJack()) {
            return Optional.empty();
        }
        OptionalInt source = source(jack, settings);
        return Optional.of(source.isPresent()
                ? new CableDrag(new Control.Output(source.getAsInt()), Optional.of(jack))
                : new CableDrag(jack, Optional.empty()));
    }

    /** @return la sortie branchée sur une entrée ou sur la prise du rack */
    public static OptionalInt source(Control sink, RackSettings settings) {
        return switch (sink) {
            case Control.Input input -> settings.source(input.slot(), input.signal());
            case Control.Speaker speaker -> settings.outputSlot() == RackSettings.NO_OUTPUT ? OptionalInt.empty()
                    : OptionalInt.of(settings.outputSlot());
            default -> OptionalInt.empty();
        };
    }

    /** @return vrai si lâcher sur cette prise tire un cordon */
    public boolean accepts(Control target) {
        if (joinsPanelToSpeaker(target)) {
            return false;
        }
        if (anchor instanceof Control.Output) {
            return target instanceof Control.Input || target instanceof Control.Speaker;
        }
        return target instanceof Control.Output;
    }

    private boolean joinsPanelToSpeaker(Control target) {
        return target instanceof Control.Speaker && isPanel(anchor)
                || isPanel(target) && (anchor instanceof Control.Speaker
                        || pulled.orElse(null) instanceof Control.Speaker);
    }

    private static boolean isPanel(Control jack) {
        return jack instanceof Control.Output output && output.isPanel();
    }

    /**
     * @param target ce qui est sous la souris quand on lâche
     * @return les gestes à appliquer, dans l'ordre ; vide si rien ne change
     */
    public List<RackEdit> drop(Optional<Control> target) {
        if (target.equals(pulled) && pulled.isPresent()) {
            return List.of(); // reposé où il était
        }
        if (target.filter(this::joinsPanelToSpeaker).isPresent()) {
            return List.of();
        }
        Optional<Control> accepted = target.filter(this::accepts);
        List<RackEdit> edits = new ArrayList<>();
        if (pulled.isPresent()) {
            // Arraché puis lâché sur une autre sortie : l'entrée change de source, sans avoir à la débrancher.
            if (target.isPresent() && target.get() instanceof Control.Output output) {
                return List.of(plug(output.origin(), pulled.get()));
            }
            edits.add(unplug(pulled.get()));
        }
        accepted.ifPresent(end -> edits.add(anchor instanceof Control.Output output
                ? plug(output.origin(), end) : plug(((Control.Output) end).origin(), anchor)));
        return edits;
    }

    private static RackEdit plug(int from, Control sink) {
        return switch (sink) {
            case Control.Input input -> new RackEdit.Plug(from, input.slot(), input.signal());
            case Control.Speaker speaker -> new RackEdit.PlugOutput(from);
            default -> throw new IllegalArgumentException("Pas une arrivée de cordon : " + sink);
        };
    }

    /** @return le geste qui retire le cordon d'une entrée ou de la prise du rack */
    public static RackEdit unplug(Control sink) {
        return switch (sink) {
            case Control.Input input -> new RackEdit.Unplug(input.slot(), input.signal());
            case Control.Speaker speaker -> new RackEdit.PlugOutput(RackSettings.NO_OUTPUT);
            default -> throw new IllegalArgumentException("Pas une arrivée de cordon : " + sink);
        };
    }
}
