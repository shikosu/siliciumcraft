package eu.teovidal.siliciumcraft.sim.invention;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Reason;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.InputLevels;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Measurement;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.OutputLoad;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Pull;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Response;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;

/**
 * Banc de test des portes (voir {@code docs/05-INVENTION.md}). Il applique toutes les
 * combinaisons d'entrées au circuit du joueur, reconnaît la porte, puis mesure ses
 * caractéristiques. Les circuits à mémoire sont confiés à {@link MemoryBench}.
 *
 * <p>Le calcul est pur. Il dure de quelques millisecondes à quelques secondes selon le circuit,
 * et son nombre de pas est plafonné : dans le jeu, il s'exécute sur un fil dédié, jamais sur
 * celui du serveur.
 */
public final class InventionBench {

    /**
     * Capacité ajoutée sur chaque grille et chaque base, en farads : 5 pF, valeur typique d'une
     * entrée CMOS (décision D29). L'aperçu de l'éditeur doit ajouter la même.
     */
    public static final double INPUT_CAPACITANCE_F = 5.0e-12;

    /** Sortance maximale annoncée (sans unité) : une entrée CMOS ne consomme presque rien. */
    static final int MAX_FAN_OUT = 50;

    /** Précision de la recherche des seuils d'entrée, en volts. */
    private static final double THRESHOLD_PRECISION_V = 1.0e-3;

    private static final double PS_PER_S = 1.0e12;
    /** Nombre d'entrées des mémoires : S et R, ou D et une horloge. */
    private static final int MEMORY_INPUTS = 2;

    private final TestFixture fixture;
    private final LogicFamily family;
    private final int inputCount;

    private InventionBench(GateUnderTest gate, LogicFamily family) {
        this.fixture = new TestFixture(gate, family);
        this.family = family;
        this.inputCount = gate.inputs().size();
    }

    /**
     * Teste un circuit.
     *
     * @param gate   circuit et broches
     * @param family famille visée, qui fixe VCC et les niveaux de sortie exigés
     * @return la porte inventée et ses mesures, ou la raison du refus
     */
    public static InventionReport test(GateUnderTest gate, LogicFamily family) {
        try {
            return new InventionBench(gate, family).run();
        } catch (RejectedException rejected) {
            return rejected.report();
        } catch (SingularMatrixException noSolution) {
            return new InventionReport.Rejected(Reason.NO_SOLUTION, switch (noSolution.kind()) {
                case FLOATING_NODES -> "Une partie du circuit n'est reliée à rien : cherchez une"
                        + " broche en l'air.";
                case VOLTAGE_SOURCE_LOOP -> "Court-circuit : une broche est reliée directement à"
                        + " une autre ou à la masse.";
                case NUMERICAL -> "Les valeurs des composants sont trop éloignées les unes des"
                        + " autres pour être calculées.";
            });
        } catch (NonConvergenceException notConverged) {
            return new InventionReport.Rejected(Reason.NOT_CONVERGED,
                    "La simulation ne converge pas : le circuit est peut-être instable.");
        }
    }

    private InventionReport run() {
        if (inputCount == MEMORY_INPUTS) {
            MemoryBench memory = new MemoryBench(fixture, family);
            if (memory.remembers()) { // à tester d'abord : en DC, un verrou D ressemble à une ET
                return memory.run();
            }
        }
        TruthTable table = measureTruthTable();
        GateType type = table.recognize().orElseThrow(() -> new RejectedException(
                Reason.UNKNOWN_FUNCTION, "Aucune porte connue n'a cette table de vérité : " + table));

        // NM = niveau garanti en sortie, comparé au niveau encore compris en entrée.
        double noiseMarginLowV = highestLowInput(table) - family.maxOutputLowV();
        double noiseMarginHighV = family.minOutputHighV() - lowestHighInput(table);
        if (!(noiseMarginLowV > 0.0 && noiseMarginHighV > 0.0)) {
            throw noNoiseMargin(noiseMarginLowV, noiseMarginHighV);
        }

        int fanOut = measureFanOut(table);
        Switching switching = measureSwitching(table);
        GateSpecs specs = GateSpecs.combinational(picoseconds(switching.delayS()),
                switching.energyJ(), staticPowerW(table), fanOut);
        return new InventionReport.Accepted(type, inputCount, family, specs,
                noiseMarginHighV, noiseMarginLowV);
    }

    static RejectedException noNoiseMargin(double lowV, double highV) {
        return new RejectedException(Reason.NO_NOISE_MARGIN, String.format("Marge de bruit insuffisante :"
                + " NM_L = %.2f V, NM_H = %.2f V. Une porte doit régénérer ses niveaux : ajoutez par"
                + " exemple deux inverseurs en sortie.", lowV, highV));
    }

    /** @return la durée en picosecondes, au moins 1 */
    static long picoseconds(double durationS) {
        return Math.max(1, Math.round(durationS * PS_PER_S));
    }

    // ---- Table de vérité -------------------------------------------------

    /**
     * Mesure la sortie deux fois par combinaison, avec un faible tirage vers VCC puis vers la
     * masse. Une sortie active l'ignore ; une sortie déconnectée le suit : c'est l'état Z.
     */
    private TruthTable measureTruthTable() {
        TruthTable shape = new TruthTable(inputCount, 0, 0);
        int ones = 0;
        int highImpedance = 0;
        for (int row = 0; row < shape.rows(); row++) {
            double pulledUpV = nominalOutput(row, Pull.UP);
            double pulledDownV = nominalOutput(row, Pull.DOWN);
            if (family.isHigh(pulledUpV) && family.isHigh(pulledDownV)) {
                ones |= 1 << row;
            } else if (family.isHigh(pulledUpV) && family.isLow(pulledDownV)) {
                highImpedance |= 1 << row;
            } else if (!(family.isLow(pulledUpV) && family.isLow(pulledDownV))) {
                throw new RejectedException(Reason.INVALID_LEVEL, String.format(
                        "Entrées %s : la sortie vaut %.2f V. En %s, il faut moins de %.2f V ou plus de %.2f V.",
                        shape.rowName(row), pulledDownV, family.name(),
                        family.maxOutputLowV(), family.minOutputHighV()));
            }
        }
        return new TruthTable(inputCount, ones, highImpedance);
    }

    private double nominalOutput(int row, Pull pull) {
        Measurement steady = fixture.measure(row, fixture.nominalLevels(), new OutputLoad(pull, 0.0));
        fixture.requireSurvival(steady);
        return steady.outputV();
    }

    /** Vérifie que toute la table tient encore avec d'autres niveaux d'entrée. */
    private boolean tableHolds(TruthTable table, InputLevels levels) {
        for (int row = 0; row < table.rows(); row++) {
            if (table.isHighImpedance(row)) {
                continue;
            }
            double outputV = fixture.measure(row, levels, OutputLoad.NONE).outputV();
            if (!(table.isHigh(row) ? family.isHigh(outputV) : family.isLow(outputV))) {
                return false;
            }
        }
        return true;
    }

    // ---- Marges de bruit ---------------------------------------------------

    /** V_IL,max : plus haute tension encore comprise comme un 0, par dichotomie. */
    private double highestLowInput(TruthTable table) {
        double goodV = 0.0;
        double badV = family.supplyV();
        while (badV - goodV > THRESHOLD_PRECISION_V) {
            double middleV = (goodV + badV) / 2.0;
            if (tableHolds(table, new InputLevels(middleV, family.supplyV()))) {
                goodV = middleV;
            } else {
                badV = middleV;
            }
        }
        return goodV;
    }

    /** V_IH,min : plus basse tension encore comprise comme un 1, par dichotomie. */
    private double lowestHighInput(TruthTable table) {
        double goodV = family.supplyV();
        double badV = 0.0;
        while (goodV - badV > THRESHOLD_PRECISION_V) {
            double middleV = (goodV + badV) / 2.0;
            if (tableHolds(table, new InputLevels(0.0, middleV))) {
                goodV = middleV;
            } else {
                badV = middleV;
            }
        }
        return goodV;
    }

    // ---- Consommation et sortance ------------------------------------------

    /** Puissance au repos : VCC × I_CC, en moyenne sur toutes les combinaisons. */
    private double staticPowerW(TruthTable table) {
        double sumA = 0.0;
        for (int row = 0; row < table.rows(); row++) {
            sumA += fixture.measure(row).supplyA();
        }
        return Math.max(0.0, family.supplyV() * sumA / table.rows());
    }

    /**
     * Plus grand nombre N d'entrées identiques que la sortie peut alimenter. On mesure le
     * courant d'une entrée à 1 et à 0, puis on charge la sortie avec N fois ce courant.
     */
    private int measureFanOut(TruthTable table) {
        double inputHighA = 0.0; // entre dans l'entrée : la sortie à 1 doit le fournir
        double inputLowA = 0.0;  // sort de l'entrée : la sortie à 0 doit l'absorber
        for (int row = 0; row < table.rows(); row++) {
            Measurement rest = fixture.measure(row);
            for (int i = 0; i < inputCount; i++) {
                if ((row >> i & 1) != 0) {
                    inputHighA = Math.max(inputHighA, rest.inputA(i));
                } else {
                    inputLowA = Math.max(inputLowA, -rest.inputA(i));
                }
            }
        }

        double sourcedA = inputHighA; // copies constantes, lisibles par la lambda
        double sunkA = inputLowA;
        return largestFanOut(inputs -> drives(table, inputs * sourcedA, inputs * sunkA));
    }

    /**
     * Cherche par dichotomie la plus grande sortance acceptée par {@code drives}.
     *
     * @throws RejectedException si la sortie ne pilote même pas une entrée
     */
    static int largestFanOut(IntPredicate drives) {
        if (drives.test(MAX_FAN_OUT)) {
            return MAX_FAN_OUT; // cas courant en CMOS : une entrée ne consomme rien
        }
        int good = 0;
        int bad = MAX_FAN_OUT;
        while (bad - good > 1) {
            int middle = (good + bad) / 2;
            if (drives.test(middle)) {
                good = middle;
            } else {
                bad = middle;
            }
        }
        if (good == 0) {
            throw new RejectedException(Reason.NO_FAN_OUT,
                    "La sortie est trop faible pour piloter une seule entrée de la même porte.");
        }
        return good;
    }

    private boolean drives(TruthTable table, double sourcedA, double sunkA) {
        for (int row = 0; row < table.rows(); row++) {
            if (table.isHighImpedance(row)) {
                continue;
            }
            boolean high = table.isHigh(row);
            OutputLoad load = new OutputLoad(null, high ? sourcedA : -sunkA);
            double outputV;
            try {
                outputV = fixture.measure(row, fixture.nominalLevels(), load).outputV();
            } catch (NonConvergenceException overloaded) {
                return false; // charge absurde pour cette sortie : elle ne tient pas
            }
            if (!(high ? family.isHigh(outputV) : family.isLow(outputV))) {
                return false;
            }
        }
        return true;
    }

    // ---- Commutation -------------------------------------------------------

    /**
     * @param delayS  t_pd, en secondes
     * @param energyJ énergie prise à l'alimentation par commutation, en joules
     */
    private record Switching(double delayS, double energyJ) {
    }

    /**
     * Essaie tous les changements d'une seule entrée qui font basculer la sortie. Le retard
     * retenu est le pire ; l'énergie est la moyenne, car montées et descentes alternent.
     */
    private Switching measureSwitching(TruthTable table) {
        double worstDelayS = 0.0;
        List<Response> switchings = new ArrayList<>();
        for (int from = 0; from < table.rows(); from++) {
            for (int i = 0; i < inputCount; i++) {
                int to = from ^ 1 << i;
                if (table.isHighImpedance(from) || table.isHighImpedance(to)
                        || table.isHigh(from) == table.isHigh(to)) {
                    continue;
                }
                Response response = fixture.settle(fixture.measure(from), to);
                double endV = response.end().outputV();
                if (!(table.isHigh(to) ? family.isHigh(endV) : family.isLow(endV))) {
                    throw new RejectedException(Reason.TOO_SLOW, "La sortie n'est pas stable une"
                            + " seconde après un changement d'entrée.");
                }
                worstDelayS = Math.max(worstDelayS, response.crossingS());
                switchings.add(response);
            }
        }
        return new Switching(worstDelayS, Response.meanEnergyJ(switchings));
    }
}
