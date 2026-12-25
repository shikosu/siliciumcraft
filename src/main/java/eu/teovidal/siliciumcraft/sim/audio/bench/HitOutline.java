package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Point;

/**
 * Résume la courbe d'un coup, des milliers de points du solveur à quelques centaines. On garde d'abord un point par
 * tranche de temps, puis, à chaque passe, on ajoute dans chaque segment le point que la courbe lisse de
 * {@link HitTrace} rend le plus mal.
 */
final class HitOutline {

    /** Écart le plus long entre deux points gardés, en secondes : il doit tenir dans le format enregistré. */
    private static final double MAX_GAP_S = 5.0e-2;
    /**
     * Écart admis avec la courbe du solveur, en fraction de ce qu'il reste à entendre : −54 dB. Il ne descend pas sous
     * la précision enregistrée.
     */
    private static final double TOLERANCE_REL = 2.0e-3;
    /** Sur un front raide, un écart qui n'est qu'un décalage de cette durée, en secondes, est admis : un quart d'échantillon. */
    private static final double TOLERANCE_S = 5.0e-6;
    /**
     * Si le coup ne tient pas dans son nombre de points, l'écart admis est multiplié par ce facteur, du début à la fin :
     * garder les pires points d'abord sacrifierait l'attaque ou la fin.
     */
    private static final double RELAXATION = 1.3;
    /** Au plus : 1,3⁴⁰ rend acceptable n'importe quelle courbe entre les rails. */
    private static final int MAX_RELAXATIONS = 40;

    /**
     * Plus grande tension enregistrée, en volts. Une bobine peut porter la sortie au-delà des rails ; la voix, elle, est
     * bornée à ±12 V.
     */
    private static final double MAX_V = Percussion.MAX_VOLT_STEPS * Percussion.VOLT_STEP_V;

    private final double[] timesS;
    private final double[] volts;
    private final double[] toleranceV;

    private HitOutline(double[] timesS, double[] volts) {
        this.timesS = timesS;
        this.volts = volts;
        this.toleranceV = HitTrace.remaining(volts, 0.0);
        for (int i = 0; i < toleranceV.length; i++) {
            double slopeVPerS = i == 0 ? 0.0 : Math.abs(volts[i] - volts[i - 1]) / (timesS[i] - timesS[i - 1]);
            toleranceV[i] = Math.max(Percussion.VOLT_STEP_V, TOLERANCE_REL * toleranceV[i])
                    + TOLERANCE_S * slopeVPerS;
        }
    }

    /**
     * @param curve sortie du module depuis l'ouverture de la porte
     * @param restV sa tension de repos, en volts
     * @return au plus {@link AudioModule#MAX_HIT_POINTS} points
     */
    static List<Point> of(Curve curve, double restV) {
        HitOutline outline = rounded(curve, restV);
        return outline.choose().stream()
                .map(i -> new Point(outline.timesS[i], outline.volts[i])).toList();
    }

    /** Arrondit la courbe à la précision enregistrée. Entre deux points au même instant arrondi, le dernier reste. */
    private static HitOutline rounded(Curve curve, double restV) {
        List<Point> points = new ArrayList<>(curve.size());
        for (int i = 0; i < curve.size(); i++) {
            Point point = new Point(curve.timeS(i), Math.clamp(curve.value(i) - restV, -MAX_V, MAX_V));
            if (points.size() > 1 && !(point.timeS() > points.getLast().timeS())) {
                points.set(points.size() - 1, point);
            } else if (points.isEmpty() || point.timeS() > 0.0) {
                points.add(point); // le premier reste le repos : un saut de la sortie se voit au point suivant
            }
        }
        return new HitOutline(points.stream().mapToDouble(Point::timeS).toArray(),
                points.stream().mapToDouble(Point::volts).toArray());
    }

    private TreeSet<Integer> choose() {
        double relaxed = 1.0;
        for (int i = 0; i < MAX_RELAXATIONS; i++) {
            TreeSet<Integer> kept = choose(relaxed);
            if (kept.size() <= AudioModule.MAX_HIT_POINTS) {
                return kept;
            }
            relaxed *= RELAXATION;
        }
        return slices();
    }

    /** @return un point par tranche de temps, et les deux bouts */
    private TreeSet<Integer> slices() {
        TreeSet<Integer> kept = new TreeSet<>(List.of(0, timesS.length - 1));
        double lastS = 0.0;
        for (int i = 1; i < timesS.length; i++) {
            if (timesS[i] - lastS > MAX_GAP_S) {
                kept.add(i - 1);
                kept.add(i);
                lastS = timesS[i];
            }
        }
        return kept;
    }

    /**
     * @param relaxed facteur sur l'écart admis (sans unité)
     * @return les points à garder ; il y en a trop si l'on dépasse {@link AudioModule#MAX_HIT_POINTS}
     */
    private TreeSet<Integer> choose(double relaxed) {
        TreeSet<Integer> kept = slices();
        List<Integer> added;
        do { // chaque passe ajoute un point au moins : il y en a au plus autant que dans la courbe
            added = worstPoints(kept, relaxed);
            kept.addAll(added);
        } while (!added.isEmpty() && kept.size() <= AudioModule.MAX_HIT_POINTS);
        return kept;
    }

    /** @return le pire point de chaque segment où la courbe résumée s'écarte trop */
    private List<Integer> worstPoints(TreeSet<Integer> kept, double relaxed) {
        int[] ranks = kept.stream().mapToInt(Integer::intValue).toArray();
        double[] keptS = new double[ranks.length];
        double[] keptV = new double[ranks.length];
        for (int i = 0; i < ranks.length; i++) {
            keptS[i] = timesS[ranks[i]];
            keptV[i] = volts[ranks[i]];
        }
        HitTrace.Slopes slopes = HitTrace.Slopes.of(keptS, keptV);
        List<Integer> worstPoints = new ArrayList<>();
        for (int segment = 0; segment < ranks.length - 1; segment++) {
            int worst = -1;
            double worstError = relaxed;
            for (int i = ranks[segment] + 1; i < ranks[segment + 1]; i++) {
                double error = Math.abs(volts[i] - HitTrace.cubic(keptS, keptV, slopes, segment, timesS[i]))
                        / toleranceV[i];
                if (error > worstError) {
                    worstError = error;
                    worst = i;
                }
            }
            if (worst >= 0) {
                worstPoints.add(worst);
            }
        }
        return worstPoints;
    }
}
