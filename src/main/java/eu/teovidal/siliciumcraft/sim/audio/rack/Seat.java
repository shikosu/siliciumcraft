package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.engine.ConverterVoice;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Une voix branchée sur les jacks de la façade. Après une nouvelle mesure, ses entrées peuvent différer de ceux-ci : un
 * oscillateur qui ne donne plus qu'une note n'a plus d'entrée de hauteur. Un jack que la voix n'a pas est ignoré, une
 * entrée sans jack reste à 0 V.
 */
final class Seat {

    /** Un module muet : refusé par le banc, ou pas encore prêt. */
    static final Seat MUTE = new Seat(null, List.of());

    private static final double[] UNPLUGGED = new double[ModuleVoice.MAX_BLOCK];
    private static final int NO_JACK = -1;

    private final ModuleVoice voice;
    /** Jack de la façade qui va dans chaque entrée de la voix. */
    private final int[] jacks;
    private final double[][] lines;

    /** @param facade jacks d'entrée de la façade, dans l'ordre des lignes données à {@link #process} */
    Seat(ModuleVoice voice, List<JackSignal> facade) {
        this.voice = voice;
        this.jacks = voice == null ? new int[0] : voice.inputs().stream().mapToInt(facade::indexOf).toArray();
        this.lines = new double[jacks.length][];
        Arrays.fill(lines, UNPLUGGED);
    }

    boolean sounds() {
        return voice != null;
    }

    /** Prend la suite de la voix qui jouait ici. */
    void continueFrom(Seat before) {
        if (voice != null && before.voice != null) {
            voice.continueFrom(before.voice);
        }
    }

    /** Donne à un convertisseur le code de son bus ; sans effet sur un autre module. */
    void setCode(int code) {
        if (voice instanceof ConverterVoice converter) {
            converter.setCode(code);
        }
    }

    void process(double[][] facadeLines, double[] output, int count) {
        if (voice == null) {
            Arrays.fill(output, 0, count, 0.0);
            return;
        }
        for (int input = 0; input < jacks.length; input++) {
            if (jacks[input] != NO_JACK) {
                lines[input] = facadeLines[jacks[input]];
            }
        }
        voice.process(lines, output, count);
    }
}
