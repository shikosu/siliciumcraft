package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Contrôles électriques qui se font sur le dessin, sans calcul. Les autres défauts (nœud flottant,
 * court-circuit) sont trouvés par le solveur : voir {@link ExtractedCircuit#explain}.
 */
public final class ErcChecker {

    private ErcChecker() {
    }

    /** @return les défauts d'un schéma bien formé ; vide si tout va bien */
    public static List<ErcIssue> check(SchematicDesign design) {
        if (design.parts().isEmpty()) {
            return List.of();
        }
        List<ErcIssue> issues = new ArrayList<>();
        missingHeater(design).ifPresent(issues::add);
        missingNegativeRail(design).ifPresent(issues::add);
        NetMap nets = CircuitExtractor.netsOf(design);
        shortedRail(design, nets).ifPresent(issues::add);
        int[] pinsOnNet = new int[nets.netCount()];
        boolean grounded = false;
        for (Part part : design.parts()) {
            ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
            if (kind != null) {
                grounded |= kind.role() == Role.GROUND;
                kind.pins().forEach(pin -> pinsOnNet[netOf(nets, part, pin)]++);
            }
        }
        if (!grounded) {
            Part first = design.parts().getFirst();
            issues.add(new ErcIssue(Code.NO_GROUND, new GridPoint(first.x(), first.y()), ""));
        }
        for (Part part : design.parts()) {
            ComponentCatalog.find(part.kind()).ifPresent(kind -> {
                for (Pin pin : kind.pins()) {
                    if (pinsOnNet[netOf(nets, part, pin)] == 1) {
                        issues.add(new ErcIssue(Code.UNCONNECTED_PIN, part.positionOf(pin),
                                part.ref() + "." + pin.name()));
                    }
                }
            });
        }
        return issues;
    }

    /** @return le premier tube d'un schéma qui n'est pas à tubes : sa carte ne le chaufferait pas */
    static Optional<ErcIssue> missingHeater(SchematicDesign design) {
        if (Technology.of(design) == Technology.TUBE) {
            return Optional.empty();
        }
        return design.parts().stream().filter(part -> ComponentCatalog.isTube(part.kind())).findFirst()
                .map(part -> new ErcIssue(Code.NO_HEATER, new GridPoint(part.x(), part.y()), part.ref()));
    }

    /** @return le premier rail négatif d'un schéma qui n'est pas audio : sa carte ne le fournirait pas */
    static Optional<ErcIssue> missingNegativeRail(SchematicDesign design) {
        if (Technology.of(design).supply().hasNegativeRail()) {
            return Optional.empty();
        }
        return partsOf(design, Role.SUPPLY_NEGATIVE).stream().findFirst()
                .map(part -> new ErcIssue(Code.NO_NEGATIVE_RAIL, new GridPoint(part.x(), part.y()), part.ref()));
    }

    /**
     * Le solveur trouve seul une source idéale en court-circuit : elle rend la matrice singulière. Un rail
     * ±12 V, lui, est limité en courant : son court-circuit se calcule, et resterait invisible.
     */
    private static Optional<ErcIssue> shortedRail(SchematicDesign design, NetMap nets) {
        if (!Technology.of(design).supply().hasNegativeRail()) {
            return Optional.empty();
        }
        Map<Integer, Role> roleOfNet = new HashMap<>();
        for (Role role : List.of(Role.GROUND, Role.SUPPLY, Role.SUPPLY_NEGATIVE)) {
            for (Part part : partsOf(design, role)) {
                Role other = roleOfNet.putIfAbsent(nets.netAt(new GridPoint(part.x(), part.y())).orElseThrow(), role);
                if (other != null && other != role) {
                    return Optional.of(new ErcIssue(Code.SHORTED_PORTS, new GridPoint(part.x(), part.y()), part.ref()));
                }
            }
        }
        return Optional.empty();
    }

    private static List<Part> partsOf(SchematicDesign design, Role role) {
        return design.parts().stream()
                .filter(part -> ComponentCatalog.find(part.kind()).filter(kind -> kind.role() == role).isPresent())
                .toList();
    }

    private static int netOf(NetMap nets, Part part, Pin pin) {
        return nets.netAt(part.positionOf(pin)).orElseThrow();
    }
}
