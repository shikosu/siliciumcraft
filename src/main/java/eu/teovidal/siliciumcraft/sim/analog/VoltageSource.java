package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Source de tension idéale : impose V(plus) − V(minus), constante ou variable dans
 * le temps selon sa {@link Waveform}.
 *
 * <p>Elle ajoute une inconnue au système : son courant {@code i_V}, compté
 * <b>entrant par la borne +</b>. Une source qui débite dans le circuit a donc
 * un courant {@code i_V} négatif (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §3).
 *
 * @param plus     borne positive
 * @param minus    borne négative
 * @param waveform tension au cours du temps
 */
public record VoltageSource(Node plus, Node minus, Waveform waveform) implements Component {

    public VoltageSource {
        Objects.requireNonNull(plus, "plus");
        Objects.requireNonNull(minus, "minus");
        Objects.requireNonNull(waveform, "waveform");
    }

    /** Source de tension continue ; {@code volts} doit être fini et peut être négatif. */
    public VoltageSource(Node plus, Node minus, double volts) {
        this(plus, minus, new Waveform.Constant(volts));
    }

    @Override
    public void stamp(MnaSystem system) {
        system.stampVoltageSource(plus, minus, waveform.voltsAt(system.timeS()));
    }

    @Override
    public Stress stress(Solution solution) {
        return Stress.NONE;
    }
}
