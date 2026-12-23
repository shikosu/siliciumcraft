package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Schéma électronique prêt à fonctionner sur une carte.
 *
 * @param circuit circuit du joueur, complété par la carte
 * @param ports   broches du schéma
 */
public record CompiledAnalogBoard(BoardCircuit circuit, List<BoardPort> ports) implements CompiledBoard {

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
     * Vérifie le schéma, puis essaie un premier pas de calcul : une carte que le solveur ne sait pas
     * résoudre est refusée avant d'être fabriquée.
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
            new AdaptiveSolver(circuit.circuit().nodeCount(), circuit.circuit().components(), Board.TICK_S)
                    .step(Board.TICK_S, new AdaptiveSolver.StepResult());
        } catch (NonConvergenceException failure) {
            Part part = circuit.origins().get(failure.componentIndex());
            throw new ErcException(new ErcIssue(ErcIssue.Code.NOT_CONVERGED,
                    new GridPoint(part.x(), part.y()), part.ref()));
        } catch (SingularMatrixException failure) {
            throw new ErcException(new ErcIssue(ErcIssue.Code.NUMERICAL, new GridPoint(0, 0), ""));
        }
        return new CompiledAnalogBoard(circuit, BoardPort.of(design));
    }
}
