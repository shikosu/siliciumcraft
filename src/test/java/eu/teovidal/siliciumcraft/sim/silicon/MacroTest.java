package eu.teovidal.siliciumcraft.sim.silicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;

class MacroTest {

    private static final MacroSpec CPU = MacroSpec.cpu(10_000, 20_000, 50_000_000);

    private static List<MacroSpec> all() {
        return List.of(MacroSpec.memory(MacroKind.RAM), MacroSpec.memory(MacroKind.ROM), CPU,
                MacroSpec.fixed(MacroKind.REGULATOR), MacroSpec.fixed(MacroKind.OP_AMP),
                MacroSpec.fixed(MacroKind.OP_AMP_AUDIO), MacroSpec.fixed(MacroKind.OTA));
    }

    @Test
    @DisplayName("Capacités, broches et surfaces")
    void sizes() {
        MacroSpec ram = MacroSpec.memory(MacroKind.RAM);
        assertEquals(1024, ram.bytes(Lithography.T1));
        assertEquals(64 * 1024, ram.bytes(Lithography.T3));
        assertEquals(1024 * 8 * 6, ram.transistors(Lithography.T1));
        assertEquals(10 + 8 + 3 + 2, ram.pins(Lithography.T1));
        assertEquals(256 * 1024, MacroSpec.memory(MacroKind.ROM).bytes(Lithography.T3));
        assertEquals(169, CPU.pins(Lithography.T1));
        // Quatre fois plus dense que la logique : 49 152 transistors sur 1,23 cm² au lieu de 4,9.
        assertEquals(49_152 * 1.0e-4 / 4 + 23 * 4.0e-4, ram.die(Lithography.T1).areaCm2(Lithography.T1), 1.0e-12);
    }

    @Test
    @DisplayName("En salle blanche ISO 7, chaque wafer donne de quoi remplir une carte")
    void yields() {
        for (MacroSpec macro : all()) {
            for (Lithography tier : Lithography.values()) {
                DieReport die = macro.die(tier);
                int defects = ChipYield.NEW_WAFER_DEFECTS
                        + 2 * tier.steps().size() * ChipYield.addedDefects(tier, 7);
                double good = die.diesPerWafer(tier) * ChipYield.of(die.areaCm2(tier), defects);
                double needed = macro.kind() == MacroKind.CPU ? 1 : 4;
                assertTrue(good >= needed, macro.kind() + " " + tier + " : " + good + " puces bonnes");
                assertTrue(die.pins() <= DieReport.MAX_PINS);
            }
        }
    }

    @Test
    @DisplayName("Processeur : de meilleures portes et un tier plus fin montent l'horloge")
    void cpuSpeed() {
        long t1 = CPU.cpu(Lithography.T1).timing().periodPs(0, 0);
        // (20 ns + 40 × 10 ns) / 2, plus 5 % de marge.
        assertEquals(220_500, t1);
        assertTrue(CPU.cpu(Lithography.T3).timing().periodPs(0, 0) < t1 / 5);
        assertTrue(MacroSpec.cpu(20_000, 20_000, 0).cpu(Lithography.T1).timing().periodPs(0, 0) > t1);
        // La ROM lente finit par dominer : (100 ns de logique / 2 + 450 ns d'accès), plus 5 %.
        assertEquals(525_000, CPU.cpu(Lithography.T1).timing().periodPs(450_000, 200_000));
        assertNotEquals(CPU.fingerprint(), MacroSpec.cpu(20_000, 20_000, 0).fingerprint());
        assertThrows(IllegalStateException.class, () -> MacroSpec.memory(MacroKind.RAM).cpu(Lithography.T1));
        assertThrows(IllegalArgumentException.class, () -> new MacroSpec(MacroKind.RAM, 1, 0, 0));
    }

    @Test
    @DisplayName("Circuits analogiques : les broches sont celles du composant de l'éditeur")
    void analogPinsMatchTheComponents() {
        List<MacroKind> analog = Arrays.stream(MacroKind.values()).filter(MacroKind::isAnalog).toList();
        assertEquals(List.of(MacroKind.REGULATOR, MacroKind.OP_AMP, MacroKind.OP_AMP_AUDIO, MacroKind.OTA), analog);
        for (MacroKind kind : analog) {
            ComponentKind part = ComponentCatalog.find(kind.name().toLowerCase(Locale.ROOT)).orElseThrow();
            assertEquals(part.pins().size(), MacroSpec.fixed(kind).pins(Lithography.T1), kind.name());
        }
    }

    private static GateModel gate(GateType type, long delayPs, Map<String, Integer> parts) {
        GateSpecs specs = type.isMemory() ? GateSpecs.clocked(delayPs, delayPs, 1.0e-11, 0, 10)
                : GateSpecs.combinational(delayPs, 5.0e-11, 0, 10);
        return new GateModel(UUID.randomUUID(), type.name(), type, type.minInputs(), specs, new Bom(parts));
    }

    @Test
    @DisplayName("Plans débloqués par les inventions CMOS, avec la porte la plus rapide")
    void unlock() {
        Map<String, Integer> cmos = Map.of("nmos", 2, "pmos", 2);
        Map<String, Integer> rtl = Map.of("npn", 2, "resistor", 3);
        assertTrue(MacroUnlock.unlock(MacroKind.RAM, List.of(gate(GateType.NAND, 1, cmos))).isEmpty());
        assertTrue(MacroUnlock.unlock(MacroKind.RAM, List.of(gate(GateType.SR_LATCH, 1, cmos))).isPresent());
        assertTrue(MacroUnlock.unlock(MacroKind.ROM, List.of(gate(GateType.NOR, 1, rtl))).isEmpty());
        assertTrue(MacroUnlock.unlock(MacroKind.ROM, List.of(gate(GateType.NOR, 1, cmos))).isPresent());
        List<GateModel> owned = List.of(gate(GateType.NAND, 30_000, cmos), gate(GateType.NAND, 10_000, cmos),
                gate(GateType.NAND, 1_000, rtl), gate(GateType.D_FLIP_FLOP, 10_000, cmos));
        assertTrue(MacroUnlock.unlock(MacroKind.CPU, owned).isEmpty(), "il manque le XOR");
        List<GateModel> full = new java.util.ArrayList<>(owned);
        full.add(gate(GateType.XOR, 99_000, cmos));
        assertEquals(CPU, MacroUnlock.unlock(MacroKind.CPU, full).orElseThrow());
        for (MacroKind analog : List.of(MacroKind.REGULATOR, MacroKind.OP_AMP, MacroKind.OP_AMP_AUDIO,
                MacroKind.OTA)) {
            assertTrue(MacroUnlock.unlock(analog, List.of(gate(GateType.NOT, 1, cmos))).isEmpty());
            assertEquals(MacroSpec.fixed(analog),
                    MacroUnlock.unlock(analog, List.of(gate(GateType.NOT, 1, rtl))).orElseThrow());
        }
    }
}
