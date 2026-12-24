package eu.teovidal.siliciumcraft.sim.schematic;

/**
 * Paramètre réglable d'un type de composant.
 *
 * @param key          identifiant enregistré dans les schémas : ne jamais le renommer
 * @param unit         unité SI affichée (« Ω », « F »…), vide si le paramètre n'en a pas
 * @param defaultValue valeur à la pose
 * @param min          plus petite valeur acceptée
 * @param max          plus grande valeur acceptée
 * @param editorMax    plus grande valeur que l'éditeur laisse saisir. Plus basse que {@code max} quand une règle
 *                     est venue après coup : les plans déjà dessinés gardent leur valeur
 */
public record ParamSpec(String key, String unit, double defaultValue, double min, double max, double editorMax) {

    /** Paramètre dont toutes les valeurs acceptées peuvent être saisies. */
    public ParamSpec(String key, String unit, double defaultValue, double min, double max) {
        this(key, unit, defaultValue, min, max, max);
    }

    /** Réglage à deux positions, 0 ou 1. */
    static ParamSpec toggle(String key, boolean defaultOn) {
        return new ParamSpec(key, "", defaultOn ? 1.0 : 0.0, 0.0, 1.0);
    }

    /** @return {@code true} si la valeur est permise ; {@code NaN} ne l'est jamais */
    public boolean accepts(double value) {
        return value >= min && value <= max;
    }

    /** @return {@code true} si le joueur peut saisir cette valeur aujourd'hui */
    public boolean acceptsTyped(double value) {
        return value >= min && value <= editorMax;
    }
}
