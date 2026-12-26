package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError.Code;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Table des symboles et évaluation des expressions.
 *
 * <p>Pendant le placement, une étiquette vaut « section + décalage » : seules les différences dans une même
 * section sont des constantes. Une fois les bases des sections connues, toute valeur est absolue.
 */
final class Symbols {

    /** Valeur d'une expression ; {@code section} est {@code null} pour une constante. */
    record Value(long number, Statement.Section.Kind section) {
    }

    /** Emplacement d'une instruction de la source. */
    record Place(Statement.Section.Kind section, long offset) {
    }

    /** Une définition : une étiquette, ou un {@code .equ} avec son expression. */
    private static final class Definition {
        final int index;
        final Expr expr;
        Value cached;
        boolean evaluating;

        Definition(int index, Expr expr) {
            this.index = index;
            this.expr = expr;
        }
    }

    private final Map<String, List<Definition>> names = new LinkedHashMap<>();
    private final Map<Long, List<Definition>> locals = new HashMap<>();
    private Place[] places;
    private Map<Statement.Section.Kind, Long> bases;
    private int horizon;

    Symbols(List<Statement> statements, List<AsmError> errors) {
        for (int i = 0; i < statements.size(); i++) {
            Statement statement = statements.get(i);
            if (statement instanceof Statement.Label label) {
                if (Character.isDigit(label.name().charAt(0))) {
                    locals.computeIfAbsent(Long.parseLong(label.name()), k -> new ArrayList<>())
                            .add(new Definition(i, null));
                } else {
                    define(label.name(), new Definition(i, null), true, label, errors);
                }
            } else if (statement instanceof Statement.Equ equ) {
                define(equ.name(), new Definition(i, equ.value()), false, equ, errors);
            }
        }
    }

    private void define(String name, Definition definition, boolean label, Statement at, List<AsmError> errors) {
        List<Definition> definitions = names.computeIfAbsent(name, k -> new ArrayList<>());
        // .equ peut redéfinir un .equ ; une étiquette ne se définit qu'une fois.
        if (!definitions.isEmpty() && (label || definitions.get(0).expr == null)) {
            errors.add(new AsmError(at.line(), at.column(), Code.DUPLICATE_SYMBOL, name));
        } else {
            definitions.add(definition);
        }
    }

    /** Début d'une passe de placement : les valeurs sont relatives aux sections. */
    void startLayout(Place[] newPlaces) {
        places = newPlaces;
        bases = null;
        clearCache();
    }

    /** Fin du placement : les valeurs deviennent absolues. */
    void resolve(Map<Statement.Section.Kind, Long> sectionBases) {
        bases = sectionBases;
        horizon = places.length;
        clearCache();
    }

    /** Pendant le placement, seuls les symboles définis jusqu'à {@code index} sont connus. */
    void setHorizon(int index) {
        horizon = index;
    }

    /**
     * Calcule une définition dès son placement et garde sa valeur : une longue suite de
     * {@code .set i, i + 1} n'est ainsi jamais dépliée d'un coup.
     */
    void precompute(Statement.Equ equ, int index) {
        try {
            evaluate(new Expr.Symbol(equ.name(), equ.line(), equ.column()), index + 1, 0);
        } catch (AsmException notYet) {
            // Référence vers l'avant, ou vraie erreur : signalée là où la valeur sert.
        }
    }

    private void clearCache() {
        names.values().forEach(list -> list.forEach(d -> d.cached = null));
    }

    /**
     * @param index instruction qui contient l'expression
     * @param here  décalage, depuis le début de cette instruction, de ce que désigne {@code .}
     * @throws AsmException si l'expression ne peut pas être évaluée
     */
    Value evaluate(Expr expr, int index, int here) {
        return evaluate(expr, index, here, 0);
    }

    private Value evaluate(Expr expr, int index, int here, int depth) {
        if (depth > Parser.MAX_DEPTH) {
            throw error(expr, Code.EXPRESSION_TOO_DEEP, "");
        }
        return switch (expr) {
            case Expr.Number n -> new Value(n.value(), null);
            case Expr.Here h -> located(places[index], here);
            case Expr.Symbol s -> symbol(s, index, depth);
            case Expr.Local l -> local(l, index);
            case Expr.Unary u -> {
                Value v = evaluate(u.operand(), index, here, depth + 1);
                if (u.operator().equals("+")) {
                    yield v;
                }
                long n = constant(v, u);
                yield new Value(u.operator().equals("-") ? -n : ~n, null);
            }
            case Expr.Binary b -> binary(b, evaluate(b.left(), index, here, depth + 1),
                    evaluate(b.right(), index, here, depth + 1));
        };
    }

    private Value binary(Expr.Binary b, Value left, Value right) {
        if (b.operator().equals("+") && (left.section() == null || right.section() == null)) {
            return new Value(left.number() + right.number(),
                    left.section() != null ? left.section() : right.section());
        }
        if (b.operator().equals("-") && (right.section() == null || right.section() == left.section())) {
            return new Value(left.number() - right.number(), right.section() == null ? left.section() : null);
        }
        long x = constant(left, b);
        long y = constant(right, b);
        if (y == 0 && (b.operator().equals("/") || b.operator().equals("%"))) {
            throw error(b, Code.DIVISION_BY_ZERO, "");
        }
        // Comme llvm-mc : arithmétique signée sur 64 bits, et >> est un décalage logique.
        boolean shiftable = y >= 0 && y < Long.SIZE;
        return new Value(switch (b.operator()) {
            case "*" -> x * y;
            case "/" -> x / y;
            case "%" -> x % y;
            case "<<" -> shiftable ? x << y : 0;
            case ">>" -> shiftable ? x >>> y : 0;
            case "&" -> x & y;
            case "|" -> x | y;
            case "^" -> x ^ y;
            default -> throw new IllegalStateException(b.operator());
        }, null);
    }

    private static long constant(Value value, Expr at) {
        if (value.section() != null) {
            throw error(at, Code.NOT_CONSTANT, "");
        }
        return value.number();
    }

    private Value located(Place place, long extra) {
        long offset = place.offset() + extra;
        return bases == null ? new Value(offset, place.section())
                : new Value(bases.get(place.section()) + offset, null);
    }

    private Value symbol(Expr.Symbol s, int index, int depth) {
        List<Definition> definitions = names.get(s.name());
        if (definitions == null) {
            throw error(s, Code.UNDEFINED_SYMBOL, s.name());
        }
        // La dernière définition qui précède ; à défaut, la première qui suit.
        int low = 0;
        int high = definitions.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (definitions.get(middle).index < index) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return value(definitions.get(Math.max(low - 1, 0)), s, s.name(), depth);
    }

    private Value local(Expr.Local l, int index) {
        List<Definition> definitions = locals.getOrDefault(l.number(), List.of());
        int low = 0;
        int high = definitions.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (definitions.get(middle).index < index) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        int chosen = l.forward() ? low : low - 1;
        String name = l.number() + (l.forward() ? "f" : "b");
        if (chosen < 0 || chosen >= definitions.size()) {
            throw error(l, Code.UNDEFINED_SYMBOL, name);
        }
        return value(definitions.get(chosen), l, name, 0);
    }

    private Value value(Definition definition, Expr at, String name, int depth) {
        if (definition.index > horizon) {
            throw error(at, Code.NOT_CONSTANT, name);
        }
        if (definition.expr == null) {
            return located(places[definition.index], 0);
        }
        if (definition.cached == null) {
            if (definition.evaluating) {
                throw error(at, Code.CIRCULAR_SYMBOL, name);
            }
            definition.evaluating = true;
            try {
                definition.cached = evaluate(definition.expr, definition.index, 0, depth + 1);
            } finally {
                definition.evaluating = false;
            }
        }
        return definition.cached;
    }

    /** Valeurs finales de tous les symboles nommés ; les définitions fautives sont déjà signalées. */
    Map<String, Integer> values() {
        Map<String, Integer> result = new LinkedHashMap<>();
        names.forEach((name, definitions) -> {
            if (!definitions.isEmpty()) {
                Definition last = definitions.get(definitions.size() - 1);
                Value v = last.expr == null ? located(places[last.index], 0) : last.cached;
                if (v != null) {
                    result.put(name, (int) v.number());
                }
            }
        });
        return result;
    }

    /** Les adresses des étiquettes nommées, sans les {@code .equ}. */
    Map<String, Integer> labels() {
        Map<String, Integer> result = new LinkedHashMap<>();
        names.forEach((name, definitions) -> {
            if (!definitions.isEmpty() && definitions.get(0).expr == null) {
                result.put(name, (int) located(places[definitions.get(0).index], 0).number());
            }
        });
        return result;
    }

    private static AsmException error(Expr at, Code code, String detail) {
        return new AsmException(at.line(), at.column(), code, detail);
    }
}
