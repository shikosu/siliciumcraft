package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Nœud (point de connexion électrique) d'un circuit, identifié par son indice.
 *
 * <p>Le nœud 0 est la <b>masse</b> : potentiel de référence (0 V), exclu des
 * inconnues du système MNA. Les autres nœuds sont créés par
 * {@link Circuit#addNode()}.
 *
 * <p>Un {@code record} est une classe immuable dont le compilateur génère le
 * constructeur, les accesseurs ({@code index()}), {@code equals}, {@code hashCode}
 * et {@code toString} <i>par valeur</i> : {@code new Node(2).equals(new Node(2))}
 * est vrai (comme un {@code record} C#).
 *
 * @param index indice du nœud (0 = masse)
 */
public record Node(int index) {

    /** Indice réservé à la masse. */
    public static final int GROUND_INDEX = 0;

    /** La masse : référence de potentiel, 0 V par définition. */
    public static final Node GROUND = new Node(GROUND_INDEX);

    /** Constructeur compact : validation exécutée avant l'affectation des champs. */
    public Node {
        if (index < 0) {
            throw new IllegalArgumentException("Indice de nœud négatif : " + index);
        }
    }

    /** @return {@code true} s'il s'agit de la masse */
    public boolean isGround() {
        return index == GROUND_INDEX;
    }
}
