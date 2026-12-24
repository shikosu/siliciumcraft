package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;

/**
 * Joue un rack en direct (voir {@code docs/15-AUDIO.md} §8). Trois fils s'en servent :
 *
 * <pre>
 *   fil du jeu ──── update : plan immuable, dans un champ volatile ────► fil de calcul : render
 *        └── position d'un potentiomètre ──► atelier ── voix neuve ─────────────┘
 * </pre>
 *
 * Chaque chose n'a qu'un propriétaire. Le plan ne change plus une fois publié ; un câblage et une voix neufs passent au
 * fil de calcul, et celui qui les a construits n'y touche plus. Le fil de calcul n'attend jamais personne.
 */
public final class RackPlayer implements AutoCloseable {

    /** On calcule par blocs entiers de cette taille. */
    public static final int BLOCK = ModuleVoice.MAX_BLOCK;

    private record Placed(RackModule module, SlotVoice voice, VoiceOrder order) {
    }

    /** Tout ce que le fil de calcul doit savoir d'un état. */
    private record Plan(Wiring wiring, double[][] levelsV, SlotVoice output, double volume, boolean playing) {
    }

    private final ModuleWorkshop workshop;

    // ---- Fil du jeu ----
    private final Placed[] placed = new Placed[RackSettings.SLOTS];
    private RackState shown = RackState.empty();

    // ---- Du fil du jeu au fil de calcul ----
    private volatile Plan latest =
            new Plan(new Wiring(new SlotVoice[0], List.of()), new double[0][], null, 0.0, false);

    // ---- Du fil de calcul au fil du jeu ----
    private volatile double level;
    private volatile RuntimeException failure;

    // ---- Fil de calcul ----
    private final OutputStage output = new OutputStage();
    private final double[] line = new double[BLOCK];
    private Plan plan = latest;
    /** Câblage qui a levé une exception : muet jusqu'au suivant. */
    private Wiring broken;

    /** @param workshop atelier partagé ; l'appelant le ferme */
    public RackPlayer(ModuleWorkshop workshop) {
        this.workshop = workshop;
    }

    // ---- Fil du jeu ------------------------------------------------------------------------------------------

    /**
     * Suit l'état du rack. Peut être appelé à chaque tick : sans changement, il ne se passe rien.
     *
     * @param playing faux pour se taire en 10 ms ; tout reprend où il en était quand il redevient vrai
     */
    public void update(RackState state, boolean playing) {
        Plan before = latest;
        if (state == shown) {
            if (playing != before.playing()) {
                latest = new Plan(before.wiring(), before.levelsV(), before.output(), before.volume(), playing);
            }
            return;
        }
        boolean moved = placeModules(state);
        RackSettings settings = state.settings();
        Wiring wiring = before.wiring();
        if (moved || !settings.cables().equals(shown.settings().cables())) {
            SlotVoice[] voices = new SlotVoice[RackSettings.SLOTS];
            Arrays.setAll(voices, slot -> placed[slot] == null ? null : placed[slot].voice());
            wiring = new Wiring(voices, settings.cables());
        }
        SlotVoice source = settings.outputSlot() == RackSettings.NO_OUTPUT ? null
                : placed[settings.outputSlot()].voice();
        latest = new Plan(wiring, wiring.levelsV(settings), source, settings.volume(), playing);
        if (moved || !settings.pots().equals(shown.settings().pots())) {
            for (int slot = 0; slot < placed.length; slot++) {
                if (placed[slot] != null) {
                    placed[slot].order().want(VoiceOrder.steps(state.positions(slot)));
                }
            }
        }
        shown = state;
    }

    /** @return vrai si un module a été posé ou retiré */
    private boolean placeModules(RackState state) {
        boolean moved = false;
        for (int slot = 0; slot < placed.length; slot++) {
            RackModule module = state.modules().get(slot).orElse(null);
            Placed old = placed[slot];
            if (old == null ? module == null : module == old.module()) {
                continue;
            }
            if (old != null && old.module().equals(module)) { // le serveur a renvoyé tout le rack
                placed[slot] = new Placed(module, old.voice(), old.order());
                continue;
            }
            if (old != null) {
                old.order().cancel();
            }
            placed[slot] = module == null ? null : place(module);
            moved = true;
        }
        return moved;
    }

    private Placed place(RackModule module) {
        SlotVoice voice = new SlotVoice(module.inputs());
        return new Placed(module, voice, new VoiceOrder(module, voice, workshop));
    }

    /** @return ce que la façade montre ; une photo, à redemander */
    public RackStatus status() {
        List<SlotStatus> slots = new ArrayList<>();
        for (Placed module : placed) {
            slots.add(module == null ? SlotStatus.EMPTY : module.order().status());
        }
        return new RackStatus(List.copyOf(slots), level);
    }

    /** @return l'erreur de programme qui a rendu un câblage muet, s'il y en a eu une */
    public Optional<RuntimeException> failure() {
        return Optional.ofNullable(failure);
    }

    /** Abandonne les mesures en cours. Le son peut encore être calculé, sans changement. */
    @Override
    public void close() {
        for (Placed module : placed) {
            if (module != null) {
                module.order().cancel();
            }
        }
    }

    // ---- Fil de calcul ---------------------------------------------------------------------------------------

    /**
     * Calcule les échantillons suivants, 16 bits signés à {@link ModuleVoice#RATE_HZ}. Toujours depuis le même fil.
     *
     * @param count un multiple de {@link #BLOCK}
     */
    public void render(short[] target, int count) {
        if (count % BLOCK != 0) {
            throw new IllegalArgumentException(count + " échantillons ne font pas un nombre entier de blocs");
        }
        for (int at = 0; at < count; at += BLOCK) {
            renderBlock(target, at);
        }
        level = output.level();
    }

    private void renderBlock(short[] target, int offset) {
        Plan next = latest;
        if (next != plan) {
            Wiring before = plan.wiring();
            plan = next;
            try {
                if (next.wiring() != before) {
                    next.wiring().follow(before);
                }
                next.wiring().setLevels(next.levelsV());
            } catch (RuntimeException error) {
                silence(error);
            }
        }
        if (!plan.playing() && output.isSilent()) {
            Arrays.fill(target, offset, offset + BLOCK, (short) 0);
            output.rest();
            return;
        }
        SlotVoice source = processModules() ? plan.output() : null;
        output.plug(source);
        if (source == null) {
            Arrays.fill(line, 0.0);
        } else {
            plan.wiring().copyOutput(source, line);
        }
        output.process(line, plan.volume(), plan.playing(), target, offset);
    }

    /** Dernier rempart : une erreur dans une voix rend le rack muet, elle n'arrête pas les autres racks. */
    private boolean processModules() {
        if (plan.wiring() == broken) {
            return false;
        }
        try {
            plan.wiring().process();
            return true;
        } catch (RuntimeException error) {
            silence(error);
            return false;
        }
    }

    private void silence(RuntimeException error) {
        broken = plan.wiring();
        failure = error;
    }
}
