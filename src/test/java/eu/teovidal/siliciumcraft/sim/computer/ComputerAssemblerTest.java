package eu.teovidal.siliciumcraft.sim.computer;

import static eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler.Issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;

class ComputerAssemblerTest {

    private static final MacroSpec CPU_PLAN = MacroSpec.cpu(10_000, 20_000, 50_000_000);

    private static CardChip chip(MacroSpec macro, Lithography tier) {
        return new CardChip(new ChipKey(macro.fingerprint(), tier), Optional.of(macro));
    }

    private static CardContent memory(CardKind kind, MacroKind macro, Lithography tier) {
        return new CardContent(kind, Collections.nCopies(4, chip(MacroSpec.memory(macro), tier)));
    }

    private static final CardContent POWER = new CardContent(CardKind.POWER, List.of());
    private static final CardContent IO = new CardContent(CardKind.IO, List.of());
    private static final CardContent CPU =
            new CardContent(CardKind.CPU, List.of(chip(CPU_PLAN, Lithography.T2)));

    private static ComputerAssembler.Assembly assemble(CardContent... cards) {
        return ComputerAssembler.assemble(List.of(cards), CertificateLookup.NONE);
    }

    @Test
    @DisplayName("Alimentation et processeur sont le minimum")
    void minimum() {
        assertEquals(List.of(Issue.NO_POWER_CARD, Issue.NO_CPU_CARD), assemble().issues());
        assertEquals(List.of(Issue.NO_CPU_CARD), assemble(POWER).issues());
        ComputerAssembler.Assembly bare = assemble(POWER, CPU);
        assertTrue(bare.ready());
        assertEquals(0, bare.romBytes() + bare.ramBytes());
        assertFalse(bare.io());
        bare.spec(RomImage.EMPTY);
    }

    @Test
    @DisplayName("Ordinateur complet : quatre puces par mémoire, la plus lente fixe l'horloge")
    void full() {
        ComputerAssembler.Assembly computer = assemble(POWER, CPU, memory(CardKind.RAM, MacroKind.RAM, Lithography.T2),
                memory(CardKind.ROM, MacroKind.ROM, Lithography.T1), IO);
        assertTrue(computer.ready());
        assertEquals(32 * 1024, computer.ramBytes());
        assertEquals(16 * 1024, computer.romBytes());
        assertEquals(70_000, computer.ramAccessPs());
        assertEquals(450_000, computer.romAccessPs());
        assertTrue(computer.io());
        assertEquals(1.0e12 / computer.spec(RomImage.EMPTY).periodPs(), computer.frequencyHz(), 1.0e-6);
    }

    @Test
    @DisplayName("Cartes fausses")
    void refused() {
        assertEquals(List.of(Issue.DUPLICATE_CARD), assemble(POWER, POWER, CPU).issues());
        assertEquals(List.of(Issue.EMPTY_CPU_CARD),
                assemble(POWER, new CardContent(CardKind.CPU, List.of())).issues());
        assertEquals(List.of(Issue.BAD_RAM_CARD),
                assemble(POWER, CPU, memory(CardKind.RAM, MacroKind.ROM, Lithography.T1)).issues());
        CardContent mixed = new CardContent(CardKind.ROM, List.of(chip(MacroSpec.memory(MacroKind.ROM), Lithography.T1),
                chip(MacroSpec.memory(MacroKind.ROM), Lithography.T1), chip(MacroSpec.memory(MacroKind.ROM), Lithography.T1),
                chip(MacroSpec.memory(MacroKind.ROM), Lithography.T2)));
        assertEquals(List.of(Issue.BAD_ROM_CARD), assemble(POWER, CPU, mixed).issues());
    }

    @Test
    @DisplayName("Puce logique du joueur : seulement si elle est certifiée")
    void certificate() {
        ChipKey key = new ChipKey("abc", Lithography.T2);
        CardContent own = new CardContent(CardKind.CPU, List.of(new CardChip(key, Optional.empty())));
        assertEquals(List.of(Issue.NOT_CERTIFIED), assemble(POWER, own).issues());
        ComputerAssembler.Assembly certified = ComputerAssembler.assemble(List.of(POWER, own),
                asked -> asked.equals(key) ? Optional.of(CPU_PLAN.cpu(Lithography.T2)) : Optional.empty());
        assertTrue(certified.ready());
    }
}
