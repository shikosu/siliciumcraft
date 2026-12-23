package eu.teovidal.siliciumcraft.block;

/** Ce que fait une machine de fabrication, affiché par son écran. */
public enum MachineStatus {
    /** Il manque une plaque ou un plan. */
    IDLE,
    WORKING,
    /** Prête à travailler, mais ne reçoit aucune puissance. */
    NO_POWER,
    /** Le plan est en cours de compilation. */
    CHECKING,
    /** Le plan a un défaut : la machine ne travaille pas. */
    REFUSED,
    BLANK_PLAN,
    /** Les ports du plan ne tiennent pas sur une carte. */
    BAD_PLAN,
    /** La plaque n'a pas été gravée avec ce plan. */
    MISMATCH,
    /** Composants à ajouter. */
    MISSING,
    OUTPUT_FULL,
    /** Four à diffusion : ces trois couches ne donnent aucun composant. */
    UNKNOWN_STACK,
    /** Les masques sont d'un autre tier que la machine de lithographie. */
    WRONG_TIER,
    /** La couche suivante est déjà insolée : le wafer attend la station de procédé. */
    ALREADY_EXPOSED,
    /** Toutes les couches du wafer sont faites. */
    FINISHED_WAFER,
    /** La station de procédé attend un wafer insolé. */
    NOT_EXPOSED,
    /** Le testeur attend un wafer dont toutes les couches sont faites. */
    UNFINISHED_WAFER,
    /** Graveur de ROM : la bande ne porte pas de programme. */
    BLANK_TAPE,
    /** La carte ROM n'a pas ses quatre puces. */
    EMPTY_CARD,
    /** Le programme ne tient pas dans la mémoire de la carte. */
    PROGRAM_TOO_LARGE,
    /** Graveur de ROM : le programme de la bande n'est plus sur le serveur. */
    PROGRAM_MISSING
}
