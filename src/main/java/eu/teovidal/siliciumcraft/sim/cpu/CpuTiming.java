package eu.teovidal.siliciumcraft.sim.cpu;

/**
 * Chemins les plus lents d'un processeur entre deux fronts d'horloge, sans le temps d'accès des mémoires.
 * Le même processeur va donc plus vite avec de meilleures mémoires.
 *
 * <pre>
 *   bascule ─► logique ─────────────────────────────► bascule     core
 *   bascule ─► logique ─► ROM ─► logique ───────────► bascule     viaRom
 *   bascule ─► logique ─► RAM ─► logique ───────────► bascule     viaRam
 *   bascule ─► logique ─► ROM ─► logique ─► RAM ─► … ► bascule    viaBoth (LW d'un monocycle)
 * </pre>
 *
 * Toutes les durées sont en picosecondes ; {@link #NONE} si aucun chemin de ce type n'existe.
 */
public record CpuTiming(long corePs, long viaRomPs, long viaRamPs, long viaBothPs) {

    public static final long NONE = -1;

    /** Marge sur le chemin critique, en pour cent : gigue de l'horloge et dispersion des composants. */
    private static final int MARGIN_PERCENT = 5;

    public CpuTiming {
        if (corePs <= 0 || viaRomPs < NONE || viaRamPs < NONE || viaBothPs < NONE) {
            throw new IllegalArgumentException("Chemins impossibles");
        }
    }

    /** @return la plus petite période d'horloge avec ces mémoires, marge comprise */
    public long periodPs(long romAccessPs, long ramAccessPs) {
        long worst = Math.max(Math.max(corePs, through(viaRomPs, romAccessPs)),
                Math.max(through(viaRamPs, ramAccessPs), through(viaBothPs, romAccessPs + ramAccessPs)));
        return Math.ceilDiv(worst * (100 + MARGIN_PERCENT), 100);
    }

    private static long through(long logicPs, long accessPs) {
        return logicPs == NONE ? 0 : logicPs + accessPs;
    }
}
