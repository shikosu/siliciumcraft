package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.Optional;

/** Empilements du four à diffusion : trois couches de haut en bas donnent un semi-conducteur. */
public final class DiffusionStack {

    /** Ce que contient une couche. */
    public enum Layer {
        /** Silicium dopé N. */
        N,
        /** Silicium dopé P. */
        P,
        /** Oxyde de grille d'un MOSFET. */
        OXIDE,
        /** Matière luminescente : la couche qui fait d'une jonction une DEL. */
        PHOSPHOR,
        /** Rien. */
        NONE
    }

    private DiffusionStack() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'identifiant de composant obtenu ; vide si cet empilement ne donne rien */
    public static Optional<String> product(Layer top, Layer middle, Layer bottom) {
        return Optional.ofNullable(switch (top.name() + " " + middle.name() + " " + bottom.name()) {
            case "N P N" -> "npn";
            case "P N P" -> "pnp";
            case "N OXIDE N" -> "nmos";
            case "P OXIDE P" -> "pmos";
            case "P N NONE" -> "diode";
            // La même jonction, avec une troisième couche : surdopée N⁺ (zener) ou émissive (DEL).
            case "P N N" -> "zener";
            case "P N PHOSPHOR" -> "led";
            // JFET : contacts N⁺ de source et de drain en haut, canal N, grille P dessous (et l'inverse pour le P).
            // Le N est l'empilement du zener retourné ; le zener n'a que deux pattes, les contacts changent de place.
            case "N N P" -> "jfet_n";
            case "P P N" -> "jfet_p";
            default -> null;
        });
    }
}
