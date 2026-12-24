package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.engine.AudioPatch;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un câblage : les modules posés et leurs cordons. Le fil du jeu en construit un neuf à chaque cordon déplacé ; le fil
 * de calcul passe de l'un à l'autre avec {@link #follow}, puis n'utilise plus l'ancien.
 *
 * <p>Il n'y a donc jamais deux câblages à la fois, et une voix n'est calculée qu'une fois par bloc. Tout ce qui n'a pas
 * changé continue à l'échantillon près ; seules les entrées dont la source a changé font un fondu ({@link Splice}).
 */
final class Wiring {

    /** Module posé dans chaque emplacement occupé, dans l'ordre des emplacements. */
    private final SlotVoice[] voices;
    private final int[] slots;
    private final AudioPatch patch;
    /** Module ou prise du panneau branchés sur chaque entrée, ou {@code null}. */
    private final ModuleVoice[][] sources;
    /** Le cordon ferme une boucle : il porte le signal en retard, voir {@link AudioPatch}. */
    private final boolean[][] delayed;
    /** Entrées dont le bouton n'a pas à glisser : le module est neuf, ou le raccord d'un cordon retiré suffit. */
    private final boolean[][] freed;

    /**
     * @param bySlot module de chaque emplacement, {@code null} s'il est vide
     * @param panel  prises du panneau d'entrée, dans l'ordre de {@link RackSource} ; les mêmes d'un câblage à l'autre
     * @param cables cordons entre des départs et des entrées qui existent
     */
    Wiring(SlotVoice[] bySlot, List<SourceVoice> panel, List<RackSettings.Cable> cables) {
        int[] indexes = new int[bySlot.length];
        List<SlotVoice> placed = new ArrayList<>();
        this.slots = new int[bySlot.length];
        for (int slot = 0; slot < bySlot.length; slot++) {
            if (bySlot[slot] != null) {
                indexes[slot] = placed.size();
                slots[placed.size()] = slot;
                placed.add(bySlot[slot]);
            }
        }
        this.voices = placed.toArray(SlotVoice[]::new);
        this.sources = new ModuleVoice[voices.length][];
        this.delayed = new boolean[voices.length][];
        this.freed = new boolean[voices.length][];
        for (int m = 0; m < voices.length; m++) {
            int jacks = voices[m].inputs().size();
            sources[m] = new ModuleVoice[jacks];
            delayed[m] = new boolean[jacks];
            freed[m] = new boolean[jacks];
            Arrays.fill(freed[m], true);
        }
        // Dans le montage, les prises du panneau suivent les modules.
        List<ModuleVoice> patched = new ArrayList<>(placed);
        patched.addAll(panel);
        List<AudioPatch.Cable> wires = new ArrayList<>();
        for (RackSettings.Cable cable : cables) {
            int to = indexes[cable.to()];
            int from = RackSource.of(cable.from()).map(source -> voices.length + source.ordinal())
                    .orElseGet(() -> indexes[cable.from()]);
            wires.add(new AudioPatch.Cable(from, to, cable.input()));
            sources[to][jack(to, cable.input())] = patched.get(from);
        }
        this.patch = new AudioPatch(patched, wires);
        for (AudioPatch.Cable late : patch.delayedCables()) {
            delayed[late.to()][jack(late.to(), late.input())] = true;
        }
    }

    private int jack(int module, JackSignal input) {
        return voices[module].inputs().indexOf(input);
    }

    private int indexOf(SlotVoice voice) {
        for (int m = 0; m < voices.length; m++) {
            if (voices[m] == voice) {
                return m;
            }
        }
        return -1;
    }

    /** @return la tension réglée sur chaque entrée ; sans effet sur celles qui ont un cordon */
    double[][] levelsV(RackSettings settings) {
        double[][] levelsV = new double[voices.length][];
        for (int m = 0; m < voices.length; m++) {
            int slot = slots[m];
            levelsV[m] = voices[m].inputs().stream().mapToDouble(input -> settings.levelV(slot, input)).toArray();
        }
        return levelsV;
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /** Prend la suite d'un autre câblage. */
    void follow(Wiring before) {
        patch.resume(before.patch);
        for (int m = 0; m < voices.length; m++) {
            int old = before.indexOf(voices[m]);
            if (old < 0) {
                continue; // un module qu'on vient de poser : rien à raccorder
            }
            for (int jack = 0; jack < sources[m].length; jack++) {
                ModuleVoice was = before.sources[old][jack];
                freed[m][jack] = was != null;
                if (sources[m][jack] != was || delayed[m][jack] != before.delayed[old][jack]) {
                    voices[m].splice(jack);
                }
            }
        }
    }

    /** Règle les entrées sans cordon : un bouton glisse, une porte saute. */
    void setLevels(double[][] levelsV) {
        for (int m = 0; m < voices.length; m++) {
            for (int jack = 0; jack < sources[m].length; jack++) {
                if (sources[m][jack] != null) {
                    continue;
                }
                JackSignal signal = voices[m].inputs().get(jack);
                if (signal == JackSignal.GATE || freed[m][jack]) {
                    patch.setInput(m, signal, levelsV[m][jack]);
                    freed[m][jack] = false;
                } else {
                    patch.glideInput(m, signal, levelsV[m][jack]);
                }
            }
        }
    }

    /** Donne à chaque convertisseur les conducteurs qu'il lit. */
    void setCodes(int highs, BusTaps taps) {
        for (int m = 0; m < voices.length; m++) {
            voices[m].setCode(highs >>> taps.converters().get(slots[m]));
        }
    }

    /** Fait avancer tous les modules d'un bloc entier. */
    void process() {
        patch.process(ModuleVoice.MAX_BLOCK);
    }

    /** Copie le dernier bloc sorti par un module de ce câblage. */
    void copyOutput(SlotVoice voice, double[] target) {
        patch.copyOutput(indexOf(voice), target, 0, ModuleVoice.MAX_BLOCK);
    }
}
