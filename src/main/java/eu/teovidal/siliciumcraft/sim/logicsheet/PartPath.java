package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Chemin d'une pièce à travers la hiérarchie, tel que le joueur le lit : « U3 › U7 » est la pièce U7 du
 * sous-circuit posé en U3. Les défauts sont placés sur la première pièce du chemin, celle de la feuille
 * affichée.
 */
public final class PartPath {

    private static final String SEPARATOR = " › ";

    private PartPath() {
    }

    /**
     * @param flatName nom aplati d'un élément de la netlist : « U7 », « IC3[2]/U7 », « Y[4] »
     * @return le même chemin, écrit pour le joueur
     */
    public static String readable(String flatName) {
        return flatName.replace("/", SEPARATOR);
    }

    /** @return la position, sur la feuille principale, de la pièce qui contient cet élément */
    public static GridPoint position(LogicDesign design, String flatName) {
        String top = flatName.split("[/\\[]", 2)[0];
        return design.sheet().parts().stream().filter(part -> part.ref().equals(top)).findFirst()
                .map(LogicPart::origin).orElse(new GridPoint(0, 0));
    }

    /**
     * Défaut sur un élément désigné par son nom aplati.
     *
     * @param extra précision propre au défaut, peut-être vide
     */
    public static ErcIssue issue(LogicDesign design, ErcIssue.Code code, String flatName, String extra) {
        if (flatName.contains("/")) {
            return new ErcIssue(code, position(design, flatName), extra, readable(flatName));
        }
        // Une pièce de la feuille affichée : son repère suffit.
        return new ErcIssue(code, position(design, flatName),
                extra.isEmpty() ? flatName : flatName + " : " + extra);
    }

    /** @return les repères à suivre depuis la feuille principale pour atteindre ce sous-circuit */
    static Optional<List<LogicPart>> instanceOf(LogicDesign design, String chipName) {
        return search(design, design.sheet(), chipName, new HashSet<>());
    }

    private static Optional<List<LogicPart>> search(LogicDesign design, LogicSheet sheet, String target,
                                                    Set<String> seen) {
        for (LogicPart part : sheet.parts()) {
            if (!(part.element() instanceof LogicElement.Chip chip)) {
                continue;
            }
            if (chip.sheetName().equals(target)) {
                return Optional.of(new ArrayList<>(List.of(part)));
            }
            Optional<LogicSheet> child = seen.add(chip.sheetName()) ? design.chip(chip.sheetName()) : Optional.empty();
            if (child.isPresent()) {
                Optional<List<LogicPart>> below = search(design, child.get(), target, seen);
                if (below.isPresent()) {
                    below.get().addFirst(part);
                    return below;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Ramène un défaut trouvé sur la feuille d'un sous-circuit à la pièce de la feuille principale qui le
     * contient. Un sous-circuit posé nulle part reste désigné par son nom.
     */
    static ErcIssue inChip(LogicDesign design, LogicSheet chip, ErcIssue inside) {
        return locate(chip, instanceOf(design, chip.name()), inside, partAt(design, chip, inside.at()));
    }

    /**
     * Comme {@link #inChip}, pour les défauts d'un même contrôle : l'instance n'est cherchée qu'une fois, et
     * la pièce en cause seulement par son repère ou son origine. Chercher aussi parmi les broches de toutes
     * les pièces, pour chaque défaut, prenait des secondes sur un plan fait exprès.
     */
    static List<ErcIssue> allInChip(LogicDesign design, LogicSheet chip, List<ErcIssue> inside) {
        if (inside.isEmpty()) {
            return List.of();
        }
        Optional<List<LogicPart>> instance = instanceOf(design, chip.name());
        return inside.stream().map(issue -> locate(chip, instance, issue, chip.parts().stream()
                .filter(part -> part.origin().equals(issue.at())).findFirst())).toList();
    }

    /** @param culprit la pièce en cause si le détail n'en donne pas le repère */
    private static ErcIssue locate(LogicSheet chip, Optional<List<LogicPart>> instance, ErcIssue inside,
                                   Optional<LogicPart> culprit) {
        if (instance.isEmpty()) {
            return new ErcIssue(inside.code(), new GridPoint(0, 0), chip.name() + " : " + inside.detail(),
                    inside.path());
        }
        List<String> refs = new ArrayList<>(instance.get().stream().map(LogicPart::ref).toList());
        // Le détail est souvent déjà le repère en cause ; sinon, la position le désigne.
        chip.parts().stream().filter(part -> part.ref().equals(inside.detail())).findFirst()
                .or(() -> culprit).ifPresent(part -> refs.add(part.ref()));
        return new ErcIssue(inside.code(), instance.get().getFirst().origin(), inside.detail(),
                String.join(SEPARATOR, refs));
    }

    /** @return la pièce dont l'origine ou une broche est en ce point */
    private static Optional<LogicPart> partAt(LogicDesign design, LogicSheet sheet, GridPoint at) {
        return sheet.parts().stream().filter(part -> part.origin().equals(at))
                .findFirst().or(() -> sheet.parts().stream()
                        .filter(part -> LogicSymbols.pins(part.element(), design).stream()
                                .anyMatch(pin -> part.positionOf(pin).equals(at)))
                        .findFirst());
    }
}
