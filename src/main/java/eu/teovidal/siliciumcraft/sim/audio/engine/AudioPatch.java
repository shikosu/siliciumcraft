package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Les modules et leurs cordons (voir {@code docs/15-AUDIO.md} §7). Un module passe après ceux qui l'alimentent. Un
 * cordon qui ferme une boucle porte le signal avec un retard d'exactement {@link ModuleVoice#MAX_BLOCK}
 * échantillons, quelle que soit la taille des blocs demandés.
 *
 * <p>Le cordon retardé ne dépend que du graphe, pas de l'ordre de la liste des cordons : on remonte les cordons depuis
 * chaque module, dans l'ordre des indices puis des jacks ; celui qui revient sur un module en cours de visite est
 * retardé. Une instance ne sert qu'à un seul fil, et n'alloue rien pendant le calcul.
 */
public final class AudioPatch {

    /**
     * @param from  module dont on prend la sortie
     * @param to    module qui reçoit
     * @param input jack d'entrée de {@code to}
     */
    public record Cable(int from, int to, JackSignal input) {
    }

    /**
     * Constante de temps d'un bouton, en secondes. L'écran le règle au mieux 60 fois par seconde : sans elle, chaque
     * réglage est une marche, qui s'entend comme un craquement.
     */
    private static final double GLIDE_S = 5.0e-3;
    /** Part du chemin faite à chaque échantillon. */
    private static final double GLIDE_STEP = 1.0 - Math.exp(-1.0 / (GLIDE_S * ModuleVoice.RATE_HZ));
    /** Un bouton plus proche que cela de sa cible y est, en volts. */
    private static final double ARRIVED_V = 1.0e-6;

    private static final int UNPLUGGED = -1;
    private static final int VISITING = 1;
    private static final int PLACED = 2;

    private final ModuleVoice[] modules;
    /** Module qui alimente chaque entrée, ou {@link #UNPLUGGED}. */
    private final int[][] sources;
    /** Lignes passées aux voix : la sortie de la source, une copie retardée ou une constante. */
    private final double[][][] lines;
    private final boolean[][] delayed;
    /** Tension des entrées sans cordon : l'actuelle, la voulue, et si elles diffèrent encore. */
    private final double[][] levelsV;
    private final double[][] targetsV;
    private final boolean[][] gliding;
    private final double[][] outputs;
    /** Derniers échantillons des modules qui alimentent un cordon retardé, du plus ancien au plus récent. */
    private final double[][] history;
    private final int[] order;
    private final List<Cable> delayedCables;

    public AudioPatch(List<? extends ModuleVoice> voices, List<Cable> cables) {
        int count = voices.size();
        modules = voices.toArray(new ModuleVoice[0]);
        sources = new int[count][];
        lines = new double[count][][];
        delayed = new boolean[count][];
        levelsV = new double[count][];
        targetsV = new double[count][];
        gliding = new boolean[count][];
        outputs = new double[count][ModuleVoice.MAX_BLOCK];
        history = new double[count][];
        for (int m = 0; m < count; m++) {
            for (int other = 0; other < m; other++) {
                if (modules[other] == modules[m]) {
                    throw new IllegalArgumentException("La même voix sert aux modules " + other + " et " + m);
                }
            }
            int jacks = modules[m].inputs().size();
            sources[m] = new int[jacks];
            Arrays.fill(sources[m], UNPLUGGED);
            lines[m] = new double[jacks][];
            delayed[m] = new boolean[jacks];
            levelsV[m] = new double[jacks];
            targetsV[m] = new double[jacks];
            gliding[m] = new boolean[jacks];
        }
        for (Cable cable : cables) {
            checkModule(cable.from());
            int jack = jack(cable.to(), cable.input());
            if (sources[cable.to()][jack] != UNPLUGGED) {
                throw new IllegalArgumentException("L'entrée " + cable.input() + " du module " + cable.to()
                        + " a déjà un cordon");
            }
            sources[cable.to()][jack] = cable.from();
        }

        order = new int[count];
        int[] visit = new int[count];
        int[] placed = new int[1];
        List<Cable> late = new ArrayList<>();
        for (int m = 0; m < count; m++) {
            place(m, visit, placed, late);
        }
        delayedCables = List.copyOf(late);

        for (int m = 0; m < count; m++) {
            for (int jack = 0; jack < sources[m].length; jack++) {
                int source = sources[m][jack];
                if (source != UNPLUGGED && !delayed[m][jack]) {
                    lines[m][jack] = outputs[source];
                } else {
                    lines[m][jack] = new double[ModuleVoice.MAX_BLOCK];
                }
            }
        }
    }

    private void place(int module, int[] visit, int[] placed, List<Cable> late) {
        if (visit[module] != 0) {
            return;
        }
        visit[module] = VISITING;
        for (int jack = 0; jack < sources[module].length; jack++) {
            int source = sources[module][jack];
            if (source == UNPLUGGED) {
                continue;
            }
            if (visit[source] == VISITING) {
                delayed[module][jack] = true;
                late.add(new Cable(source, module, modules[module].inputs().get(jack)));
                if (history[source] == null) {
                    history[source] = new double[ModuleVoice.MAX_BLOCK];
                }
            } else {
                place(source, visit, placed, late);
            }
        }
        visit[module] = PLACED;
        order[placed[0]++] = module;
    }

    /**
     * Prend la suite d'un montage qui partage des voix avec celui-ci : les boutons en mouvement et les cordons retardés
     * continuent là où ils en étaient. À appeler avant le premier {@link #process} ; l'ancien montage ne sert plus
     * ensuite, et son dernier bloc doit avoir été entier.
     */
    public void resume(AudioPatch before) {
        for (int m = 0; m < modules.length; m++) {
            int old = Arrays.asList(before.modules).indexOf(modules[m]);
            if (old < 0) {
                continue;
            }
            if (history[m] != null) {
                double[] past = before.history[old] == null ? before.outputs[old] : before.history[old];
                System.arraycopy(past, 0, history[m], 0, past.length);
            }
            for (int jack = 0; jack < sources[m].length; jack++) {
                if (sources[m][jack] == UNPLUGGED && before.sources[old][jack] == UNPLUGGED) {
                    hold(m, jack, before.levelsV[old][jack]);
                    targetsV[m][jack] = before.targetsV[old][jack];
                    gliding[m][jack] = before.gliding[old][jack];
                }
            }
        }
    }

    /** @return le nombre de modules */
    public int size() {
        return modules.length;
    }

    /** @return les cordons qui ferment une boucle, donc retardés d'un bloc */
    public List<Cable> delayedCables() {
        return delayedCables;
    }

    /**
     * Fait sauter la tension d'une entrée sans cordon (porte, clavier), à partir du bloc suivant. Une valeur non finie
     * compte pour 0 V, et les rails la bornent.
     *
     * @throws IllegalArgumentException si le module ou le jack n'existe pas, ou si l'entrée a un cordon
     */
    public void setInput(int module, JackSignal signal, double volts) {
        hold(module, freeJack(module, signal), SampleGuard.jack(volts));
    }

    /**
     * Comme {@link #setInput}, mais la tension rejoint sa cible en douceur, en premier ordre : pour un bouton que l'on
     * tourne pendant que le son joue. La cible est bornée aux rails.
     */
    public void glideInput(int module, JackSignal signal, double volts) {
        int jack = freeJack(module, signal);
        targetsV[module][jack] = SampleGuard.jack(volts);
        gliding[module][jack] = true;
    }

    private void hold(int module, int jack, double volts) {
        levelsV[module][jack] = volts;
        gliding[module][jack] = false;
        Arrays.fill(lines[module][jack], volts);
    }

    /** Avance un bouton de {@code count} échantillons. */
    private void glide(int module, int jack, int count) {
        double[] line = lines[module][jack];
        double targetV = targetsV[module][jack];
        double levelV = levelsV[module][jack];
        for (int i = 0; i < count; i++) {
            double leftV = targetV - levelV;
            levelV = Math.abs(leftV) <= ARRIVED_V ? targetV : levelV + GLIDE_STEP * leftV;
            line[i] = levelV;
        }
        levelsV[module][jack] = levelV;
    }

    /** Fait avancer tous les modules de {@code count} échantillons, de 1 à {@link ModuleVoice#MAX_BLOCK}. */
    public void process(int count) {
        if (count < 1 || count > ModuleVoice.MAX_BLOCK) {
            throw new IllegalArgumentException("Un bloc compte de 1 à " + ModuleVoice.MAX_BLOCK
                    + " échantillons, pas " + count);
        }
        for (int module : order) {
            for (int jack = 0; jack < sources[module].length; jack++) {
                if (gliding[module][jack]) {
                    if (levelsV[module][jack] == targetsV[module][jack]) {
                        hold(module, jack, targetsV[module][jack]);
                    } else {
                        glide(module, jack, count);
                    }
                } else if (delayed[module][jack]) {
                    // Avec un retard d'un bloc entier, tout ce qu'on lit ici est déjà calculé.
                    System.arraycopy(history[sources[module][jack]], 0, lines[module][jack], 0, count);
                }
            }
            modules[module].process(lines[module], outputs[module], count);
        }
        for (int module = 0; module < modules.length; module++) {
            double[] past = history[module];
            if (past != null) {
                System.arraycopy(past, count, past, 0, past.length - count);
                System.arraycopy(outputs[module], 0, past, past.length - count, count);
            }
        }
    }

    /** Copie les {@code count} échantillons du dernier {@link #process} pour ce module. */
    public void copyOutput(int module, double[] target, int offset, int count) {
        checkModule(module);
        System.arraycopy(outputs[module], 0, target, offset, count);
    }

    /** Fait avancer tout le montage de {@code count} échantillons et garde la sortie d'un module. */
    public void render(int module, double[] target, int offset, int count) {
        checkModule(module);
        for (int done = 0; done < count; done += ModuleVoice.MAX_BLOCK) {
            int block = Math.min(ModuleVoice.MAX_BLOCK, count - done);
            process(block);
            copyOutput(module, target, offset + done, block);
        }
    }

    private void checkModule(int module) {
        if (module < 0 || module >= modules.length) {
            throw new IllegalArgumentException("Il n'y a pas de module " + module + " : le montage en a "
                    + modules.length);
        }
    }

    /** @return le rang d'une entrée sans cordon */
    private int freeJack(int module, JackSignal signal) {
        int jack = jack(module, signal);
        if (sources[module][jack] != UNPLUGGED) {
            throw new IllegalArgumentException("L'entrée " + signal + " du module " + module
                    + " a un cordon : sa tension ne se règle pas à la main");
        }
        return jack;
    }

    private int jack(int module, JackSignal signal) {
        checkModule(module);
        int jack = modules[module].inputs().indexOf(signal);
        if (jack < 0) {
            throw new IllegalArgumentException("Le module " + module + " n'a pas de jack d'entrée " + signal);
        }
        return jack;
    }
}
