package eu.teovidal.siliciumcraft.block;

/** État du banc de certification. Le menu envoie le rang : le client et le serveur ont le même mod. */
public enum BenchStatus {
    EMPTY,
    NO_POWER,
    TESTING,
    CERTIFIED,
    REFUSED,
    FAILED,
    CRASHED
}
