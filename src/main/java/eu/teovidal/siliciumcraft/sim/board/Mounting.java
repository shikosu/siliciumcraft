package eu.teovidal.siliciumcraft.sim.board;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Façon de monter un composant. Un composant <b>de surface</b> est posé sur sa pâte par une placeuse ; un
 * composant <b>traversant</b> passe ses pattes dans des trous, et se soude par-dessous.
 *
 * <p>Pour une puce, la nomenclature ne dit pas le boîtier : jusqu'à 40 broches, le joueur a le choix. Les deux
 * méthodes de partage reçoivent donc ce choix, {@code smallChipsInDip}.
 */
public final class Mounting {

    /**
     * Trop lourds ou trop fragiles pour une placeuse ({@code docs/14-INDUSTRIE.md}), ou vendus seulement en boîtier
     * à pattes : les deux JFET sont en TO-92,
     * et les capteurs (GL5528, MF52) des pièces à fils qui dépassent de la carte.
     */
    private static final Set<String> THROUGH_HOLE = Set.of("relay", "transformer", "vacuum_diode", "triode",
            "capacitor_polarized", "speaker", "jack", "jfet_n", "jfet_p", "ldr", "thermistor");

    private Mounting() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param kindId type du composant dans une nomenclature */
    public static boolean isThroughHole(String kindId) {
        return THROUGH_HOLE.contains(kindId);
    }

    /** @return les pièces montées en surface, celles de la placeuse */
    public static PartsList surface(PartsList parts, boolean smallChipsInDip) {
        return filter(parts, kind -> !isThroughHole(kind), chip -> !isDip(chip, smallChipsInDip));
    }

    /** @return les pièces traversantes, celles de l'inséreuse */
    public static PartsList throughHole(PartsList parts, boolean smallChipsInDip) {
        return filter(parts, Mounting::isThroughHole, chip -> isDip(chip, smallChipsInDip));
    }

    /** @return vrai si une puce de ce plan peut se mettre en DIP ou en QFP, au choix */
    public static boolean hasSmallChips(PartsList parts) {
        return parts.chips().stream().anyMatch(chip -> isDip(chip, true));
    }

    private static boolean isDip(PartsList.Chips chip, boolean smallChipsInDip) {
        return smallChipsInDip && ChipPackage.DIP.fits(chip.pins());
    }

    private static PartsList filter(PartsList parts, Predicate<String> kinds, Predicate<PartsList.Chips> chips) {
        Map<String, Integer> counts = parts.discrete().counts().entrySet().stream()
                .filter(line -> kinds.test(line.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return new PartsList(new Bom(counts), parts.chips().stream().filter(chips).toList(), parts.discreteGates());
    }
}
