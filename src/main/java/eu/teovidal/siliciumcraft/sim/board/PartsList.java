package eu.teovidal.siliciumcraft.sim.board;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;

/**
 * Tout ce qu'il faut souder sur une carte.
 *
 * @param discrete      composants discrets, par type
 * @param chips         puces de silicium, une ligne par puce différente, dans un ordre stable
 * @param discreteGates portes faites de transistors discrets
 */
public record PartsList(Bom discrete, List<Chips> chips, int discreteGates) {

    public static final PartsList EMPTY = new PartsList(Bom.EMPTY, List.of(), 0);

    /** Type d'un oscillateur à quartz dans la nomenclature ; c'est aussi l'identifiant de son item. */
    public static final String QUARTZ_KIND = "quartz_crystal";

    /**
     * Des puces identiques.
     *
     * @param key   ce qu'elles doivent être, exactement
     * @param name  leur nom dans le plan
     * @param count leur nombre
     * @param pins  broches de leur boîtier, alimentation comprise
     */
    public record Chips(ChipKey key, String name, int count, int pins) {

        /** @return les mêmes puces, en un autre nombre */
        public Chips withCount(int newCount) {
            return new Chips(key, name, newCount, pins);
        }
    }

    private static final Comparator<ChipKey> KEY_ORDER =
            Comparator.comparing(ChipKey::tier).thenComparing(ChipKey::fingerprint);

    public PartsList {
        chips = List.copyOf(chips);
    }

    public static PartsList of(SchematicDesign design) {
        return new PartsList(Bom.of(design), List.of(), 0);
    }

    /**
     * Les nomenclatures des portes, multipliées à travers la hiérarchie. Une puce de silicium compte pour
     * une pièce, quoi qu'elle contienne.
     *
     * @throws ErcException si une porte n'a pas de nomenclature, ou si un sous-circuit se contient lui-même
     */
    public static PartsList of(LogicDesign design) {
        Count count = new Counter(design).count(design.sheet());
        return new PartsList(new Bom(count.parts), List.copyOf(count.chips.values()), count.gates);
    }

    public boolean isEmpty() {
        return total() == 0;
    }

    /** @return nombre total de pièces à souder */
    public int total() {
        return discrete.counts().values().stream().mapToInt(Integer::intValue).sum()
                + chips.stream().mapToInt(Chips::count).sum();
    }

    /** Pièces d'une feuille et de ce qu'elle contient. */
    private static final class Count {
        private final Map<String, Integer> parts = new TreeMap<>();
        private final Map<ChipKey, Chips> chips = new TreeMap<>(KEY_ORDER);
        private int gates;

        /** Ajoute {@code copies} fois le contenu d'un sous-circuit. */
        private void add(Count inside, int copies) {
            inside.parts.forEach((kind, count) -> add(kind, times(count, copies)));
            inside.chips.values().forEach(chip ->
                    add(chip.withCount(times(chip.count(), copies))));
            gates = capped(gates, times(inside.gates, copies));
        }

        /** Nombre de copies hors bornes : plafonné, ce n'est pas ici qu'on le refuse. */
        private static int times(int count, int copies) {
            return (int) Math.clamp((long) count * copies, 0, Bom.MAX_COUNT);
        }

        private void add(String kind, int count) {
            parts.merge(kind, count, Count::capped);
        }

        private void add(Chips more) {
            chips.merge(more.key(), more, (a, b) -> a.withCount(capped(a.count(), b.count())));
        }

        private static int capped(int a, int b) {
            return Math.min(Bom.MAX_COUNT, a + b); // 2 × 10⁷ tient dans un int
        }
    }

    private static final class Counter {
        private final LogicDesign design;
        /** Sous-circuits déjà comptés ; {@code null} pour ceux en cours de comptage. */
        private final Map<String, Count> known = new HashMap<>();

        private final Map<String, String> fingerprints = new HashMap<>();

        private Counter(LogicDesign design) {
            this.design = design;
        }

        private Count count(LogicSheet sheet) {
            Count total = new Count();
            for (LogicPart part : sheet.parts()) {
                switch (part.element()) {
                    case LogicElement.Gate gate -> {
                        Bom bom = design.gateModel(gate.modelId())
                                .orElseThrow(() -> refused(ErcIssue.Code.UNKNOWN_KIND, part)).bom();
                        if (bom.isEmpty()) {
                            throw refused(ErcIssue.Code.NO_BOM, part);
                        }
                        int copies = gate.repeat().copies();
                        bom.counts().forEach((kind, count) -> total.add(kind, Count.times(count, copies)));
                        total.gates = Count.capped(total.gates, copies);
                    }
                    case LogicElement.Chip chip -> total.add(count(part, chip.sheetName()), chip.repeat().copies());
                    case LogicElement.Input input -> { }
                    case LogicElement.Output output -> { }
                    case LogicElement.Constant constant -> { }
                    case LogicElement.Clock clock -> {
                        if (clock.quartz()) {
                            total.add(QUARTZ_KIND, 1);
                        }
                    }
                    case LogicElement.Splitter splitter -> { }
                    case LogicElement.Slicer slicer -> { }
                    case LogicElement.Label label -> { }
                }
            }
            return total;
        }

        private Count count(LogicPart part, String name) {
            if (known.containsKey(name)) {
                if (known.get(name) == null) {
                    throw refused(ErcIssue.Code.BAD_CIRCUIT, part);
                }
                return known.get(name);
            }
            known.put(name, null);
            LogicSheet chip = design.chip(name)
                    .orElseThrow(() -> refused(ErcIssue.Code.UNKNOWN_KIND, part));
            Count count;
            if (design.silicon().containsKey(name)) {
                count = new Count();
                count.add(new Chips(keyOf(part, name), name, 1, DieReport.pins(design.withSheet(chip))));
            } else {
                count = count(chip);
            }
            known.put(name, count);
            return count;
        }

        private ChipKey keyOf(LogicPart part, String name) {
            try {
                return new ChipKey(Fingerprint.silicon(design, name, fingerprints), design.silicon().get(name));
            } catch (IllegalArgumentException brokenHierarchy) {
                throw refused(ErcIssue.Code.BAD_CIRCUIT, part);
            }
        }
    }

    private static ErcException refused(ErcIssue.Code code, LogicPart part) {
        return new ErcException(new ErcIssue(code, part.origin(), part.ref()));
    }
}
