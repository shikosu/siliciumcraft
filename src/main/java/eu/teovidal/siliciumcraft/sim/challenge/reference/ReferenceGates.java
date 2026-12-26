package eu.teovidal.siliciumcraft.sim.challenge.reference;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;

/**
 * Portes des circuits de référence : les montages CMOS 5 V les plus simples, avec les caractéristiques que le
 * banc d'invention leur mesure. Un test les réinvente et compare.
 */
public final class ReferenceGates {

    /** Partie haute des identifiants : aucune invention de joueur (UUID aléatoire, version 4) ne l'a. */
    private static final long ID_SPACE = 0x5111C10_0000L;
    private static final int FAN_OUT = 50;

    public static final GateModel NOT = simple(1, GateType.NOT, 1, 3_005, 1.25e-10, 2.5e-8, 1);
    public static final GateModel NAND = simple(2, GateType.NAND, 2, 3_113, 1.25e-10, 2.687e-8, 2);
    public static final GateModel AND = simple(3, GateType.AND, 2, 8_658, 2.533e-10, 5.187e-8, 3);
    public static final GateModel OR = simple(4, GateType.OR, 2, 10_626, 2.532e-10, 5.187e-8, 3);
    public static final GateModel XOR = simple(5, GateType.XOR, 2, 22_438, 5.539e-10, 1.231e-7, 8);
    public static final GateModel D_FLIP_FLOP = model(6, GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(14_080, 30_619, 1.375e-9, 4.15e-7, FAN_OUT), 23);

    public static final List<GateModel> ALL = List.of(NOT, NAND, AND, OR, XOR, D_FLIP_FLOP);

    private ReferenceGates() {
    }

    /** @param pairs paires de transistors, un NMOS et un PMOS chacune */
    private static GateModel simple(int id, GateType type, int inputs, long delayPs, double energyJ, double staticW,
                                    int pairs) {
        return model(id, type, inputs, GateSpecs.combinational(delayPs, energyJ, staticW, FAN_OUT), pairs);
    }

    private static GateModel model(int id, GateType type, int inputs, GateSpecs specs, int pairs) {
        return new GateModel(new UUID(ID_SPACE, id), type.name(), type, inputs, specs,
                new Bom(Map.of("nmos", pairs, "pmos", pairs)));
    }
}
