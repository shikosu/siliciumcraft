package eu.teovidal.siliciumcraft.sim.curves;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Retient ce qui se déduit d'un schéma tant que c'est le même. L'écran redemande ses choix à chaque image, pour les
 * couleurs et les noms, alors que chercher les équipotentielles d'une grande feuille prend un quart de milliseconde.
 *
 * <p>Un schéma est immuable : le même objet a toujours les mêmes composants, fils et sondes.
 */
final class SheetMemory {

    private SchematicDesign design;
    private List<Stimulus> inputs;
    private List<Stimulus> variables;
    private Stimulus source;
    private Optional<GridPoint> away;

    private void open(SchematicDesign wanted) {
        if (wanted != design) {
            design = wanted;
            inputs = null;
            variables = null;
            source = null;
        }
    }

    /** @return {@link Stimulus#inputs} */
    List<Stimulus> inputs(SchematicDesign wanted) {
        open(wanted);
        if (inputs == null) {
            inputs = Stimulus.inputs(wanted);
        }
        return inputs;
    }

    /** @return {@link Stimulus#variables} */
    List<Stimulus> variables(SchematicDesign wanted) {
        open(wanted);
        if (variables == null) {
            variables = Stimulus.variables(wanted);
        }
        return variables;
    }

    /** @return {@link Choices#probeAwayFrom} */
    Optional<GridPoint> probeAwayFrom(Stimulus from, SchematicDesign wanted) {
        open(wanted);
        if (!from.equals(source)) {
            source = from;
            away = Choices.probeAwayFrom(from, wanted);
        }
        return away;
    }
}
