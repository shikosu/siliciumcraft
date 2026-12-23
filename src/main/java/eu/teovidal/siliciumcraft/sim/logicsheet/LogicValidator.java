package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Vérifie qu'un plan logique est bien formé et qu'il se compile. Comme
 * {@link eu.teovidal.siliciumcraft.sim.schematic.DesignValidator}, c'est la seule autorité du
 * serveur. Il reste à vérifier, hors de {@code sim}, que le joueur possède les portes utilisées.
 */
public final class LogicValidator {

    private static final GridPoint ORIGIN = new GridPoint(0, 0);
    /**
     * Défauts signalés au plus : au-delà, le joueur n'en apprend rien, et le contrôle d'un plan fait exprès
     * pour en contenir des milliers occuperait le serveur.
     */
    static final int MAX_ISSUES = 64;
    private static final Pattern REF =
            Pattern.compile("[A-Za-z0-9_]{1," + LogicLimits.MAX_REF_LENGTH + "}");

    private LogicValidator() {
    }

    /**
     * Contrôle le dessin, sans le compiler : taille, positions, noms, repères et valeurs. C'est ce
     * qu'il faut pour enregistrer un plan, même inachevé. Rapide, donc permis sur le fil du serveur.
     *
     * @return les premiers défauts ({@link #MAX_ISSUES} au plus), tous de gravité erreur ; vide si le plan est
     *         accepté
     */
    public static List<ErcIssue> validate(LogicDesign design) {
        if (design.chips().size() > LogicLimits.MAX_CHIPS
                || design.silicon().size() > LogicLimits.MAX_CHIPS
                || design.gateModels().size() > LogicLimits.MAX_GATE_MODELS) {
            return List.of(new ErcIssue(Code.TOO_LARGE, ORIGIN, ""));
        }
        List<ErcIssue> issues = new ArrayList<>();
        checkSheet(design.sheet(), true, issues);
        Set<String> names = new HashSet<>();
        for (LogicSheet chip : design.chips()) {
            if (issues.size() >= MAX_ISSUES) {
                break;
            }
            List<ErcIssue> inside = new ArrayList<>();
            checkSheet(chip, false, inside);
            issues.addAll(PartPath.allInChip(design, chip, firstOf(inside)));
            if (chip.name().isBlank() || !names.add(chip.name())) {
                issues.add(new ErcIssue(Code.BAD_NAME, ORIGIN, chip.name()));
            }
        }
        design.silicon().keySet().stream().filter(name -> !names.contains(name)).forEach(name ->
                issues.add(new ErcIssue(Code.UNKNOWN_KIND, ORIGIN, "")));
        for (GateModel model : design.gateModels()) {
            if (!isPrintable(model.name()) || model.inputCount() < model.type().minInputs()
                    || model.inputCount() > model.type().maxInputs()
                    || !Gate.isValidDelay(model.type(), model.specs())) {
                issues.add(new ErcIssue(Code.BAD_VALUE, ORIGIN, model.type().name()));
            }
        }
        return firstOf(issues);
    }

    private static List<ErcIssue> firstOf(List<ErcIssue> issues) {
        return issues.size() <= MAX_ISSUES ? issues : List.copyOf(issues.subList(0, MAX_ISSUES));
    }

    /**
     * Contrôle en plus que le circuit est complet et utilisable. Un très gros plan peut demander plus
     * d'une seconde : à ne pas appeler sur le fil du serveur.
     */
    public static List<ErcIssue> verify(LogicDesign design) {
        List<ErcIssue> issues = validate(design);
        if (issues.isEmpty()) {
            try {
                SheetCompiler.compile(design);
            } catch (ErcException failure) {
                return List.of(failure.issue());
            }
        }
        return issues;
    }

    private static void checkSheet(LogicSheet sheet, boolean top, List<ErcIssue> issues) {
        if (sheet.parts().size() > LogicLimits.MAX_PARTS
                || sheet.wires().size() > LogicLimits.MAX_WIRES) {
            issues.add(new ErcIssue(Code.TOO_LARGE, ORIGIN, sheet.name()));
            return;
        }
        if (!isValidName(sheet.name())) {
            issues.add(new ErcIssue(Code.BAD_NAME, ORIGIN, ""));
        }
        for (WireSegment wire : sheet.wires()) {
            checkPosition(wire.start(), issues);
            checkPosition(wire.end(), issues);
        }
        Set<String> refs = new HashSet<>();
        for (LogicPart part : sheet.parts()) {
            checkPosition(part.origin(), issues);
            if (!REF.matcher(part.ref()).matches()) {
                issues.add(new ErcIssue(Code.BAD_REF, part.origin(), ""));
            } else if (!refs.add(part.ref())) {
                issues.add(new ErcIssue(Code.DUPLICATE_REF, part.origin(), part.ref()));
            }
            boolean valid = switch (part.element()) {
                case LogicElement.Input input -> isValidWidth(input.width());
                case LogicElement.Output output -> isValidWidth(output.width());
                case LogicElement.Constant constant -> isValidWidth(constant.width());
                case LogicElement.Splitter splitter ->
                        splitter.width() >= 2 && isValidWidth(splitter.width());
                case LogicElement.Slicer slicer -> slicer.width() >= 2 && isValidWidth(slicer.width())
                        && isValidSlices(slicer);
                case LogicElement.Label label -> isValidLabel(label.name()) && isValidWidth(label.width());
                // Dans un sous-circuit, une horloge serait une source cachée : elle doit être un port.
                case LogicElement.Clock clock -> top && clock.isValid();
                case LogicElement.Gate gate -> gate.repeat().isValid();
                case LogicElement.Chip chip -> chip.repeat().isValid();
            };
            if (!valid) {
                issues.add(new ErcIssue(Code.BAD_VALUE, part.origin(), part.ref()));
            }
        }
    }

    private static boolean isValidWidth(int width) {
        return width >= 1 && width <= LogicLimits.MAX_WIDTH;
    }

    static boolean isValidSlices(LogicElement.Slicer slicer) {
        return !slicer.slices().isEmpty() && slicer.slices().size() <= Slice.MAX_SLICES
                && slicer.slices().stream().allMatch(slice -> slice.fits(slicer.width()));
    }

    /** Nom d'un net : visible, sans blanc aux bouts. */
    static boolean isValidLabel(String name) {
        return !name.isEmpty() && name.equals(name.strip()) && isPrintable(name);
    }

    /** Nom de feuille : il sert dans les chemins (« fa0/xor1 ») et les noms internes (« # »). */
    static boolean isValidName(String name) {
        return isPrintable(name) && !name.contains("/") && !name.contains("#");
    }

    /** Nom simplement affiché, comme celui d'une porte : même règle que pour un schéma. */
    private static boolean isPrintable(String name) {
        return name.length() <= LogicLimits.MAX_NAME_LENGTH
                && name.chars().noneMatch(c -> c < ' ' || c == '§');
    }

    private static void checkPosition(GridPoint point, List<ErcIssue> issues) {
        int max = LogicLimits.MAX_COORDINATE;
        if (Math.abs((long) point.x()) > max || Math.abs((long) point.y()) > max) {
            issues.add(new ErcIssue(Code.OUT_OF_SHEET, point, ""));
        }
    }
}
