package eu.teovidal.siliciumcraft.sim.silicon;

/**
 * Puces à structure régulière : le joueur ne les dessine pas porte par porte, il reçoit leur plan.
 * Une mémoire répète la même case des milliers de fois ; le processeur de référence est un bloc
 * fourni par le mod ; les circuits analogiques sont des plans du commerce, trop fins pour l'éditeur logique.
 */
public enum MacroKind {
    /** Mémoire vive statique, 8 bits par mot. */
    RAM,
    /** Mémoire morte effaçable (EPROM), 8 bits par mot. */
    ROM,
    /** Processeur RV32I de référence. */
    CPU,
    /** Régulateur 5 V de type 7805. */
    REGULATOR,
    /** Amplificateur opérationnel seul dans son boîtier (LM321, la moitié d'un LM358). */
    OP_AMP,
    /** Amplificateur opérationnel audio (TL071 ; le composant de l'éditeur suit la fiche TL072). */
    OP_AMP_AUDIO,
    /** Amplificateur à transconductance (une moitié de LM13700). */
    OTA;

    /**
     * @return vrai pour un circuit analogique : sa puce est un composant de l'éditeur électronique, dont
     *         l'identifiant est ce nom en minuscules, et non une puce à monter sur une carte
     */
    public boolean isAnalog() {
        return this == REGULATOR || this == OP_AMP || this == OP_AMP_AUDIO || this == OTA;
    }
}
