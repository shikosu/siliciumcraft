package eu.teovidal.siliciumcraft.network;

/**
 * Limite de débit : un seau qui se remplit d'un montant fixe par tick. Une demande passe s'il contient
 * assez de jetons, sinon elle est ignorée.
 */
public final class TokenBucket {

    private final double capacity;
    private final double perTick;
    private double tokens;
    private long lastTick;

    public TokenBucket(double capacity, double perTick) {
        this.capacity = capacity;
        this.perTick = perTick;
        tokens = capacity;
    }

    public boolean tryTake(long now, int cost) {
        tokens = Math.min(capacity, tokens + Math.max(0, now - lastTick) * perTick);
        lastTick = now;
        if (cost > tokens) {
            return false;
        }
        tokens -= cost;
        return true;
    }
}
