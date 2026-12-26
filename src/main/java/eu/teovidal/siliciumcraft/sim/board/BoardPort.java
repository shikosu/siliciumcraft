package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Entrée ou sortie d'un circuit, à placer sur une face de sa carte.
 *
 * @param name  repère du port dans le schéma
 * @param width largeur en bits, de 1 à 32
 * @param input {@code true} pour une entrée de la carte
 */
public record BoardPort(String name, int width, boolean input) {

    /**
     * Ports d'un plan logique, dans l'ordre du dessin. Une horloge de test n'existe pas dans le monde :
     * elle devient une entrée ordinaire, à piloter de l'extérieur. Un quartz, lui, est sur la carte.
     */
    public static List<BoardPort> of(LogicDesign design) {
        List<BoardPort> ports = new ArrayList<>();
        for (LogicPart part : design.sheet().parts()) {
            switch (part.element()) {
                case LogicElement.Input input -> ports.add(new BoardPort(part.ref(), input.width(), true));
                case LogicElement.Clock clock -> {
                    if (!clock.quartz()) {
                        ports.add(new BoardPort(part.ref(), 1, true));
                    }
                }
                case LogicElement.Output output -> ports.add(new BoardPort(part.ref(), output.width(), false));
                case LogicElement.Gate gate -> { }
                case LogicElement.Constant constant -> { }
                case LogicElement.Splitter splitter -> { }
                case LogicElement.Slicer slicer -> { }
                case LogicElement.Label label -> { }
                case LogicElement.Chip chip -> { }
            }
        }
        return ports;
    }

    /**
     * Broches d'un schéma électronique : une par nom, même si l'étiquette est posée plusieurs fois. Une sortie
     * est numérisée sur 8 conducteurs dès qu'une de ses étiquettes le demande.
     */
    public static List<BoardPort> of(SchematicDesign design) {
        Map<String, BoardPort> ports = new LinkedHashMap<>();
        for (Part part : design.parts()) {
            ComponentCatalog.find(part.kind()).map(ComponentKind::role)
                    .filter(role -> role == ComponentKind.Role.INPUT || role == ComponentKind.Role.OUTPUT)
                    .ifPresent(role -> {
                        boolean input = role == ComponentKind.Role.INPUT;
                        int width = !input && part.value(ComponentCatalog.ADC) >= 0.5 ? ComponentCatalog.ADC_BITS : 1;
                        ports.merge(part.ref(), new BoardPort(part.ref(), width, input),
                                (first, next) -> next.width() > first.width() && next.input() == first.input()
                                        ? next : first);
                    });
        }
        return List.copyOf(ports.values());
    }
}
