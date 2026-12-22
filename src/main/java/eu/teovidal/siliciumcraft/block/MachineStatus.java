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
    OUTPUT_FULL
}
