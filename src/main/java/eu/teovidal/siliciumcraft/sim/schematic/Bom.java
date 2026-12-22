package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToIntFunction;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Nomenclature d'un circuit : combien de composants de chaque type. Les valeurs (ohms, farads) n'y
 * figurent pas : elles ne changent pas l'item à fournir.
 *
 * @param counts nombre de composants par identifiant de type, trié par identifiant
 */
public record Bom(Map<String, Integer> counts) {

    /** Nombre maximal de types différents : borne la sauvegarde et le paquet. */
    public static final int MAX_KINDS = 32;

    /** Quantité maximale d'un type, pour une carte entière. */
    public static final int MAX_COUNT = 10_000_000;

    public static final Bom EMPTY = new Bom(Map.of());

    public Bom {
        counts = Collections.unmodifiableMap(new TreeMap<>(counts));
        if (counts.size() > MAX_KINDS || counts.values().stream()
                .anyMatch(count -> count < 1 || count > MAX_COUNT)) {
            throw new IllegalArgumentException("Nomenclature hors limites : " + counts);
        }
    }

    /**
     * Nomenclature d'un plan logique : celles de ses portes, multipliées à travers la hiérarchie.
     *
     * @throws ErcException si une porte n'a pas de nomenclature, ou si une puce se contient elle-même
     */
    public static Bom of(LogicDesign design) {
        return new Bom(countParts(design, design.sheet(), new HashMap<>()));
    }

    /** @param known puces déjà comptées ; {@code null} pour celles en cours de comptage */
    private static Map<String, Integer> countParts(LogicDesign design, LogicSheet sheet,
                                                   Map<String, Map<String, Integer>> known) {
        Map<String, Integer> counts = new TreeMap<>();
        for (LogicPart part : sheet.parts()) {
            Map<String, Integer> inside = switch (part.element()) {
                case LogicElement.Gate gate -> design.gateModel(gate.modelId())
                        .orElseThrow(() -> refused(ErcIssue.Code.UNKNOWN_KIND, part)).bom().counts();
                case LogicElement.Chip chip -> countChip(design, part, chip.sheetName(), known);
                case LogicElement.Input input -> Map.of();
                case LogicElement.Output output -> Map.of();
                case LogicElement.Constant constant -> Map.of();
                case LogicElement.Clock clock -> Map.of();
                case LogicElement.Splitter splitter -> Map.of();
            };
            if (inside.isEmpty() && part.element() instanceof LogicElement.Gate) {
                throw refused(ErcIssue.Code.NO_BOM, part);
            }
            inside.forEach((kind, count) -> counts.merge(kind, count,
                    (a, b) -> Math.min(MAX_COUNT, a + b))); // 2 × 10⁷ tient dans un int
        }
        return counts;
    }

    private static Map<String, Integer> countChip(LogicDesign design, LogicPart part, String name,
                                                  Map<String, Map<String, Integer>> known) {
        if (known.containsKey(name)) {
            if (known.get(name) == null) {
                throw refused(ErcIssue.Code.BAD_CIRCUIT, part);
            }
            return known.get(name);
        }
        known.put(name, null);
        LogicSheet chip = design.chip(name).orElseThrow(() -> refused(ErcIssue.Code.UNKNOWN_KIND, part));
        Map<String, Integer> counts = countParts(design, chip, known);
        known.put(name, counts);
        return counts;
    }

    private static ErcException refused(ErcIssue.Code code, LogicPart part) {
        return new ErcException(new ErcIssue(code, part.origin(), part.ref()));
    }

    /**
     * Seuls les composants du circuit comptent : masse, VCC, broches, générateurs et ampèremètre
     * sont des instruments du banc.
     */
    public static Bom of(SchematicDesign design) {
        Map<String, Integer> counts = new TreeMap<>();
        design.parts().stream().filter(Bom::isCounted)
                .forEach(part -> counts.merge(part.kind(), 1, Integer::sum));
        return new Bom(counts);
    }

    public boolean isEmpty() {
        return counts.isEmpty();
    }

    /**
     * @param design    le schéma dont vient cette nomenclature, pour désigner les composants
     * @param available nombre d'exemplaires possédés d'un type
     * @return un défaut {@code MISSING_PARTS} par type manquant ; son détail, sans mot à traduire,
     *         est de la forme « M1, M3 : 0/2 »
     */
    public List<ErcIssue> missing(SchematicDesign design, ToIntFunction<String> available) {
        List<ErcIssue> issues = new ArrayList<>();
        counts.forEach((kind, needed) -> {
            int owned = available.applyAsInt(kind);
            if (owned >= needed) {
                return;
            }
            List<Part> parts = design.parts().stream().filter(part -> part.kind().equals(kind)).toList();
            String refs = String.join(", ", parts.stream().map(Part::ref).toList());
            String tally = " : " + owned + "/" + needed;
            // Trop de repères : on les coupe, mais le compte reste entier.
            int room = SchematicLimits.MAX_DETAIL_LENGTH - tally.length();
            if (refs.length() > room) {
                refs = refs.substring(0, room - 1) + "…";
            }
            issues.add(new ErcIssue(ErcIssue.Code.MISSING_PARTS,
                    new GridPoint(parts.getFirst().x(), parts.getFirst().y()), refs + tally));
        });
        return issues;
    }

    private static boolean isCounted(Part part) {
        return ComponentCatalog.find(part.kind())
                .filter(kind -> kind.role() == ComponentKind.Role.CIRCUIT)
                .isPresent();
    }
}
