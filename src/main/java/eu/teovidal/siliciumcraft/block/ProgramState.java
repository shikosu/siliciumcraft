package eu.teovidal.siliciumcraft.block;

/** Ce que contient la mémoire morte d'un châssis qui fonctionne. */
public enum ProgramState {
    /** Pas de carte ROM, ou ordinateur pas encore démarré. */
    NONE,
    /** Carte ROM jamais gravée : mémoire effacée. */
    BLANK,
    LOADED,
    /** Le fichier du programme manque ou est abîmé : mémoire effacée. */
    MISSING,
    /** Le programme ne tient pas dans la carte : mémoire effacée. */
    TOO_LARGE
}
