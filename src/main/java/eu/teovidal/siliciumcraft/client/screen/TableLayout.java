package eu.teovidal.siliciumcraft.client.screen;

import java.util.Arrays;
import java.util.List;

/**
 * Colonnes d'un tableau : les intitulés à gauche, le reste calé à droite, avec le même écart partout. C'est le plus grand
 * qui tienne dans la largeur, jusqu'à {@link #MAX_GAP}.
 *
 * <p>Classe sans import Minecraft, donc testable directement en JUnit.
 *
 * @param gap    écart entre deux textes voisins, en pixels ; 0 si le tableau est trop étroit
 * @param rights bord droit de chaque colonne, depuis la gauche du tableau, sans celle des intitulés
 */
record TableLayout(int gap, List<Integer> rights) {

    /** Au-delà, l'œil ne suit plus la ligne. */
    static final int MAX_GAP = 14;

    /**
     * @param width largeur disponible, en pixels
     * @param rows  largeur de chaque texte, ligne par ligne ; le premier est l'intitulé
     */
    static TableLayout of(int width, List<int[]> rows) {
        int columns = rows.getFirst().length - 1;
        int[] widest = new int[columns];
        for (int[] row : rows) {
            for (int column = 0; column < columns; column++) {
                widest[column] = Math.max(widest[column], row[column + 1]);
            }
        }
        int others = Arrays.stream(widest).skip(1).sum();
        // Un long intitulé ne gêne que la première valeur de sa ligne, pas la plus large de la colonne.
        int longest = rows.stream().mapToInt(row -> row[0] + row[1]).max().orElseThrow();
        int gap = Math.clamp((width - others - longest) / columns, 0, MAX_GAP);

        Integer[] rights = new Integer[columns];
        int right = width;
        for (int column = columns - 1; column >= 0; column--) {
            rights[column] = right;
            right -= widest[column] + gap;
        }
        return new TableLayout(gap, List.of(rights));
    }
}
