package eu.teovidal.siliciumcraft.sim.industry;

/**
 * Nombre de lots qu'on laisse tourner entre la lithographie et les procédés.
 *
 * <p>Une puce repasse par les mêmes machines à chaque couche : c'est un atelier à flux <b>réentrant</b>. Chaque
 * machine a deux places, une à l'entrée et une à la sortie. Trop de lots, et tout se bloque : les procédés sont pleins
 * de lots qui attendent la lithographie, elle-même pleine de lots qui attendent les procédés. Pour cela, il faut
 * remplir toutes les places des procédés ({@code 2·n}) et au moins une cellule de lithographie (2 de plus). Un lot de
 * moins, et l'une des deux a toujours une place libre.
 */
public final class LotLoop {

    /** Places d'une machine : son port d'entrée et son port de sortie. */
    public static final int PLACES_PER_MACHINE = 2;

    private LotLoop() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param processCells îlots de procédés du rail
     * @return nombre de lots dans la boucle, au plus, pour que rien ne se bloque quel que soit leur ordre ; 0 sans
     *         îlot, car il n'y a alors pas de boucle
     */
    public static int maxLots(int processCells) {
        return processCells == 0 ? 0 : PLACES_PER_MACHINE * processCells + PLACES_PER_MACHINE - 1;
    }

    /**
     * @param lots         lots déjà dans la boucle
     * @param processCells îlots de procédés du rail
     * @return vrai si un lot de plus pourrait tout bloquer ; jamais sans îlot, car rien ne revient sur ses pas
     */
    public static boolean isFull(int lots, int processCells) {
        return processCells > 0 && lots >= maxLots(processCells);
    }
}
