package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;

/**
 * Le même modèle, réglé sur la réponse mesurée à chaque commande. Le calcul part de la commande la plus parlante, puis
 * avance de voisine en voisine, pour que les réglages varient sans saut.
 *
 * @param model      cellules du filtre
 * @param commandsV  commandes mesurées, dans l'ordre strictement croissant ; au moins une
 * @param parameters réglages du modèle à chaque commande
 * @param worstDb    plus grand écart avec la mesure, en décibels, là où le gain s'entend
 */
record FilterFit(ResponseModel model, double[] commandsV, double[][] parameters, double worstDb) {

    /** Un modèle qui ne s'écarte pas plus de la mesure suffit, en décibels : on n'essaie pas les suivants. */
    private static final double GOOD_DB = 0.2;
    /** Sinon, on garde le plus simple de ceux qui valent presque le meilleur, sans unité. */
    private static final double NEARLY_BEST = 1.25;
    /** Milieu de la bande audible, en hertz : une coupure proche se voit des deux côtés. */
    private static final double MIDDLE_HZ = 632.0;
    /** Une bosse plus petite que cela est déjà bien décrite par les 31 fréquences, sans unité. */
    private static final double MIN_RESONANCE = 1.05;

    /**
     * Mesure à une commande.
     *
     * @param cutoffHz coupure lue par le banc, en hertz : aide à passer d'une commande à l'autre
     */
    private record Curve(double commandV, double cutoffHz, ResponseTarget target) {
    }

    /** Règle le modèle d'un filtre. Une fiche abîmée donne un filtre plat ou muet, jamais une erreur. */
    static FilterFit of(Filter filter) {
        return of(filter, new ResponseFit.Budget());
    }

    static FilterFit of(Filter filter, ResponseFit.Budget budget) {
        List<Filter.Point> points = new ArrayList<>();
        for (Filter.Point point : filter.points()) {
            boolean follows = points.isEmpty() || point.commandV() > points.getLast().commandV();
            if (Double.isFinite(point.commandV()) && follows) {
                points.add(point);
            }
        }
        if (points.isEmpty()) {
            points.add(new Filter.Point(0.0, MIDDLE_HZ, 0.0, 1.0, 0.0, filter.points().getFirst().gains()));
        }
        double loudestDb = points.stream().mapToDouble(point -> ResponseTarget.loudestDb(point.gains())).max()
                .orElseThrow();
        List<Curve> curves = new ArrayList<>();
        for (Filter.Point point : points) {
            double cutoffHz = Math.clamp(point.cutoffHz(), Filter.Point.LOWEST_CUTOFF_HZ,
                    Filter.Point.HIGHEST_CUTOFF_HZ);
            curves.add(new Curve(point.commandV(), Double.isNaN(cutoffHz) ? MIDDLE_HZ : cutoffHz,
                    ResponseTarget.of(point.gains(), loudestDb, peakGain(filter.kind(), point))));
        }
        return best(ResponseModel.candidates(filter.kind()), curves, budget);
    }

    /** @return le gain au sommet, que les 31 fréquences peuvent manquer ; {@code NaN} s'il n'y en a pas */
    private static double peakGain(Kind kind, Filter.Point point) {
        return switch (kind) {
            case LOW_PASS, HIGH_PASS -> point.resonance() > MIN_RESONANCE ? point.passGain() * point.resonance()
                    : Double.NaN;
            case BAND_PASS -> point.passGain();
            case BAND_STOP -> Double.NaN;
        };
    }

    /** Règle un modèle sur une seule réponse, presque plate : celle d'un ampli commandé. */
    static FilterFit of(List<Double> gains) {
        ResponseTarget target = ResponseTarget.of(gains, ResponseTarget.loudestDb(gains), Double.NaN);
        return best(ResponseModel.candidates(Kind.LOW_PASS), List.of(new Curve(0.0, MIDDLE_HZ, target)),
                new ResponseFit.Budget());
    }

    /** @return |H| à une commande mesurée */
    double gain(int command, double hz) {
        return model.gain(parameters[command], hz);
    }

    /** @return ce filtre à une commande mesurée, tel que le voit un étage de distorsion placé avant lui */
    Waveshaper.Behind behind(int command, double testHz) {
        double testGain = gain(command, testHz);
        double[] settings = parameters[command];
        return new Waveshaper.Behind() {
            @Override
            public double gain(int rank) {
                return model.gain(settings, rank * testHz) / testGain;
            }

            @Override
            public double phase(int rank) {
                return model.phase(settings, rank * testHz);
            }
        };
    }

    // ---- Choix du modèle ----------------------------------------------------------------------------------

    private static FilterFit best(List<ResponseModel> models, List<Curve> curves, ResponseFit.Budget budget) {
        int anchor = anchor(curves);
        Map<ResponseModel, ResponseFit.Solution> atAnchor = new HashMap<>();
        List<FilterFit> fits = new ArrayList<>();
        double leastDb = Double.POSITIVE_INFINITY;
        for (ResponseModel candidate : models) {
            if (budget.isExhausted()) {
                break; // le premier modèle, plat, ne l'épuise jamais : il y a toujours un résultat
            }
            ResponseFit.Solution start = search(candidate, curves.get(anchor).target(), atAnchor, budget);
            if (start.worstDb() * curves.get(anchor).target().loudness() > leastDb) {
                continue; // déjà moins bon à une seule commande
            }
            FilterFit fit = follow(candidate, curves, anchor, start, budget);
            fits.add(fit);
            leastDb = Math.min(leastDb, fit.worstDb());
            if (leastDb <= GOOD_DB) {
                return fit;
            }
        }
        double limit = NEARLY_BEST * leastDb;
        return fits.stream().filter(fit -> fit.worstDb() <= limit).findFirst().orElse(fits.getFirst());
    }

    /** @return le rang de la commande bien audible dont la coupure est la plus proche du milieu de la bande */
    private static int anchor(List<Curve> curves) {
        Curve nearest = curves.stream().max(Comparator.comparingDouble((Curve curve) -> curve.target().loudness())
                .thenComparingDouble(curve -> -Math.abs(Math.log(curve.cutoffHz() / MIDDLE_HZ)))).orElseThrow();
        return curves.indexOf(nearest);
    }

    /** Un modèle part des réglages de celui qui a une cellule de moins, calculés au besoin. */
    private static ResponseFit.Solution search(ResponseModel model, ResponseTarget target,
            Map<ResponseModel, ResponseFit.Solution> known, ResponseFit.Budget budget) {
        ResponseFit.Solution found = known.get(model);
        if (found == null) {
            double[] parent = model.cells().isEmpty() ? new double[0]
                    : search(model.parent(), target, known, budget).parameters();
            found = new ResponseFit(model, target, new double[0], budget).search(parent);
            known.put(model, found);
        }
        return found;
    }

    // ---- D'une commande à la voisine ------------------------------------------------------------------------

    private static FilterFit follow(ResponseModel model, List<Curve> curves, int anchor,
            ResponseFit.Solution start, ResponseFit.Budget budget) {
        int count = curves.size();
        double[][] parameters = new double[count][];
        double worst = 0.0;
        for (int distance = 0; distance < count; distance++) {
            for (int side = distance == 0 ? 1 : -1; side <= 1; side += 2) {
                int index = anchor + side * distance;
                if (index < 0 || index >= count) {
                    continue;
                }
                ResponseFit.Solution solution = distance == 0 ? start
                        : next(model, curves, parameters, index, -side, distance >= 2, budget);
                parameters[index] = solution.parameters();
                worst = Math.max(worst, solution.worstDb() * curves.get(index).target().loudness());
            }
        }
        double[] commandsV = curves.stream().mapToDouble(Curve::commandV).toArray();
        return new FilterFit(model, commandsV, parameters, worst);
    }

    /**
     * @param back      sens de la voisine déjà réglée : −1 ou +1
     * @param hasSecond vrai si la suivante dans ce sens est réglée aussi
     */
    private static ResponseFit.Solution next(ResponseModel model, List<Curve> curves, double[][] parameters, int index,
            int back, boolean hasSecond, ResponseFit.Budget budget) {
        Curve curve = curves.get(index);
        Curve neighbour = curves.get(index + back);
        double[] same = parameters[index + back];
        double[] shifted = same.clone();
        double[] prolonged = same.clone();
        double shift = Math.log(curve.cutoffHz() / neighbour.cutoffHz());
        for (int k = 0; k < same.length; k++) {
            if (model.isFrequency(k)) {
                shifted[k] += shift;
                if (hasSecond) {
                    double ratio = (curve.commandV() - neighbour.commandV())
                            / (neighbour.commandV() - curves.get(index + 2 * back).commandV());
                    prolonged[k] += ratio * (same[k] - parameters[index + 2 * back][k]);
                }
            }
        }
        ResponseFit fit = new ResponseFit(model, curve.target(), hasSecond ? prolonged : shifted, budget);
        ResponseFit.Solution best = fit.solve(shifted);
        for (double[] start : hasSecond ? new double[][] {same, prolonged} : new double[][] {same}) {
            ResponseFit.Solution other = fit.solve(start);
            best = other.cost() < best.cost() ? other : best;
        }
        return best;
    }
}
