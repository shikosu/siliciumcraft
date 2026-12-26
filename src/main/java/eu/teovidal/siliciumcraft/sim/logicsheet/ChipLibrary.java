package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.logic.NetlistCompiler;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * Importe le circuit d'un plan dans un autre : la feuille principale importée devient une puce, et
 * ses puces et modèles de porte rejoignent la bibliothèque sans doublon. Deux puces de même nom et
 * de contenu différent : la nouvelle est renommée (« ALU » → « ALU_2 ») partout où elle sert.
 */
public final class ChipLibrary {

    /**
     * @param design   le plan complété ; la puce n'est pas encore posée sur sa feuille
     * @param chipName nom donné à la puce importée
     */
    public record Import(LogicDesign design, String chipName) {
    }

    private final LogicDesign imported;
    /** Bibliothèque en cours de construction, par nom. */
    private final Map<String, LogicSheet> chips = new LinkedHashMap<>();
    /** Nom d'une puce importée → nom qu'elle porte dans le résultat. */
    private final Map<String, String> renamed = new HashMap<>();
    private final Set<String> open = new HashSet<>();
    /** Puces de silicium du résultat, et feuilles qu'on ne peut plus modifier. */
    private final Map<String, Lithography> silicon;
    private final Set<String> etched;
    /** Gravure de la feuille importée ; {@code null} pour un plan en transistors. */
    private final Lithography tier;
    /** Les feuilles gravées du plan importé. */
    private final Set<String> importedEtched;

    private ChipLibrary(LogicDesign target, LogicDesign imported, Lithography tier) {
        this.imported = imported;
        this.tier = tier;
        this.silicon = new HashMap<>(target.silicon());
        this.etched = target.etchedChips();
        this.importedEtched = imported.etchedChips();
        target.chips().forEach(chip -> chips.put(chip.name(), chip));
    }

    /**
     * Ajoute à un plan les sous-circuits et les portes dont des pièces venues d'ailleurs ont besoin.
     *
     * @param target   plan d'arrivée
     * @param fragment plan d'origine, dont la feuille principale ne porte que les pièces à coller
     * @param samePlan vrai si les deux sont le même plan : un sous-circuit du même nom y est repris tel
     *                 quel
     * @return le plan complété, et les pièces désignant les noms définitifs ; la feuille de {@code target}
     *         n'est pas modifiée
     * @throws ErcException sous-circuit introuvable, porte contradictoire ou récursion
     */
    static Adoption adopt(LogicDesign target, LogicDesign fragment, boolean samePlan) {
        ChipLibrary library = new ChipLibrary(target, fragment, null);
        if (samePlan) {
            target.chips().forEach(chip -> library.renamed.put(chip.name(), chip.name()));
        }
        List<LogicPart> parts = fragment.sheet().parts().stream().map(part ->
                part.element() instanceof LogicElement.Chip chip ? new LogicPart(new LogicElement.Chip(
                        library.resolve(chip.sheetName()), chip.repeat()), part.x(), part.y(), part.orientation(),
                        part.ref()) : part).toList();
        Map<String, Integer> heights = new HashMap<>();
        library.chips.keySet().forEach(chip -> library.height(chip, heights));
        return new Adoption(new LogicDesign(target.sheet(), List.copyOf(library.chips.values()),
                mergeModels(target, fragment), library.silicon), parts);
    }

    record Adoption(LogicDesign design, List<LogicPart> parts) {
    }

    /**
     * Importe un plan : un sous-circuit en transistors, modifiable.
     *
     * @throws ErcException comme {@link #importSilicon}
     */
    public static Import importChip(LogicDesign target, LogicDesign imported) {
        return importSheet(target, imported, null);
    }

    /**
     * Importe une puce de silicium : elle et ce qu'elle contient ne sont plus modifiables. Son horloge
     * devient une entrée, à relier à celle de la carte.
     *
     * @throws ErcException si l'import est impossible : feuille sans nom, horloge, récursion, puce
     *                      introuvable, porte contradictoire ou plan trop grand
     */
    public static Import importSilicon(LogicDesign target, LogicDesign imported, Lithography tier) {
        return importSheet(target, imported, Objects.requireNonNull(tier, "tier"));
    }

    private static Import importSheet(LogicDesign target, LogicDesign source, Lithography tier) {
        LogicDesign imported = source.placedOnly(); // un brouillon jamais posé ne fait pas partie de la puce
        LogicSheet main = imported.sheet();
        if (main.name().isBlank() || !LogicValidator.isValidName(main.name())) {
            throw failure(Code.BAD_NAME, main.name());
        }
        if (imported.chips().size() > LogicLimits.MAX_CHIPS) {
            throw failure(Code.TOO_LARGE, main.name());
        }
        ChipLibrary library = new ChipLibrary(target, imported, tier);
        imported.chips().forEach(chip -> library.resolve(chip.name()));
        LogicSheet inputsOnly = tier == null ? main : main.withClocksAsInputs();
        String name = library.place(library.rewrite(inputsOnly), tier, tier != null);
        List<GateModel> models = mergeModels(target, imported);
        if (library.chips.size() > LogicLimits.MAX_CHIPS
                || models.size() > LogicLimits.MAX_GATE_MODELS) {
            throw failure(Code.TOO_LARGE, name);
        }
        Map<String, Integer> heights = new HashMap<>();
        library.chips.keySet().forEach(chip -> library.height(chip, heights));
        return new Import(new LogicDesign(target.sheet(), List.copyOf(library.chips.values()), models,
                library.silicon), name);
    }

    private static List<GateModel> mergeModels(LogicDesign target, LogicDesign imported) {
        List<GateModel> models = new ArrayList<>(target.gateModels());
        for (GateModel model : imported.gateModels()) {
            GateModel known = models.stream().filter(m -> m.id().equals(model.id()))
                    .findFirst().orElse(null);
            if (known == null) {
                models.add(model);
            } else if (!known.isSameGate(model)) {
                throw failure(Code.BAD_VALUE, model.name());
            }
        }
        return models;
    }

    /** Ajoute une puce importée, après celles qu'elle contient. @return son nom définitif */
    private String resolve(String chipName) {
        String done = renamed.get(chipName);
        if (done != null) {
            return done;
        }
        LogicSheet chip = imported.chip(chipName)
                .orElseThrow(() -> failure(Code.UNKNOWN_KIND, chipName));
        if (!open.add(chipName)) {
            throw failure(Code.BAD_CIRCUIT, chipName);
        }
        // Dans une puce, tout est gravé d'un bloc : les marques de ce qu'elle contient ne comptent plus.
        String name = tier != null ? place(rewrite(chip), null, true)
                : place(rewrite(chip), imported.silicon().get(chipName), importedEtched.contains(chipName));
        open.remove(chipName);
        renamed.put(chipName, name);
        return name;
    }

    /** @return la feuille, dont les puces portent leur nom définitif */
    private LogicSheet rewrite(LogicSheet sheet) {
        return sheet.withParts(sheet.parts().stream().map(part -> switch (part.element()) {
            case LogicElement.Chip chip -> new LogicPart(new LogicElement.Chip(resolve(chip.sheetName()), chip.repeat()),
                    part.x(), part.y(), part.orientation(), part.ref());
            // Dans une puce, une horloge serait une source cachée : voir LogicValidator.
            case LogicElement.Clock clock ->
                    throw failure(Code.BAD_VALUE, sheet.name() + " : " + part.ref());
            default -> part;
        }).toList());
    }

    /**
     * Range la feuille sous son nom, ou sous « nom_2 », « nom_3 »… s'il est pris par une autre. Un même
     * dessin en transistors et en silicium donne deux feuilles : modifier la première ne doit pas changer
     * la seconde.
     */
    private String place(LogicSheet sheet, Lithography chipTier, boolean isEtched) {
        for (int i = 1; ; i++) {
            String suffix = i == 1 ? "" : "_" + i;
            int kept = Math.min(sheet.name().length(), LogicLimits.MAX_NAME_LENGTH - suffix.length());
            String name = sheet.name().substring(0, kept) + suffix;
            LogicSheet candidate = sheet.withName(name);
            LogicSheet known = chips.putIfAbsent(name, candidate);
            if (known == null) {
                if (chipTier != null) {
                    silicon.put(name, chipTier);
                }
                if (isEtched) {
                    etched.add(name);
                }
                return name;
            }
            if (known.equals(candidate) && silicon.get(name) == chipTier && etched.contains(name) == isEtched) {
                return name;
            }
        }
    }

    /** Nombre de niveaux d'une puce ; refuse la récursion et la hiérarchie trop profonde. */
    private int height(String chipName, Map<String, Integer> heights) {
        Integer known = heights.get(chipName);
        if (known != null) {
            if (known == 0) {
                throw failure(Code.BAD_CIRCUIT, chipName); // en cours de visite : récursion
            }
            return known;
        }
        heights.put(chipName, 0);
        int below = 0;
        LogicSheet sheet = chips.get(chipName);
        for (LogicPart part : sheet.parts()) {
            if (part.element() instanceof LogicElement.Chip child && chips.containsKey(child.sheetName())) {
                below = Math.max(below, height(child.sheetName(), heights));
            }
        }
        // La feuille principale compte aussi pour un niveau.
        if (below + 1 >= NetlistCompiler.MAX_DEPTH) {
            throw failure(Code.TOO_LARGE, chipName);
        }
        heights.put(chipName, below + 1);
        return below + 1;
    }

    private static ErcException failure(Code code, String detail) {
        return new ErcException(new ErcIssue(code, new GridPoint(0, 0), detail));
    }
}
