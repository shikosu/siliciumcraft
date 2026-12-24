package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;

/**
 * Ce qu'il faut avoir inventé pour recevoir le plan d'une puce à structure régulière : pas de saut d'ère par
 * craft ({@code docs/02-PROGRESSION.md}). Pour les puces numériques, seules les portes CMOS comptent, puisque
 * le silicium ne grave que des NMOS et des PMOS.
 *
 * <ul>
 * <li>RAM : une mémoire (verrou SR, verrou D ou bascule D) ;</li>
 * <li>ROM : une porte NAND ou NOR ;</li>
 * <li>CPU : NAND, XOR et bascule D. Sa vitesse vient de la NAND et de la bascule les plus rapides ;</li>
 * <li>régulateur, AOP, AOP audio et OTA : une porte à transistors bipolaires, comme les vraies puces.</li>
 * </ul>
 */
public final class MacroUnlock {

    private static final double AJ_PER_JOULE = 1.0e18;
    private static final long MAX_ENERGY_AJ = 1_000_000_000_000L;

    private MacroUnlock() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le plan que ces inventions permettent ; vide s'il en manque */
    public static Optional<MacroSpec> unlock(MacroKind kind, List<GateModel> inventions) {
        List<GateModel> cmos = inventions.stream().filter(DieReport::isCmos).toList();
        return switch (kind) {
            case RAM -> cmos.stream().anyMatch(gate -> gate.type().isMemory())
                    ? Optional.of(MacroSpec.memory(kind)) : Optional.empty();
            case ROM -> cmos.stream().anyMatch(gate -> gate.type() == GateType.NAND || gate.type() == GateType.NOR)
                    ? Optional.of(MacroSpec.memory(kind)) : Optional.empty();
            case CPU -> cpu(cmos);
            case REGULATOR, OP_AMP, OP_AMP_AUDIO, OTA -> inventions.stream().anyMatch(MacroUnlock::isBipolar)
                    ? Optional.of(MacroSpec.fixed(kind)) : Optional.empty();
        };
    }

    private static boolean isBipolar(GateModel gate) {
        Set<String> parts = gate.bom().counts().keySet();
        return parts.contains("npn") || parts.contains("pnp");
    }

    private static Optional<MacroSpec> cpu(List<GateModel> cmos) {
        Optional<GateSpecs> nand = fastest(cmos, GateType.NAND, Comparator.comparingLong(GateSpecs::propagationDelayPs));
        Optional<GateSpecs> register = fastest(cmos, GateType.D_FLIP_FLOP,
                Comparator.comparingLong(specs -> specs.clockToOutputPs() + specs.setupTimePs()));
        if (nand.isEmpty() || register.isEmpty() || cmos.stream().noneMatch(gate -> gate.type() == GateType.XOR)) {
            return Optional.empty();
        }
        long energyAj = Math.min(MAX_ENERGY_AJ, Math.round(nand.get().switchingEnergyJ() * AJ_PER_JOULE));
        return Optional.of(MacroSpec.cpu(Math.max(1, nand.get().propagationDelayPs()),
                register.get().clockToOutputPs() + register.get().setupTimePs(), energyAj));
    }

    private static Optional<GateSpecs> fastest(List<GateModel> gates, GateType type, Comparator<GateSpecs> order) {
        return gates.stream().filter(gate -> gate.type() == type).map(GateModel::specs).min(order);
    }
}
