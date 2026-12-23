package eu.teovidal.siliciumcraft.network;

/**
 * Limite de débit : un seau qui se remplit d'un montant fixe par unité de temps (tick ou
 * milliseconde, au choix de l'appelant). Une demande passe s'il contient
 * assez de jetons, sinon elle est ignorée.
 */
public final class TokenBucket {

    private final double capacity;
    private final double perUnit;
    private double tokens;
    private long lastTime;

    public TokenBucket(double capacity, double perUnit) {
        this.capacity = capacity;
        this.perUnit = perUnit;
        tokens = capacity;
    }

    public boolean tryTake(long now, int cost) {
        tokens = Math.min(capacity, tokens + Math.max(0, now - lastTime) * perUnit);
        lastTime = now;
        if (cost > tokens) {
            return false;
        }
        tokens -= cost;
        return true;
    }
}
