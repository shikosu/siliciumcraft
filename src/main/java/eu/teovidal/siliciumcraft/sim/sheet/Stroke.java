package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.List;

/**
 * Trait d'un symbole, en pas de grille autour de l'origine du composant. Ce sont des données :
 * l'écran décide comment les dessiner.
 */
public sealed interface Stroke {

    /** Ligne brisée, fermée si le premier et le dernier point sont égaux. */
    record Polyline(List<Vertex> vertices) implements Stroke {
        public Polyline {
            vertices = List.copyOf(vertices);
            if (vertices.size() < 2) {
                throw new IllegalArgumentException("Une ligne a au moins 2 points");
            }
        }
    }

    record Circle(double centerX, double centerY, double radius) implements Stroke {
    }

    /** Texte centré sur le point, toujours dessiné à l'endroit. */
    record Text(double x, double y, String text) implements Stroke {
    }

    /** Point d'une ligne brisée. */
    record Vertex(double x, double y) {
    }

    /** Ligne brisée donnée par ses coordonnées : {@code x1, y1, x2, y2…}. */
    static Polyline line(double... coordinates) {
        Vertex[] vertices = new Vertex[coordinates.length / 2];
        for (int i = 0; i < vertices.length; i++) {
            vertices[i] = new Vertex(coordinates[2 * i], coordinates[2 * i + 1]);
        }
        return new Polyline(List.of(vertices));
    }
}
