package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.UnionFind;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Connexions d'une feuille, bit par bit : deux bits de même {@link #group} sont un seul fil. Les fils et
 * les étiquettes réunissent des équipotentielles entières, les éclateurs des bits choisis. Le compilateur
 * et l'empreinte silicium lisent tous deux le circuit ici.
 */
public final class BitWiring {

    private final NetMap nets;
    /** Premier « emplacement de bit » de chaque équipotentielle ; le dernier élément est le total. */
    private final int[] firstBit;
    private final UnionFind bits;

    private BitWiring(NetMap nets, int[] firstBit) {
        this.nets = nets;
        this.firstBit = firstBit;
        this.bits = new UnionFind(firstBit[nets.netCount()]);
    }

    /**
     * Une équipotentielle prend la largeur de sa plus large broche : à qui veut refuser des largeurs
     * différentes de le vérifier avant.
     *
     * @param pinsOf broches de chaque élément de la feuille
     */
    public static BitWiring of(NetMap nets, Map<LogicPart, List<LogicPin>> pinsOf) {
        int[] width = new int[nets.netCount()];
        pinsOf.forEach((part, pins) -> {
            for (LogicPin pin : pins) {
                int net = nets.netAt(part.positionOf(pin)).orElseThrow();
                width[net] = Math.max(width[net], pin.width());
            }
        });
        int[] first = new int[width.length + 1];
        for (int net = 0; net < width.length; net++) {
            first[net + 1] = first[net] + Math.max(1, width[net]); // fil sans broche : 1 bit
        }
        BitWiring wiring = new BitWiring(nets, first);
        pinsOf.forEach(wiring::join);
        return wiring;
    }

    /** @return le nombre d'emplacements de bit, avant réunion par les éclateurs */
    public int slotCount() {
        return firstBit[nets.netCount()];
    }

    /** @return le groupe de l'emplacement : même numéro, même fil */
    public int groupOfSlot(int slot) {
        return bits.root(slot);
    }

    /** @return le premier emplacement de l'équipotentielle ; {@code netCount} donne le total */
    public int firstSlot(int net) {
        return firstBit[net];
    }

    /** @return le groupe du bit {@code bit} d'une broche */
    public int group(LogicPart part, LogicPin pin, int bit) {
        return bits.root(slot(part, pin) + bit);
    }

    private int slot(LogicPart part, LogicPin pin) {
        return firstBit[nets.netAt(part.positionOf(pin)).orElseThrow()];
    }

    /** Un éclateur ne fait rien : il dit seulement que ce bit du bus et ce fil ne font qu'un. */
    private void join(LogicPart part, List<LogicPin> pins) {
        if (part.element() instanceof LogicElement.Splitter) {
            int bus = slot(part, pins.getFirst());
            for (int bit = 0; bit < pins.size() - 1; bit++) {
                bits.join(bus + bit, slot(part, pins.get(bit + 1)));
            }
        } else if (part.element() instanceof LogicElement.Slicer slicer) {
            int bus = slot(part, pins.getFirst());
            for (int i = 0; i < slicer.slices().size(); i++) {
                Slice slice = slicer.slices().get(i);
                if (!slice.fits(slicer.width())) {
                    continue; // refusée ailleurs ; rien à relier
                }
                // Le bit i de la tranche est le bit « bas + i » du bus ; une tranche liée n'a qu'un fil.
                int pin = slot(part, pins.get(i + 1));
                for (int bit = slice.low(); bit <= slice.high(); bit++) {
                    bits.join(bus + bit, pin + (slice.tied() ? 0 : bit - slice.low()));
                }
            }
        }
    }
}
