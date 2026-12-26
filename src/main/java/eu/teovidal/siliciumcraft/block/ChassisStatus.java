package eu.teovidal.siliciumcraft.block;

/** Ce que fait un châssis, affiché par son écran. */
public enum ChassisStatus {
    /** Il manque une carte, ou une carte est fausse : voir la liste. */
    INCOMPLETE,
    /** Erreur de calcul : changer une carte relance l'ordinateur. */
    BROKEN,
    /** Moins de 4,5 V après le régulateur. */
    NO_POWER,
    STARTING,
    /** Une carte reliée ou un bus est en pause. */
    WAITING,
    /** Le processeur s'est arrêté sur une erreur, ou sur ECALL ou EBREAK. */
    STOPPED,
    PAUSED,
    RUNNING
}
