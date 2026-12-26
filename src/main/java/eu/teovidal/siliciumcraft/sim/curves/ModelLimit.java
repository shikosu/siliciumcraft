package eu.teovidal.siliciumcraft.sim.curves;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Ce que les modèles du mod ne reproduisent pas dans un diagramme de Bode ({@code docs/04} §10), à dire au joueur. */
public enum ModelLimit {

    /** Pas de capacité entre l'entrée et la sortie : pas d'effet Miller, la bande est trop belle. */
    TRANSISTOR("npn", "pnp", "nmos", "pmos", "jfet_n", "jfet_p"),
    /** Un seul pôle : la marge de phase est trop belle. */
    OP_AMP("op_amp", "op_amp_audio");

    private final List<String> kinds;

    ModelLimit(String... kinds) {
        this.kinds = List.of(kinds);
    }

    /** @return les limites qui concernent ce schéma */
    public static List<ModelLimit> of(SchematicDesign design) {
        return Arrays.stream(values()).filter(limit -> design.parts().stream()
                .anyMatch(part -> limit.kinds.contains(part.kind()))).toList();
    }
}
