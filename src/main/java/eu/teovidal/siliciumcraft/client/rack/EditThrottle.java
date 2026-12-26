package eu.teovidal.siliciumcraft.client.rack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;

/**
 * Limite les envois d'un réglage qu'on tourne : au plus un par bouton et par tick, et toujours le dernier. Les autres
 * gestes (cordons, portes) partent tout de suite, après ce qui attendait.
 */
public final class EditThrottle {

    private final Consumer<RackEdit> send;
    private final Map<Object, RackEdit> pending = new LinkedHashMap<>();

    public EditThrottle(Consumer<RackEdit> send) {
        this.send = send;
    }

    /** Réglage continu : remplace la valeur qui attendait pour le même bouton. */
    public void later(RackEdit edit) {
        pending.put(target(edit), edit);
    }

    public void now(RackEdit edit) {
        flush();
        send.accept(edit);
    }

    /** À appeler à chaque tick, et à la fin d'un geste. */
    public void flush() {
        pending.values().forEach(send);
        pending.clear();
    }

    private static Object target(RackEdit edit) {
        return switch (edit) {
            case RackEdit.SetLevel set -> new Control.Level(set.slot(), set.input());
            case RackEdit.TurnPot turn -> new Control.Pot(turn.slot(), turn.index());
            case RackEdit.SetVolume set -> new Control.Volume();
            case RackEdit.TapConverter tap -> new Control.ConverterTap(tap.slot());
            case RackEdit.TapGate tap -> new Control.GateTap(tap.gate());
            default -> edit;
        };
    }
}
