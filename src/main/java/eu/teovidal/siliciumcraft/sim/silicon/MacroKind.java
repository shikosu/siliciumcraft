package eu.teovidal.siliciumcraft.sim.silicon;

/**
 * Puces à structure régulière : le joueur ne les dessine pas porte par porte, il reçoit leur plan.
 * Une mémoire répète la même case des milliers de fois ; le processeur de référence est un bloc
 * fourni par le mod.
 */
public enum MacroKind {
    /** Mémoire vive statique, 8 bits par mot. */
    RAM,
    /** Mémoire morte effaçable (EPROM), 8 bits par mot. */
    ROM,
    /** Processeur RV32I de référence. */
    CPU
}
