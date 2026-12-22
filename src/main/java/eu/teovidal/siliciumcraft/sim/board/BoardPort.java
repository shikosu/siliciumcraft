package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;

/**
 * Entrée ou sortie d'un circuit, à placer sur une face de sa carte.
 *
 * @param name  repère du port dans le schéma
 * @param width largeur en bits, de 1 à 32
 * @param input {@code true} pour une entrée de la carte
 */
public record BoardPort(String name, int width, boolean input) {

    /**
     * Ports d'un plan logique, dans l'ordre du dessin. Une horloge de l'éditeur n'existe pas dans le
     * monde : elle devient une entrée ordinaire, à piloter de l'extérieur.
     */
    public static List<BoardPort> of(LogicDesign design) {
        List<BoardPort> ports = new ArrayList<>();
        for (LogicPart part : design.sheet().parts()) {
            switch (part.element()) {
                case LogicElement.Input input -> ports.add(new BoardPort(part.ref(), input.width(), true));
                case LogicElement.Clock clock -> ports.add(new BoardPort(part.ref(), 1, true));
                case LogicElement.Output output -> ports.add(new BoardPort(part.ref(), output.width(), false));
                case LogicElement.Gate gate -> { }
                case LogicElement.Constant constant -> { }
                case LogicElement.Splitter splitter -> { }
                case LogicElement.Chip chip -> { }
            }
        }
        return ports;
    }
}
