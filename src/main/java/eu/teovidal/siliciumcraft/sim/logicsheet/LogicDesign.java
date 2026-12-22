package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Plan logique complet, enregistré dans un item. Il se suffit à lui-même : on peut le donner à un
 * autre joueur.
 *
 * <p>Les sous-circuits et les modèles de porte sont rangés à plat, une seule fois chacun. Un
 * additionneur 32 bits ne contient donc qu'une copie de son additionneur complet, pas 32.
 *
 * @param sheet      feuille principale
 * @param chips      feuilles des sous-circuits, à tous les niveaux de hiérarchie
 * @param gateModels portes inventées utilisées
 */
public record LogicDesign(LogicSheet sheet, List<LogicSheet> chips, List<GateModel> gateModels) {

    public static final LogicDesign EMPTY =
            new LogicDesign(new LogicSheet("", List.of(), List.of()), List.of(), List.of());

    public LogicDesign {
        chips = List.copyOf(chips);
        gateModels = List.copyOf(gateModels);
    }

    public LogicDesign withSheet(LogicSheet newSheet) {
        return new LogicDesign(newSheet, chips, gateModels);
    }

    public Optional<LogicSheet> chip(String name) {
        return chips.stream().filter(chip -> chip.name().equals(name)).findFirst();
    }

    public Optional<GateModel> gateModel(UUID id) {
        return gateModels.stream().filter(model -> model.id().equals(id)).findFirst();
    }
}
