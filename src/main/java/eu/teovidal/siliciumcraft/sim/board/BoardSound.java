package eu.teovidal.siliciumcraft.sim.board;

import java.util.Objects;

import eu.teovidal.siliciumcraft.sim.schematic.Part;

/**
 * Son qu'une carte demande au monde de jouer.
 *
 * @param part  composant du schéma qui le produit
 * @param kind  nature du son
 * @param pitch hauteur, au sens de Minecraft (1 = son d'origine)
 */
public record BoardSound(Part part, Kind kind, float pitch) {

    /** Nature d'un son. */
    public enum Kind {
        /** Contact d'un relais. */
        CLICK,
        /** Ronfleur. */
        BUZZ
    }

    public BoardSound {
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(kind, "kind");
        if (!(pitch > 0.0f) || Float.isInfinite(pitch)) {
            throw new IllegalArgumentException("Hauteur de son invalide : " + pitch);
        }
    }
}
