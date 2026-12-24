package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Connexions d'une feuille logique : ses fils, et ses étiquettes de net qui relient sans fil. C'est la
 * seule façon de les calculer : le compilateur, l'éditeur et l'empreinte voient le même circuit.
 */
public final class LogicWiring {

    private LogicWiring() {
    }

    /** @return les positions de toutes les broches de la feuille, doublons compris */
    public static List<GridPoint> pinPositions(LogicSheet sheet, LogicDesign design) {
        List<GridPoint> pins = new ArrayList<>();
        for (LogicPart part : sheet.parts()) {
            LogicSymbols.pins(part.element(), design).forEach(pin -> pins.add(part.positionOf(pin)));
        }
        return pins;
    }

    /** @return les équipotentielles de la feuille, étiquettes comprises */
    public static NetMap netMap(LogicSheet sheet, LogicDesign design) {
        return netMap(sheet, pinPositions(sheet, design));
    }

    /** Variante pour qui a déjà les positions des broches. */
    static NetMap netMap(LogicSheet sheet, List<GridPoint> pins) {
        Map<String, List<GridPoint>> named = new LinkedHashMap<>();
        for (LogicPart part : sheet.parts()) {
            if (part.element() instanceof LogicElement.Label label) {
                named.computeIfAbsent(label.name(), name -> new ArrayList<>()).add(part.origin());
            }
        }
        return NetMap.of(pins, sheet.wires(), named.values());
    }

    /** @return les étiquettes seules de leur nom : elles ne relient rien à distance */
    public static List<LogicPart> loneLabels(LogicSheet sheet) {
        Map<String, List<LogicPart>> named = new LinkedHashMap<>();
        for (LogicPart part : sheet.parts()) {
            if (part.element() instanceof LogicElement.Label label) {
                named.computeIfAbsent(label.name(), name -> new ArrayList<>()).add(part);
            }
        }
        return named.values().stream().filter(parts -> parts.size() == 1).map(List::getFirst).toList();
    }
}
