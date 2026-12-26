package eu.teovidal.siliciumcraft.sim.cpu.cert;

/** Ce qui ne va pas dans le processeur essayé. Ajouter à la fin : le rang peut être enregistré. */
public enum Field {
    /** Numéro du registre écrit ({@code debug_rd}). */
    RD,
    /** Valeur écrite dans le registre ({@code debug_data}). */
    VALUE,
    /** Adresse d'une écriture mémoire. */
    STORE_ADDRESS,
    /** Octets écrits en mémoire. */
    STORE_DATA,
    /** Octets validés ({@code dmem_be}) ; 0 : écriture absente, ou en trop quand on attendait 0. */
    STORE_ENABLE,
    /** Arrêt du processeur ({@code debug_halt}). */
    HALT,
    /** X ou Z sur une sortie utile. */
    UNDEFINED,
    /** Trop de cycles sans instruction terminée, ou trop de calcul. */
    STUCK
}
