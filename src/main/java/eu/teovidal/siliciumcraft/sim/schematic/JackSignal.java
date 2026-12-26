package eu.teovidal.siliciumcraft.sim.schematic;

/**
 * Ce que transporte un jack, selon les normes de {@code docs/15-AUDIO.md}. Le joueur le choisit ; le banc audio en
 * déduit quoi envoyer dans chaque entrée.
 *
 * <p>Les plans enregistrent le rang : ne jamais changer l'ordre, ajouter à la fin.
 */
public enum JackSignal {
    /** Son, ±5 V. */
    AUDIO,
    /** Hauteur d'une note, 1 V par octave. */
    PITCH,
    /** Commande continue, de 0 à 5 V. */
    CONTROL,
    /** Porte : 5 V tant que la touche est enfoncée, sinon 0 V. */
    GATE
}
