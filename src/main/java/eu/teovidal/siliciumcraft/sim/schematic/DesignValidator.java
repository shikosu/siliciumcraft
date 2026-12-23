package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Vérifie qu'un schéma est bien formé. C'est la seule autorité : le serveur l'applique à tout ce
 * qu'il reçoit, car un client modifié peut envoyer n'importe quoi.
 *
 * <p>Un schéma bien formé peut être électriquement faux : voir {@link ErcChecker}.
 */
public final class DesignValidator {

    private static final GridPoint ORIGIN = new GridPoint(0, 0);
    private static final Pattern REF = Pattern.compile("[A-Za-z0-9_]{1," + SchematicLimits.MAX_REF_LENGTH + "}");

    private DesignValidator() {
    }

    /** @return les défauts, tous de gravité erreur ; vide si le schéma est accepté */
    public static List<ErcIssue> validate(SchematicDesign design) {
        List<ErcIssue> issues = new ArrayList<>();
        // Les tailles d'abord : le reste coûte d'autant plus cher que le schéma est gros.
        if (design.parts().size() > SchematicLimits.MAX_PARTS
                || design.wires().size() > SchematicLimits.MAX_WIRES
                || design.probes().size() > SchematicLimits.MAX_PROBES) {
            return List.of(new ErcIssue(Code.TOO_LARGE, ORIGIN, ""));
        }
        if (design.name().length() > SchematicLimits.MAX_NAME_LENGTH
                || design.name().chars().anyMatch(c -> c < ' ' || c == '§')) { // § : codes de couleur
            issues.add(new ErcIssue(Code.BAD_NAME, ORIGIN, ""));
        }
        if (LogicFamily.byName(design.family()).isEmpty()) {
            issues.add(new ErcIssue(Code.UNKNOWN_FAMILY, ORIGIN, ""));
        }
        for (WireSegment wire : design.wires()) {
            checkPosition(wire.start(), issues);
            checkPosition(wire.end(), issues);
        }
        design.probes().forEach(probe -> checkPosition(probe, issues));

        Map<String, Role> roleOfRef = new HashMap<>();
        for (Part part : design.parts()) {
            checkPosition(new GridPoint(part.x(), part.y()), issues);
            ComponentCatalog.find(part.kind()).ifPresentOrElse(
                    kind -> checkPart(part, kind, roleOfRef, issues),
                    () -> issues.add(issueOn(Code.UNKNOWN_KIND, part, "")));
        }

        if (issues.isEmpty()) {
            int nodes = CircuitExtractor.forPreview(design).circuit().nodeCount();
            if (nodes > SchematicLimits.MAX_NODES) {
                issues.add(new ErcIssue(Code.TOO_LARGE, ORIGIN,
                        nodes + " > " + SchematicLimits.MAX_NODES));
            }
        }
        return issues;
    }

    private static void checkPosition(GridPoint point, List<ErcIssue> issues) {
        int max = SchematicLimits.MAX_COORDINATE;
        if (point.x() < -max || point.x() > max || point.y() < -max || point.y() > max) {
            issues.add(new ErcIssue(Code.OUT_OF_SHEET, point, ""));
        }
    }

    private static void checkPart(Part part, ComponentKind kind, Map<String, Role> roleOfRef,
                                  List<ErcIssue> issues) {
        if (!REF.matcher(part.ref()).matches()) {
            issues.add(issueOn(Code.BAD_REF, part, ""));
        } else if (kind.role() != Role.GROUND && kind.role() != Role.SUPPLY) {
            // Une broche peut être répétée (même nom = même fil), un composant non.
            Role other = roleOfRef.putIfAbsent(part.ref(), kind.role());
            if (other != null && !(kind.role().isLabel() && other == kind.role())) {
                issues.add(issueOn(Code.DUPLICATE_REF, part, part.ref()));
            }
        }

        boolean valuesOk = true;
        for (Map.Entry<String, Double> entry : part.values().entrySet()) {
            boolean accepted = kind.params().stream().anyMatch(param ->
                    param.key().equals(entry.getKey()) && param.accepts(entry.getValue()));
            if (!accepted) {
                issues.add(issueOn(Code.BAD_VALUE, part, part.ref()));
                valuesOk = false;
            }
        }
        if (valuesOk) {
            try {
                // Construit le composant à vide : seul son modèle sait si les valeurs vont ensemble.
                List<Node> pins = new ArrayList<>();
                int nodes = kind.pins().size() + kind.model().internalNodes();
                for (int i = 1; i <= nodes; i++) {
                    pins.add(new Node(i));
                }
                kind.model().build(part, pins);
            } catch (IllegalArgumentException incoherent) {
                issues.add(issueOn(Code.BAD_VALUE, part, part.ref()));
            }
        }
    }

    private static ErcIssue issueOn(Code code, Part part, String detail) {
        return new ErcIssue(code, new GridPoint(part.x(), part.y()), detail);
    }
}
