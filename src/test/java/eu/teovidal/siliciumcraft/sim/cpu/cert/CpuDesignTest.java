package eu.teovidal.siliciumcraft.sim.cpu.cert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.CompiledLogicBoard;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/** Un joueur peut-il dessiner, vérifier, graver et certifier un RV32I ? Le plan est celui de {@link CpuDesign}. */
class CpuDesignTest {

    /** Salle blanche supposée pour le rendement. */
    private static final int ISO_CLASS = 7;

    @Test
    @DisplayName("Le plan dessiné passe les contrôles du serveur, puis ceux de la gravure")
    void passesTheGameChecks() {
        LogicDesign design = CpuDesign.build();
        print(design.sheet());
        design.chips().forEach(CpuDesignTest::print);
        design.gateModels().forEach(model -> System.out.println(model.name() + " " + model.specs()));

        long start = System.nanoTime();
        assertEquals(List.of(), LogicValidator.validate(design)); // l'enregistrement sur le serveur
        System.out.printf("validate : %.0f ms%n", millis(start));
        start = System.nanoTime();
        Netlist netlist = SheetCompiler.compile(design).netlist();
        System.out.printf("SheetCompiler : %.0f ms, %d portes, %d fils%n", millis(start), netlist.gates().size(),
                netlist.wires().size());
        start = System.nanoTime();
        CompiledLogicBoard.compileDie(design); // boucles, sortance, taille
        System.out.printf("compileDie : %.0f ms%n", millis(start));
        assertTrue(CpuPorts.check(design).isEmpty());

        DieReport die = DieReport.of(design);
        System.out.println(die.transistors() + " transistors, " + die.pins() + " broches");
        assertEquals(DieReport.MAX_PINS, die.pins());
        // 206 signaux : la puce passe, mais le plan ne tient pas sur les faces d'une carte.
        assertTrue(Pinout.EMPTY.complete(BoardPort.of(design)).isEmpty());
        for (Lithography tier : Lithography.values()) {
            int added = 2 * tier.steps().size() * ChipYield.addedDefects(tier, ISO_CLASS); // insolation et procédé
            System.out.printf("%s : %.3f cm², %d par wafer, rendement %.1f %% (neuf), %.1f %% (refondu)%n", tier,
                    die.areaCm2(tier), die.diesPerWafer(tier),
                    100 * ChipYield.of(die.areaCm2(tier), ChipYield.NEW_WAFER_DEFECTS + added),
                    100 * ChipYield.of(die.areaCm2(tier), ChipYield.REFINED_WAFER_DEFECTS + added));
        }
    }

    @Test
    @DisplayName("L'empreinte silicium du processeur se calcule en quelques millisecondes")
    void fingerprintIsFast() {
        LogicDesign design = CpuDesign.build();
        String print = Fingerprint.silicon(design);
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 30; i++) {
            long start = System.nanoTime();
            assertEquals(print, Fingerprint.silicon(design));
            best = Math.min(best, System.nanoTime() - start);
        }
        System.out.printf("Fingerprint.silicon : %.1f ms%n", best / 1e6);
        assertTrue(best < 100_000_000L, "trop lent : " + best / 1e6 + " ms");
    }

    @Test
    @DisplayName("Le banc certifie le plan dessiné au tier 2 : 41 tests rv32ui et le programme aléatoire")
    void isCertified() {
        CertificationRun run = new CertificationRun(CpuDesign.build(), Lithography.T2, 1, Checkpoint.START);
        long start = System.nanoTime();
        CertificationReport report = run.advance(Integer.MAX_VALUE).orElseThrow();
        System.out.printf("certification : %.1f s, %d événements et évaluations%n", millis(start) / 1e3,
                run.totalWork());
        CpuCertificate certificate =
                assertInstanceOf(CertificationReport.Certified.class, report, report::toString).certificate();
        System.out.printf("période %d ps, f_max %.2f MHz, %s%n", run.periodPs(), 1e6 / run.periodPs(),
                certificate.spec());
        for (InstrClass family : InstrClass.values()) {
            assertEquals(CycleCosts.ONE, certificate.spec().cycles().of(family), family.name());
        }
    }

    private static double millis(long start) {
        return (System.nanoTime() - start) / 1e6;
    }

    private static void print(LogicSheet sheet) {
        System.out.printf("%-9s pièces %3d (portes %3d, puces %2d), fils %4d%n", sheet.name(), sheet.parts().size(),
                sheet.parts().stream().filter(part -> part.element() instanceof LogicElement.Gate).count(),
                sheet.parts().stream().filter(part -> part.element() instanceof LogicElement.Chip).count(),
                sheet.wires().size());
    }
}
