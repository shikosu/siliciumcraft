package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Future;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.engine.VoiceFactory;

/**
 * Commande de la voix d'un module posé, à chaque position de ses potentiomètres. Seule la dernière position compte :
 * en demander une autre interrompt la mesure en cours, et l'ancienne voix joue en attendant.
 */
final class VoiceOrder {

    /**
     * Pas des positions, en fraction de tour : 1/1000. C'est plus fin qu'un geste à la souris, et tous les joueurs
     * mesurent exactement le même circuit.
     */
    static final int STEPS_PER_TURN = 1000;

    private record Made(Seat seat, Optional<AudioReport.Rejected> rejected) {
    }

    private final RackModule module;
    private final SlotVoice slot;
    private final ModuleWorkshop workshop;
    private final List<Integer> drawnSteps;

    // Gardés par le verrou de cet objet, que le fil du son ne prend jamais.
    /** Dernière demande : une fabrication qui n'est pas pour cette liste-là est périmée. */
    private List<Integer> wantedSteps;
    private Future<?> work;

    private volatile SlotStatus status = SlotStatus.EMPTY.whileMeasuring();

    VoiceOrder(RackModule module, SlotVoice slot, ModuleWorkshop workshop) {
        this.module = module;
        this.slot = slot;
        this.workshop = workshop;
        List<Double> drawn = new ArrayList<>();
        for (int pot = 0; pot < module.pots().size(); pot++) {
            drawn.add(module.drawnPosition(pot));
        }
        this.drawnSteps = steps(drawn);
    }

    static List<Integer> steps(List<Double> positions) {
        return positions.stream().map(position -> (int) Math.round(position * STEPS_PER_TURN)).toList();
    }

    SlotStatus status() {
        return status;
    }

    /** Demande la voix pour ces positions, si ce n'est pas déjà la dernière demandée. */
    synchronized void want(List<Integer> steps) {
        if (steps.equals(wantedSteps)) {
            return;
        }
        cancel();
        wantedSteps = steps;
        status = status.whileMeasuring();
        work = workshop.submit(() -> make(steps), !steps.equals(drawnSteps));
    }

    /** Interrompt la fabrication en cours ; ce qu'elle rendrait est ignoré. */
    synchronized void cancel() {
        wantedSteps = null;
        if (work != null) {
            workshop.cancel(work);
            work = null;
        }
    }

    private void make(List<Integer> steps) {
        Made made;
        try {
            made = made(steps);
        } catch (RuntimeException | StackOverflowError unreadable) { // fiche absurde, ou essai interrompu
            made = new Made(Seat.MUTE, Optional.empty());
        }
        synchronized (this) {
            if (steps == wantedSteps) { // la même demande, pas une demande égale
                slot.offer(made.seat());
                status = new SlotStatus(made.seat().sounds(), false, made.rejected());
            }
        }
    }

    private Made made(List<Integer> steps) {
        AudioModule measured = module.module();
        if (!steps.equals(drawnSteps)) {
            List<Double> positions = steps.stream().map(step -> step / (double) STEPS_PER_TURN).toList();
            switch (workshop.measure(module.turned(positions))) {
                case AudioReport.Accepted accepted -> measured = accepted.module();
                case AudioReport.Rejected rejected -> {
                    return new Made(Seat.MUTE, Optional.of(rejected));
                }
            }
        }
        return new Made(new Seat(VoiceFactory.create(measured), slot.inputs()), Optional.empty());
    }
}
