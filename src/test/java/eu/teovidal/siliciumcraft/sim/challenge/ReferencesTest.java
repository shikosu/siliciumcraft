package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import eu.teovidal.siliciumcraft.sim.challenge.reference.ReferenceGates;
import eu.teovidal.siliciumcraft.sim.challenge.reference.References;
import eu.teovidal.siliciumcraft.sim.invention.CmosGates;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;

/** Chaque défi a une solution, et le catalogue annonce ses vraies mesures. */
class ReferencesTest {

    /** Écart admis avec le catalogue : le dernier des 3 chiffres gardés, si une machine arrondit autrement. */
    private static final double TOLERANCE = 0.01;

    static Stream<Challenge> challenges() {
        return ChallengeCatalog.all().stream();
    }

    static Measures passed(ChallengeVerdict verdict) {
        return assertInstanceOf(ChallengeVerdict.Passed.class, verdict).measures();
    }

    @ParameterizedTest
    @MethodSource("challenges")
    @DisplayName("La référence réussit, avec les mesures du catalogue")
    void referencePasses(Challenge challenge) {
        Measures measures = passed(References.run(challenge, 1));
        for (Metric metric : challenge.metrics()) {
            double expected = challenge.reference().get(metric).orElseThrow();
            assertEquals(expected, measures.get(metric).orElseThrow(), expected * TOLERANCE,
                    challenge.id() + " " + metric);
        }
        // Les essais aléatoires changent, pas les mesures : sinon deux passages se départageraient au hasard.
        assertEquals(measures, passed(References.run(challenge, 2)));
    }

    @ParameterizedTest
    @MethodSource("challenges")
    @DisplayName("La référence est un plan que le jeu accepterait")
    void referenceIsValid(Challenge challenge) {
        assertTrue((challenge.isLogic() ? LogicValidator.validate(References.logic(challenge))
                : DesignValidator.validate(References.analog(challenge))).isEmpty());
    }

    @Test
    @DisplayName("Les portes de référence sont celles que le banc d'invention mesure")
    void gatesAreRealInventions() {
        for (GateModel model : ReferenceGates.ALL) {
            GateModel invented = CmosGates.invent(1, model.type());
            GateSpecs measured = invented.specs();
            assertEquals(measured.propagationDelayPs(), model.specs().propagationDelayPs(), 1, model.name());
            assertEquals(measured.setupTimePs(), model.specs().setupTimePs(), 1, model.name());
            assertEquals(measured.clockToOutputPs(), model.specs().clockToOutputPs(), 1, model.name());
            assertEquals(1.0, model.specs().switchingEnergyJ() / measured.switchingEnergyJ(), 1.0e-3, model.name());
            assertEquals(1.0, model.specs().staticPowerW() / measured.staticPowerW(), 1.0e-3, model.name());
            assertEquals(measured.fanOut(), model.specs().fanOut(), model.name());
            assertEquals(invented.bom(), model.bom(), model.name());
        }
    }

    /**
     * Référence : src/test/resources/ltspice/ch1-astable-1khz.asc. Fréquences mesurées sur 9 périodes : 984,25 Hz
     * sous 4,5 V, 990,47 Hz sous 5 V et 995,54 Hz sous 5,5 V, où il prend 17,12 mW.
     */
    @Test
    @DisplayName("L'oscillateur : même fréquence et même puissance que LTspice")
    void oscillatorMatchesLtspice() {
        Measures measures = passed(References.run(ChallengeCatalog.find("oscillator").orElseThrow(), 1));
        assertEquals(1.0 - 0.98425, measures.get(Metric.ERROR).orElseThrow(), 5.0e-4);
        assertEquals(0.01712, measures.get(Metric.POWER).orElseThrow(), 0.01 * 0.01712);
    }

    /** f = 1 / (2π·R·C), et une pente de 20 dB par décade. */
    @Test
    @DisplayName("Le passe-bas : la coupure et l'atténuation du calcul")
    void lowPassMatchesTheory() {
        Measures measures = passed(References.run(ChallengeCatalog.find("low_pass").orElseThrow(), 1));
        double parallelOhm = 1.0 / (1.0 / 1.6e3 + 1.0 / 1.0e5); // vu du condensateur, la charge est en parallèle
        double cutoffHz = 1.0 / (2.0 * Math.PI * parallelOhm * 1.0e-7);
        assertEquals(cutoffHz / 1.0e3 - 1.0, measures.get(Metric.ERROR).orElseThrow(), 1.0e-4);
        double lostDb = 10.0 * Math.log10(1.0 + Math.pow(1.0e4 / cutoffHz, 2));
        assertEquals(lostDb, measures.get(Metric.REJECTION).orElseThrow(), 0.06);
    }
}
