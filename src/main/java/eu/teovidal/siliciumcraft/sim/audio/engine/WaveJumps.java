package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Cherche les sauts d'une période donnée par ses moyennes sur des cases égales. La case qui contient un saut est un
 * mélange de la forme avant et après : la part de chacune donne la place exacte du saut.
 *
 * <p>On note d_i = a(i+1) − a(i) et e_i = d_i − pente locale. Un saut net laisse un ou deux e_i forts et de même signe,
 * dont le barycentre est sa place. Un front étalé sur deux cases ou plus en laisse davantage : ce n'est pas un saut.
 */
final class WaveJumps {

    /**
     * @param phase  place du saut, en périodes, de 0 (compris) à 1 (exclu)
     * @param height hauteur, positive si la forme monte, dans l'unité des moyennes
     */
    record Jump(double phase, double height) {
    }

    /**
     * Plus petit saut retiré, en part de la crête à crête. En dessous, les harmoniques perdus au-delà du rang 127 sont
     * plus de 30 dB sous ceux d'une dent de scie ; et un sommet de triangle (0,8 %) reste dix fois plus petit.
     */
    static final double MIN_HEIGHT_SHARE = 0.08;
    /** Un e_i au-delà de cette part de la crête à crête fait partie d'un front : 2,5 fois un sommet de triangle. */
    private static final double FRONT_SHARE = 0.02;
    /** Un saut doit aussi dépasser ce nombre de fois le bruit typique (la médiane des |e_i|). */
    private static final double NOISE_FACTOR = 12.0;
    /**
     * Sur trois e_i forts, les deux du bord font au plus cette part du saut : front d'environ une case à cheval sur
     * deux. Un front de deux cases en donne 0,25.
     */
    private static final double EDGE_SHARE = 0.2;
    /** La hauteur entre les droites prolongées confirme celle des e_i : sinon c'est le début d'un front lent. */
    private static final double CONFIRMED_SHARE = 0.5;
    /** Un front est au moins ce nombre de fois plus raide que la forme autour de lui. */
    private static final double STEEPNESS = 2.0;
    /** Différences prises d'un côté pour une pente locale : un autre front, d'une ou deux, n'y pèse pas la moitié. */
    private static final int SLOPE_CELLS = 5;
    /** Nombre de sauts retirés, au plus (les plus grands). */
    static final int MAX_JUMPS = 16;

    private WaveJumps() {
    }

    static List<Jump> find(double[] cells) {
        int n = cells.length;
        double[] d = new double[n];
        for (int i = 0; i < n; i++) {
            d[i] = cells[(i + 1) % n] - cells[i];
        }
        double[] e = new double[n];
        double[] around = new double[2 * SLOPE_CELLS];
        for (int i = 0; i < n; i++) {
            // Pente locale : médiane des voisins, à l'écart du front lui-même.
            for (int k = 0; k < SLOPE_CELLS; k++) {
                around[2 * k] = at(d, i - 2 - k);
                around[2 * k + 1] = at(d, i + 2 + k);
            }
            e[i] = d[i] - median(around.clone());
        }
        double peakToPeak = Arrays.stream(cells).max().orElse(0.0) - Arrays.stream(cells).min().orElse(0.0);
        if (!(peakToPeak > 0.0)) {
            return List.of();
        }
        double front = FRONT_SHARE * peakToPeak;
        double minHeight = Math.max(MIN_HEIGHT_SHARE * peakToPeak,
                NOISE_FACTOR * median(Arrays.stream(e).map(Math::abs).toArray()));

        // La période est un cercle : on part d'un endroit calme, pour ne couper aucun front.
        int calm = 0;
        while (calm < n && Math.abs(e[calm]) > front) {
            calm++;
        }
        List<Jump> jumps = new ArrayList<>();
        for (int first = calm + 1; first <= calm + n;) {
            if (Math.abs(at(e, first)) <= front) {
                first++;
                continue;
            }
            int last = first;
            while (last + 1 < calm + n && Math.abs(at(e, last + 1)) > front && at(e, last + 1) * at(e, first) > 0) {
                last++;
            }
            Jump jump = jump(cells, d, e, first, last);
            if (jump != null && Math.abs(jump.height()) >= minHeight) {
                jumps.add(jump);
            }
            first = last + 1;
        }
        jumps.sort(Comparator.comparingDouble((Jump j) -> Math.abs(j.height())).reversed());
        return List.copyOf(jumps.subList(0, Math.min(MAX_JUMPS, jumps.size())));
    }

    /** @return le saut porté par les e_i de {@code first} à {@code last}, ou {@code null} si c'est un front lent */
    private static Jump jump(double[] cells, double[] d, double[] e, int first, int last) {
        int length = last - first + 1;
        if (length > 3) {
            return null;
        }
        // Les voisins de même signe portent la petite part d'une case presque entière d'un côté.
        int from = at(e, first - 1) * at(e, first) > 0 ? first - 1 : first;
        int to = at(e, last + 1) * at(e, last) > 0 ? last + 1 : last;
        double sum = 0.0;
        double moment = 0.0;
        for (int i = from; i <= to; i++) {
            sum += at(e, i);
            moment += at(e, i) * (i + 1); // e_i est à la frontière entre les cases i et i + 1
        }
        if (length == 3 && Math.max(Math.abs(at(e, first)), Math.abs(at(e, last))) > EDGE_SHARE * Math.abs(sum)) {
            return null;
        }
        double place = moment / sum; // en cases
        // Droites avant et après, prolongées depuis les cases voisines jusqu'au saut.
        double[] beside = new double[SLOPE_CELLS];
        for (int k = 0; k < SLOPE_CELLS; k++) {
            beside[k] = at(d, from - 1 - k);
        }
        double slopeBefore = median(beside);
        for (int k = 0; k < SLOPE_CELLS; k++) {
            beside[k] = at(d, to + 1 + k);
        }
        double slopeAfter = median(beside);
        double before = at(cells, from) + slopeBefore * (place - (from + 0.5));
        double after = at(cells, to + 1) + slopeAfter * (place - (to + 1.5));
        double height = after - before;
        // Le front doit être bien plus raide que la forme autour, et dans le sens du saut : sinon les e_i viennent de
        // la pente locale, faussée près d'un front lent.
        double step = 0.0;
        for (int i = first; i <= last; i++) {
            step = Math.max(step, at(d, i) * Math.signum(sum));
        }
        if (step < STEEPNESS * Math.max(Math.abs(slopeBefore), Math.abs(slopeAfter))
                || height * sum <= 0.0 || Math.abs(height) < CONFIRMED_SHARE * Math.abs(sum)) {
            return null;
        }
        double phase = place / cells.length;
        return new Jump(phase - Math.floor(phase), height);
    }

    private static double at(double[] ring, int index) {
        return ring[Math.floorMod(index, ring.length)];
    }

    /** Range {@code values} au passage. */
    private static double median(double[] values) {
        Arrays.sort(values);
        int middle = values.length / 2;
        return values.length % 2 == 1 ? values[middle] : (values[middle - 1] + values[middle]) / 2.0;
    }
}
