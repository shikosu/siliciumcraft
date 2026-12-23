package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Schéma électronique prêt à fonctionner sur une carte.
 *
 * @param circuit circuit du joueur, complété par la carte
 * @param ports   broches du schéma
 */
public record CompiledAnalogBoard(BoardCircuit circuit, List<BoardPort> ports) implements CompiledBoard {

    /** Longueur maximale d'un essai, en pas de calcul. */
    private static final int TRIAL_STEPS = 200;

    public CompiledAnalogBoard {
        ports = List.copyOf(ports);
    }

    @Override
    public AnalogBoard start(Pinout pinout) {
        return new AnalogBoard(circuit, ports, pinout, System::nanoTime);
    }

    @Override
    public AnalogBoard resume(Pinout pinout, BoardState state) {
        if (state instanceof BoardState.Analog analog) {
            return new AnalogBoard(circuit, ports, pinout, System::nanoTime, analog);
        }
        throw new IllegalArgumentException("Ce n'est pas l'état d'une carte analogique");
    }

    /**
     * Vérifie le schéma, puis l'essaie sous tension : une carte que le solveur ne sait pas résoudre est
     * refusée avant d'être fabriquée.
     *
     * @throws ErcException si le schéma ne peut pas devenir une carte
     */
    static CompiledAnalogBoard compile(SchematicDesign design) {
        List<ErcIssue> issues = DesignValidator.validate(design);
        if (!issues.isEmpty()) {
            throw new ErcException(issues.getFirst());
        }
        BoardCircuit circuit = CircuitExtractor.forBoard(design);
        try {
            tryOut(circuit);
        } catch (NonConvergenceException | SingularMatrixException failure) {
            throw new ErcException(circuit.explain(failure));
        }
        return new CompiledAnalogBoard(circuit, BoardPort.of(design));
    }

    /** Mise sous tension avec toutes les entrées à 0, puis à 1. Les tubes sont essayés chauds. */
    private static void tryOut(BoardCircuit circuit) {
        AdaptiveSolver solver = new AdaptiveSolver(circuit.circuit().nodeCount(),
                circuit.circuit().components(), Board.TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        BoardSupply supply = circuit.supply();
        circuit.supplyIndex().ifPresent(index -> solver.replace(index, new VoltageSource(
                ((VoltageSource) circuit.circuit().components().get(index)).plus(), Node.GROUND,
                supply.nominalV())));
        List<Component> components = circuit.circuit().components();
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof Triode || components.get(i) instanceof VacuumDiode) {
                solver.replace(i, ((EvolvingComponent) components.get(i)).withMemory(List.of(1.0))
                        .powered(supply.heaterV(supply.nominalV())));
            }
        }
        for (double inputV : new double[] {0.0, supply.signalV(supply.nominalV())}) {
            for (int index : circuit.inputs().values()) {
                Node node = ((Resistor) circuit.circuit().components().get(index)).a();
                solver.replace(index, BoardCircuit.driving(node));
                solver.replace(index + 1, BoardCircuit.drive(node, inputV));
            }
            double doneS = 0.0;
            for (int step = 0; step < TRIAL_STEPS && doneS < Board.TICK_S; step++) {
                doneS += solver.step(Board.TICK_S, result);
            }
        }
    }
}
