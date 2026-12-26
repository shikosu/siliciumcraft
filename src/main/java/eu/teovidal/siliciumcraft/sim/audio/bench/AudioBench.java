package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/**
 * Banc de test des modules de synthé (voir {@code docs/15-AUDIO.md} §6). Les jacks du schéma disent quel module le
 * joueur a voulu faire ; le banc le monte sur une vraie carte ±12 V, vérifie sa fonction et mesure ses défauts.
 *
 * <p>Le calcul est pur et déterministe. Il dure de quelques dixièmes de seconde à quelques secondes, et son travail est
 * plafonné ({@link WorkBudget#MAX_WORK_NS}) : dans le jeu, il s'exécute sur un fil dédié.
 */
public final class AudioBench {

    /** Largeurs de bus d'un convertisseur, en bits. */
    private static final List<Integer> BUS_WIDTHS = List.of(8, 16);

    private AudioBench() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Teste un module.
     *
     * @param design schéma accepté par {@code DesignValidator}
     * @return le module et ses mesures, ou la raison du refus
     * @throws java.util.concurrent.CancellationException si le fil est interrompu
     */
    public static AudioReport test(SchematicDesign design) {
        if (Technology.of(design) != Technology.AUDIO) {
            return new AudioReport.Rejected(Reason.NOT_AUDIO, List.of());
        }
        for (Part part : design.parts()) {
            if (SensorParts.isSensor(part.kind())) {
                return new AudioReport.Rejected(Reason.SENSOR, List.of(part.ref()));
            }
        }
        TestBoard board = null;
        try {
            board = TestBoard.mount(design);
            return new AudioReport.Accepted(measure(board), board.budget().steps());
        } catch (RejectedException rejected) {
            return rejected.report();
        } catch (ErcException invalid) {
            return new AudioReport.Rejected(switch (invalid.issue().code()) {
                case NO_GROUND -> Reason.NO_GROUND;
                case NO_HEATER -> Reason.TUBE;
                case TOO_LARGE -> Reason.TOO_LARGE;
                default -> Reason.SHORT_CIRCUIT; // SHORTED_PORTS, seul autre défaut trouvé par forBoard
            }, List.of(invalid.issue().detail()));
        } catch (SingularMatrixException noSolution) {
            return new AudioReport.Rejected(switch (noSolution.kind()) {
                case FLOATING_NODES -> Reason.FLOATING_PART;
                case VOLTAGE_SOURCE_LOOP -> Reason.SHORT_CIRCUIT;
                case NUMERICAL -> Reason.BAD_SCALE;
            }, List.of());
        } catch (NonConvergenceException notConverged) {
            return new AudioReport.Rejected(Reason.NOT_CONVERGED,
                    board == null ? List.of() : board.culprit(notConverged).stream().toList());
        }
    }

    /** Les jacks désignent le module ; filtre et ampli commandé, qui ont les mêmes, sont départagés plus loin. */
    static AudioModule measure(TestBoard board) {
        List<JackSignal> inputs = board.inputs();
        JackSignal output = board.outputSignal();
        if (board.bitCount() > 0) {
            if (!inputs.isEmpty() || output != JackSignal.PITCH && output != JackSignal.CONTROL) {
                throw unknownJacks(board);
            }
            if (!BUS_WIDTHS.contains(board.bitCount())) {
                throw new RejectedException(Reason.BUS_WIDTH, Integer.toString(board.bitCount()));
            }
            return new ConverterBench(board).measure();
        }
        if (output == JackSignal.AUDIO && (inputs.isEmpty() || inputs.equals(List.of(JackSignal.PITCH)))) {
            return new OscillatorBench(board).measure();
        }
        if (output == JackSignal.AUDIO && inputs.contains(JackSignal.AUDIO) && !inputs.contains(JackSignal.GATE)
                && inputs.size() <= 2) {
            return new SoundPathBench(board).measure();
        }
        if (output == JackSignal.CONTROL && inputs.equals(List.of(JackSignal.GATE))) {
            return new EnvelopeBench(board).measure();
        }
        if (output == JackSignal.AUDIO && inputs.contains(JackSignal.GATE) && !inputs.contains(JackSignal.AUDIO)) {
            return new PercussionBench(board).measure();
        }
        throw unknownJacks(board);
    }

    private static RejectedException unknownJacks(TestBoard board) {
        List<String> inputs = new ArrayList<>(board.inputs().stream().map(JackSignal::name).toList());
        if (board.bitCount() > 0) {
            inputs.add("BUS");
        }
        return new RejectedException(Reason.UNKNOWN_JACKS, String.join(", ", inputs), board.outputSignal().name());
    }
}
