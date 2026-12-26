package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Presse-papiers de l'éditeur logique : des pièces et des fils, avec le plan d'où ils viennent pour
 * retrouver leurs sous-circuits et leurs portes.
 *
 * @param source plan d'origine, tel qu'au moment de la copie
 * @param anchor coin haut gauche de la copie : c'est lui qui se pose sous la souris
 * @param owner  l'éditeur d'origine : dans le même plan, un sous-circuit retouché depuis la copie est
 *               repris dans son état actuel
 */
public record LogicClip(LogicDesign source, List<LogicPart> parts, List<WireSegment> wires, GridPoint anchor,
                        Object owner) {

    public LogicClip {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
    }

    /** Pourquoi un collage est refusé. */
    public enum Refusal {
        /** Puce de silicium : consultation seule. */
        READ_ONLY,
        /** Le sous-circuit se contiendrait lui-même. */
        RECURSION,
        /** Une horloge ne va que sur la feuille principale. */
        CLOCK,
        /** Porte que le joueur n'a pas inventée et qu'aucun plan transporté ne contient. */
        GATE,
        /** Sous-circuit introuvable, ou porte du même identifiant mais différente dans ce plan. */
        CONFLICT,
        /** Une limite de taille serait dépassée. */
        LIMIT
    }
}
