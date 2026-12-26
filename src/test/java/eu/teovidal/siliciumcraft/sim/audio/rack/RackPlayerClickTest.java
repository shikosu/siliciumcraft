package eu.teovidal.siliciumcraft.sim.audio.rack;

import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.ADSR;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.LFO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.SECOND_VCO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCA;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCF;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.after;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Aucun geste ne fait craquer le son. Le synthé des tests joue un son presque pur : au-dessus de 6 kHz, il n'en sort
 * que 0,2 mV. On compare ce qui y passe juste après le geste à ce qui y passe avant et une fois le calme revenu.
 */
class RackPlayerClickTest {

    /** Craquement permis, en volts : 0,3 % de la pleine échelle. Une coupure franche du même son donne plus de 0,5 V. */
    private static final double ALLOWED_V = 0.035;
    /** Pente permise, comparée à la plus forte des sons d'avant et d'après. */
    private static final double ALLOWED_SLOPE = 1.2;
    /** Le même geste à trois instants : la période du son, 3,8 ms, y est à trois endroits différents. */
    private static final double[] INSTANTS_S = {0.4, 0.4007, 0.4014};
    /** Ce qui suit un geste : fondus de 10 ms et filtres. */
    private static final int CHANGE_SAMPLES = ModuleVoice.RATE_HZ / 20;
    private static final int CALM_SAMPLES = ModuleVoice.RATE_HZ / 10;

    private static void check(String name, RackState before, RackState after) {
        double worst = 0.0;
        for (double instantS : INSTANTS_S) {
            try (PlayedRack rack = new PlayedRack(before)) {
                rack.play(instantS);
                int at = rack.size();
                double[] volts = rack.show(after).play(0.3).volts();
                double[] clicks = PlayedRack.clicks(volts);
                int calm = volts.length - CALM_SAMPLES;
                double click = PlayedRack.peak(clicks, at, at + CHANGE_SAMPLES);
                double usual = Math.max(PlayedRack.peak(clicks, at - CALM_SAMPLES, at),
                        PlayedRack.peak(clicks, calm, volts.length));
                assertTrue(click < ALLOWED_V + 2.0 * usual, name + " : " + click + " V, d'habitude " + usual);
                double slope = PlayedRack.steepest(volts, at, at + CHANGE_SAMPLES);
                double usualSlope = Math.max(PlayedRack.steepest(volts, at - CALM_SAMPLES, at),
                        PlayedRack.steepest(volts, calm, volts.length));
                assertTrue(slope < ALLOWED_SLOPE * usualSlope, name + " : " + slope + " V, d'habitude " + usualSlope);
                worst = Math.max(worst, click);
            }
        }
        System.out.printf("%-34s craquement %.1f mV%n", name, 1.0e3 * worst);
    }

    private static void check(String name, RackEdit... edits) {
        check(name, RackSamples.synth(), after(RackSamples.synth(), edits));
    }

    @Test
    @DisplayName("La mesure voit bien une coupure franche")
    void aHardCutIsSeen() {
        try (PlayedRack rack = new PlayedRack(RackSamples.synth())) {
            double[] volts = rack.play(0.4007).volts();
            int at = volts.length - CHANGE_SAMPLES;
            Arrays.fill(volts, at, volts.length, 0.0);
            assertTrue(PlayedRack.peak(PlayedRack.clicks(volts), at, volts.length) > 0.5);
        }
    }

    @Test
    void cables() {
        check("LFO sur la coupure", new RackEdit.Plug(LFO, VCF, JackSignal.PITCH));
        check("son débranché", new RackEdit.Unplug(VCF, JackSignal.AUDIO));
        check("autre oscillateur", new RackEdit.Plug(SECOND_VCO, VCF, JackSignal.AUDIO));
        check("enveloppe débranchée", new RackEdit.Unplug(VCA, JackSignal.CONTROL));
        check("boucle fermée", new RackEdit.Plug(VCA, VCF, JackSignal.PITCH));
        check("boucle ouverte", after(RackSamples.synth(), new RackEdit.Plug(VCA, VCF, JackSignal.PITCH)),
                RackSamples.synth());
        check("sens d'un cordon inversé", after(RackSamples.synth(), new RackEdit.Unplug(VCF, JackSignal.AUDIO),
                new RackEdit.Plug(SECOND_VCO, VCA, JackSignal.AUDIO), new RackEdit.Plug(VCA, VCF, JackSignal.AUDIO)),
                RackSamples.synth());
        check("sortie du filtre", new RackEdit.PlugOutput(VCF));
        check("sortie débranchée", new RackEdit.PlugOutput(RackSettings.NO_OUTPUT));
    }

    @Test
    void knobs() {
        check("hauteur, d'un coup", new RackEdit.SetLevel(VCO, JackSignal.PITCH, 1.0));
        check("coupure, d'un coup", new RackEdit.SetLevel(VCF, JackSignal.PITCH, -3.0));
        check("volume, d'un coup", new RackEdit.SetVolume(0.1));
        check("porte fermée", new RackEdit.SetLevel(ADSR, JackSignal.GATE, 0.0));
    }

    @Test
    void modules() {
        RackState synth = RackSamples.synth();
        for (int slot : new int[] {VCO, VCF, VCA, ADSR}) {
            check("emplacement " + slot + " vidé", synth, synth.withModule(slot, Optional.empty()));
            check("potentiomètre " + slot, new RackEdit.TurnPot(slot, 0, 0.6));
            check("potentiomètre " + slot + " refusé", new RackEdit.TurnPot(slot, 0, 1.0));
        }
        check("rack vidé", synth, RackState.empty());
    }

    @Test
    void powerCut() {
        for (double instantS : INSTANTS_S) {
            try (PlayedRack rack = new PlayedRack(RackSamples.synth())) {
                rack.play(instantS);
                int off = rack.size();
                rack.player.update(RackSamples.synth(), false);
                rack.play(0.1);
                int on = rack.size();
                rack.player.update(RackSamples.synth(), true);
                double[] clicks = PlayedRack.clicks(rack.settle().play(0.1).volts());
                assertTrue(PlayedRack.peak(clicks, off, on) < ALLOWED_V);
                assertTrue(PlayedRack.peak(clicks, on, clicks.length) < ALLOWED_V);
            }
        }
    }
}
