package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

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
 * @param silicon    sous-circuits qui sont des puces de silicium : nom de feuille → finesse de gravure.
 *                   Les autres sont faits de transistors soudés. Ce que contient une puce est gravé avec
 *                   elle, quelles que soient ses propres marques.
 */
public record LogicDesign(LogicSheet sheet, List<LogicSheet> chips, List<GateModel> gateModels,
                          Map<String, Lithography> silicon) {

    public static final LogicDesign EMPTY =
            new LogicDesign(new LogicSheet("", List.of(), List.of()), List.of(), List.of(), Map.of());

    public LogicDesign {
        chips = List.copyOf(chips);
        gateModels = List.copyOf(gateModels);
        silicon = Map.copyOf(silicon);
    }

    // Toute modification passe par ces méthodes : aucune ne perd un champ en route.

    public LogicDesign withSheet(LogicSheet newSheet) {
        return new LogicDesign(newSheet, chips, gateModels, silicon);
    }

    public LogicDesign withChips(List<LogicSheet> newChips) {
        return new LogicDesign(sheet, newChips, gateModels, silicon);
    }

    public LogicDesign withGateModels(List<GateModel> newModels) {
        return new LogicDesign(sheet, chips, newModels, silicon);
    }

    /** @return le même plan, tout en transistors */
    public LogicDesign withoutSilicon() {
        return new LogicDesign(sheet, chips, gateModels, Map.of());
    }

    public Optional<LogicSheet> chip(String name) {
        return chips.stream().filter(chip -> chip.name().equals(name)).findFirst();
    }

    public Optional<GateModel> gateModel(UUID id) {
        return gateModels.stream().filter(model -> model.id().equals(id)).findFirst();
    }

    /** @return les noms des sous-circuits posés sur cette feuille, à tous les niveaux */
    public Set<String> chipsInside(LogicSheet from) {
        Set<String> found = new HashSet<>();
        Deque<LogicSheet> toRead = new ArrayDeque<>(List.of(from));
        while (!toRead.isEmpty()) {
            for (LogicPart part : toRead.pop().parts()) {
                if (part.element() instanceof LogicElement.Chip chip && found.add(chip.sheetName())) {
                    chip(chip.sheetName()).ifPresent(toRead::push);
                }
            }
        }
        return found;
    }

    /** @return le même plan sans les sous-circuits qui ne sont posés nulle part : des brouillons */
    public LogicDesign placedOnly() {
        Set<String> placed = chipsInside(sheet);
        Map<String, Lithography> marks = new HashMap<>(silicon);
        marks.keySet().retainAll(placed);
        return new LogicDesign(sheet, chips.stream().filter(chip -> placed.contains(chip.name())).toList(),
                gateModels, marks);
    }

    /** @return les puces de silicium et tout ce qu'elles contiennent : on ne modifie pas ce qui est gravé */
    public Set<String> etchedChips() {
        Set<String> etched = new HashSet<>();
        for (String name : silicon.keySet()) {
            etched.add(name);
            chip(name).ifPresent(chip -> etched.addAll(chipsInside(chip)));
        }
        return etched;
    }
}
