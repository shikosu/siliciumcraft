package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un module posé, vu du montage : il y garde sa place tant qu'il reste dans le rack, même quand sa voix est remplacée.
 *
 * <ul>
 *   <li>Sa voix arrive d'un autre fil, par une boîte aux lettres d'une seule place. La nouvelle prend la suite de
 *       l'ancienne, et toutes deux reçoivent les mêmes entrées pendant un fondu de 10 ms.</li>
 *   <li>Quand une de ses entrées change de source, un {@link Splice} raccorde les deux signaux. Une porte saute.</li>
 * </ul>
 */
final class SlotVoice implements ModuleVoice {

    private final List<JackSignal> inputs;
    /** Voix prête, déposée par le fil qui l'a construite ; une plus récente la remplace. */
    private final AtomicReference<Seat> incoming = new AtomicReference<>();

    // ---- Fil de calcul ----
    private Seat playing = Seat.MUTE;
    /** Voix qui monte, ou {@code null}. */
    private Seat rising;
    private int risen;
    /** Ce que lit un convertisseur sur le bus. */
    private int code;
    private final Splice[] splices;
    private final double[][] spliced;
    private final double[][] lines;
    private final double[] risingOutput = new double[MAX_BLOCK];

    SlotVoice(List<JackSignal> inputs) {
        this.inputs = inputs;
        this.splices = new Splice[inputs.size()];
        Arrays.setAll(splices, jack -> new Splice());
        this.spliced = new double[inputs.size()][MAX_BLOCK];
        this.lines = new double[inputs.size()][];
    }

    @Override
    public List<JackSignal> inputs() {
        return inputs;
    }

    /** Dépose la voix à jouer, ou {@link Seat#MUTE}, depuis n'importe quel fil. Elle est ensuite au fil de calcul. */
    void offer(Seat seat) {
        incoming.set(seat);
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /** Une entrée change de source à partir du bloc suivant. */
    void splice(int jack) {
        if (inputs.get(jack) != JackSignal.GATE) {
            splices[jack].start();
        }
    }

    /** Donne à un convertisseur le code de son bus, à partir du bloc suivant ; sans effet sur un autre module. */
    void setCode(int newCode) {
        code = newCode;
        playing.setCode(newCode);
        if (rising != null) {
            rising.setCode(newCode);
        }
    }

    @Override
    public void process(double[][] in, double[] output, int count) {
        for (int jack = 0; jack < lines.length; jack++) {
            lines[jack] = splices[jack].process(in[jack], spliced[jack], count);
        }
        if (rising == null && incoming.get() != null) {
            rising = incoming.getAndSet(null);
            rising.continueFrom(playing);
            rising.setCode(code);
            risen = 0;
        }
        playing.process(lines, output, count);
        if (rising != null) {
            rising.process(lines, risingOutput, count);
            for (int i = 0; i < count; i++) {
                risen = Math.min(risen + 1, Splice.SAMPLES);
                output[i] += Splice.rise(risen) * (risingOutput[i] - output[i]);
            }
            if (risen == Splice.SAMPLES) {
                playing = rising;
                rising = null;
            }
        }
    }
}
