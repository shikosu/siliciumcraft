package eu.teovidal.siliciumcraft.client.rack;

import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import net.minecraft.core.Direction;

/**
 * Repère de la face avant du bloc : {@code u} depuis la gauche et {@code v} depuis le bas, vus par le joueur qui fait
 * face au rack, en fractions de bloc. C'est le repère de {@link RackGeometry}.
 */
public final class RackFace {

    /** @param u bord gauche ; {@code v} bord bas */
    public record Area(double u, double v, double width, double height) {

        /** @return le point à ces parts de la largeur (depuis la gauche) et de la hauteur (depuis le bas) */
        public double[] at(double across, double up) {
            return new double[] {u + across * width, v + up * height};
        }
    }

    private RackFace() {
    }

    public static Area slot(int slot) {
        double width = (RackGeometry.RIGHT - RackGeometry.LEFT) / RackGeometry.COLUMNS;
        double height = (RackGeometry.TOP - RackGeometry.BOTTOM) / RackGeometry.ROWS;
        return new Area(RackGeometry.LEFT + slot % RackGeometry.COLUMNS * width,
                RackGeometry.TOP - (slot / RackGeometry.COLUMNS + 1) * height, width, height);
    }

    /** @return la place {u, v} d'une prise du panneau : dans le bord gauche du cadre, de haut en bas */
    public static double[] source(RackSource source) {
        double step = (RackGeometry.TOP - RackGeometry.BOTTOM) / RackSource.values().length;
        return new double[] {RackGeometry.LEFT / 2, RackGeometry.TOP - (source.ordinal() + 0.5) * step};
    }

    /**
     * @param front face avant du rack, horizontale
     * @param depth distance devant la face
     * @return le point en coordonnées du bloc, de 0 à 1
     */
    public static double[] toBlock(Direction front, double u, double v, double depth) {
        return switch (front) {
            case SOUTH -> new double[] {u, v, 1.0 + depth};
            case NORTH -> new double[] {1.0 - u, v, -depth};
            case WEST -> new double[] {-depth, v, u};
            case EAST -> new double[] {1.0 + depth, v, 1.0 - u};
            default -> throw new IllegalArgumentException("La face avant d'un rack est verticale : " + front);
        };
    }
}
