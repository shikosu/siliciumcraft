package eu.teovidal.siliciumcraft.sim.cpu;

/**
 * Mémoire et périphériques, vus du processeur. L'interface suit les broches imposées au CPU du joueur
 * (voir {@code docs/09-CPU-RV32I.md}) : adresse alignée sur un mot, et une validation par octet ({@code be})
 * en écriture. L'émulateur et un CPU en portes logiques peuvent ainsi partager la même mémoire.
 *
 * <p>Les adresses sont des {@code int} lus <b>sans signe</b> : Java n'a pas de {@code uint}, mais les 32 bits
 * sont les mêmes. Le premier octet d'un mot est celui de poids faible (petit-boutiste).
 */
public interface CpuBus {

    /**
     * Lit une instruction.
     *
     * @param address multiple de 4
     * @throws CpuTrap si rien ne répond à cette adresse
     */
    int fetch(int address);

    /**
     * Lit un mot de données.
     *
     * @param address multiple de 4
     * @throws CpuTrap si rien ne répond à cette adresse
     */
    int load(int address);

    /**
     * Écrit les octets validés d'un mot.
     *
     * @param address    multiple de 4
     * @param value      mot, chaque octet déjà à sa place
     * @param byteEnable bit k à 1 : l'octet k est écrit
     * @throws CpuTrap si rien ne répond à cette adresse, ou si elle est en lecture seule
     */
    void store(int address, int value, int byteEnable);
}
