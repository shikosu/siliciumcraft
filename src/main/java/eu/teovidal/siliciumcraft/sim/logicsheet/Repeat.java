package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;

/**
 * Répétition d'une porte ou d'un sous-circuit, comme un tableau d'instances en Verilog : N copies, et
 * chaque broche de w bits devient un bus de N × w bits, dont la copie k prend les bits k·w à k·w + w − 1.
 * Une entrée <b>commune</b> (horloge, sélection) garde ses w bits et va à toutes les copies.
 *
 * @param copies nombre de copies, 1 sans répétition
 * @param common noms des entrées communes : le nom du port d'un sous-circuit ; pour une porte, celui de
 *               la broche (« CLK », « E ») ou son rang à partir de 1 quand elle n'en a pas
 */
public record Repeat(int copies, List<String> common) {

    public static final int MAX_COPIES = 32;
    public static final Repeat ONCE = new Repeat(1, List.of());

    public Repeat {
        common = copies == 1 ? List.of() : List.copyOf(common); // sans copie, rien n'est commun à personne
    }

    public boolean isValid() {
        return copies >= 1 && copies <= MAX_COPIES && common.size() <= LogicLimits.MAX_PARTS
                && common.stream().allMatch(name -> name.length() <= LogicLimits.MAX_REF_LENGTH);
    }
}
