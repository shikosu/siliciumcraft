package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Une prise du panneau d'entrée, vue du montage : un module sans entrée, dont la sortie saute à la tension donnée. */
final class SourceVoice implements ModuleVoice {

    private double volts;

    void set(double newVolts) {
        volts = newVolts;
    }

    @Override
    public List<JackSignal> inputs() {
        return List.of();
    }

    @Override
    public void process(double[][] inputs, double[] output, int count) {
        Arrays.fill(output, 0, count, volts);
    }
}
