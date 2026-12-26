package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;

/**
 * Suite de cellules analogiques qui imite une réponse en fréquence :
 *
 * <pre>
 *   |H(f)| = G · Π |cellule i|          réglages : [ln G, puis ceux de chaque cellule]
 * </pre>
 *
 * Une liaison par condensateur est une cellule passe-haut du premier ordre de plus.
 */
record ResponseModel(List<CellShape> cells) {

    private static final CellShape L1 = CellShape.LOW_1;
    private static final CellShape H1 = CellShape.HIGH_1;
    private static final CellShape S1 = CellShape.SHELF_1;
    private static final CellShape L2 = CellShape.LOW_2;
    private static final CellShape H2 = CellShape.HIGH_2;
    private static final CellShape B2 = CellShape.BAND_2;
    private static final CellShape F2 = CellShape.FREE_2;

    /**
     * Modèles d'un passe-bas, du plus simple au plus riche : ordres 1 à 4 avec ou sans liaison, puis ceux qui ont des
     * zéros. Le premier, plat, et les suivants servent aussi à un ampli.
     */
    private static final List<ResponseModel> LOW_PASS = models(of(), of(L1), of(H1), of(L2), of(L1, H1), of(L2, H1),
            of(L2, L1), of(L2, L1, H1), of(L2, L2), of(L2, L2, H1), of(S1), of(S1, L1), of(F2), of(F2, H1), of(F2, L1),
            of(F2, L2), of(F2, F2));
    /** La seconde cellule passe-bas d'un passe-haut est la chute de son AOP dans l'aigu. */
    private static final List<ResponseModel> HIGH_PASS = models(of(), of(H1), of(H2), of(H1, L1), of(H2, L1),
            of(H2, H1), of(H2, H1, L1), of(H2, H2), of(H2, H2, L1), of(S1), of(S1, H1), of(F2), of(F2, H1), of(F2, L1),
            of(F2, H2), of(F2, F2));
    /** Le rapport des pentes grave et aiguë dépend des cellules ajoutées à la première. */
    private static final List<ResponseModel> BAND_PASS = models(of(), of(B2), of(B2, H1), of(B2, L1), of(B2, H1, L1),
            of(B2, B2), of(B2, L2), of(B2, H2), of(B2, B2, H1), of(B2, S1), of(F2), of(F2, H1), of(F2, L1), of(F2, B2),
            of(F2, F2));
    private static final List<ResponseModel> BAND_STOP = models(of(), of(S1), of(F2), of(F2, H1), of(F2, L1),
            of(F2, H1, L1), of(F2, F2), of(F2, F2, H1), of(F2, F2, L1));

    private static ResponseModel of(CellShape... cells) {
        return new ResponseModel(List.of(cells));
    }

    private static List<ResponseModel> models(ResponseModel... models) {
        return List.of(models);
    }

    /** @return les modèles à essayer pour un genre de filtre, dans l'ordre */
    static List<ResponseModel> candidates(Kind kind) {
        return switch (kind) {
            case LOW_PASS -> LOW_PASS;
            case HIGH_PASS -> HIGH_PASS;
            case BAND_PASS -> BAND_PASS;
            case BAND_STOP -> BAND_STOP;
        };
    }

    int parameterCount() {
        return offset(cells.size());
    }

    /** @return le rang du premier réglage d'une cellule */
    int offset(int cell) {
        int offset = 1;
        for (int i = 0; i < cell; i++) {
            offset += cells.get(i).parameterCount();
        }
        return offset;
    }

    /** @return vrai si le réglage est le logarithme d'une fréquence */
    boolean isFrequency(int parameter) {
        for (int cell = 0; cell < cells.size(); cell++) {
            int local = parameter - offset(cell);
            if (local >= 0 && local < cells.get(cell).parameterCount()) {
                return cells.get(cell).isFrequency(local);
            }
        }
        return false; // ln G
    }

    /** @return ce modèle sans sa dernière cellule */
    ResponseModel parent() {
        return new ResponseModel(cells.subList(0, cells.size() - 1));
    }

    /** @return |H| à cette fréquence */
    double gain(double[] parameters, double hz) {
        double[] logs = {2.0 * parameters[0]};
        double[] u = {hz * hz};
        for (int cell = 0; cell < cells.size(); cell++) {
            cells.get(cell).accumulate(parameters, offset(cell), u, logs, new double[0][]);
        }
        return Math.exp(0.5 * logs[0]);
    }

    /** @return arg H à cette fréquence, en radians */
    double phase(double[] parameters, double hz) {
        double phase = 0.0;
        for (int cell = 0; cell < cells.size(); cell++) {
            phase += cells.get(cell).phase(parameters, offset(cell), hz);
        }
        return phase;
    }
}
