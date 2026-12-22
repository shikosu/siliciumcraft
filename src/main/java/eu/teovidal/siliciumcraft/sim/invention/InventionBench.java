package eu.teovidal.siliciumcraft.sim.invention;

import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Reason;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Measurement;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.OutputLoad;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Pull;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;

/**
 * Banc de test des portes sans mémoire (voir {@code docs/05-INVENTION.md}). Il applique
 * toutes les combinaisons d'entrées au circuit du joueur, reconnaît la porte, puis mesure ses
 * caractéristiques.
 *
 * <p>Le calcul est pur et peut durer quelques dizaines de millisecondes : dans le jeu, il
 * s'exécute sur un fil dédié, jamais sur le fil du serveur.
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

    /** Durée du premier essai transitoire, en secondes ; multipliée par 4 tant que c'est trop court. */
    private static final double FIRST_HORIZON_S = 1.0e-9;
    private static final double HORIZON_GROWTH = 4.0;
    /** Au-delà d'une seconde, la porte est refusée (même limite que {@link GateSpecs#MAX_DELAY_PS}). */
    private static final double MAX_HORIZON_S = 1.0;
    private static final int STEPS_PER_HORIZON = 200;
    private static final double PS_PER_S = 1.0e12;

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
                case FLOATING_NODES -> "Une partie du circuit n'est reliée à rien : cherche une"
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
        TruthTable table = measureTruthTable();
        GateType type = table.recognize().orElseThrow(() -> new RejectedException(
                Reason.UNKNOWN_FUNCTION, "Aucune porte connue n'a cette table de vérité : " + table));

        // NM = niveau garanti en sortie, comparé au niveau encore compris en entrée.
        double noiseMarginLowV = highestLowInput(table) - family.maxOutputLowV();
        double noiseMarginHighV = family.minOutputHighV() - lowestHighInput(table);
        if (!(noiseMarginLowV > 0.0 && noiseMarginHighV > 0.0)) {
            throw new RejectedException(Reason.NO_NOISE_MARGIN, String.format(
                    "Marge de bruit insuffisante : NM_L = %.2f V, NM_H = %.2f V.",
                    noiseMarginLowV, noiseMarginHighV));
        }

        int fanOut = measureFanOut(table);
        Switching switching = measureSwitching(table);
        GateSpecs specs = GateSpecs.combinational(Math.max(1, Math.round(switching.delayS() * PS_PER_S)),
                switching.energyJ(), staticPowerW(table), fanOut);
        return new InventionReport.Accepted(type, inputCount, family, specs,
                noiseMarginHighV, noiseMarginLowV);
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
            if (isHigh(pulledUpV) && isHigh(pulledDownV)) {
                ones |= 1 << row;
            } else if (isHigh(pulledUpV) && isLow(pulledDownV)) {
                highImpedance |= 1 << row;
            } else if (!(isLow(pulledUpV) && isLow(pulledDownV))) {
                throw new RejectedException(Reason.INVALID_LEVEL, String.format(
                        "Entrées %s : la sortie vaut %.2f V. En %s, il faut moins de %.2f V ou plus de %.2f V.",
                        shape.rowName(row), pulledDownV, family.name(),
                        family.maxOutputLowV(), family.minOutputHighV()));
            }
        }
        return new TruthTable(inputCount, ones, highImpedance);
    }

    private double nominalOutput(int row, Pull pull) {
        return fixture.measure(row, 0.0, family.supplyV(), new OutputLoad(pull, 0.0)).outputV();
    }

    private boolean isLow(double outputV) {
        return outputV <= family.maxOutputLowV();
    }

    private boolean isHigh(double outputV) {
        return outputV >= family.minOutputHighV();
    }

    /** Vérifie que toute la table tient encore avec d'autres niveaux d'entrée. */
    private boolean tableHolds(TruthTable table, double lowV, double highV) {
        for (int row = 0; row < table.rows(); row++) {
            if (table.isHighImpedance(row)) {
                continue;
            }
            double outputV = fixture.measure(row, lowV, highV, OutputLoad.NONE).outputV();
            if (!(table.isHigh(row) ? isHigh(outputV) : isLow(outputV))) {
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
            if (tableHolds(table, middleV, family.supplyV())) {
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
            if (tableHolds(table, 0.0, middleV)) {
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

        int good = 0;
        int bad = MAX_FAN_OUT + 1;
        while (bad - good > 1) {
            int middle = (good + bad) / 2;
            if (drives(table, middle * inputHighA, middle * inputLowA)) {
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
                outputV = fixture.measure(row, 0.0, family.supplyV(), load).outputV();
            } catch (NonConvergenceException overloaded) {
                return false; // charge absurde pour cette sortie : elle ne tient pas
            }
            if (!(high ? isHigh(outputV) : isLow(outputV))) {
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
        double energySumJ = 0.0;
        int transitions = 0;
        for (int from = 0; from < table.rows(); from++) {
            for (int i = 0; i < inputCount; i++) {
                int to = from ^ 1 << i;
                if (table.isHighImpedance(from) || table.isHighImpedance(to)
                        || table.isHigh(from) == table.isHigh(to)) {
                    continue;
                }
                Switching one = measureTransition(from, to, table.isHigh(to));
                worstDelayS = Math.max(worstDelayS, one.delayS());
                energySumJ += one.energyJ();
                transitions++;
            }
        }
        return new Switching(worstDelayS, Math.max(0.0, energySumJ / transitions));
    }

    /**
     * Mesure une transition. L'échelle de temps du circuit est inconnue (nanosecondes en CMOS,
     * bien plus avec de gros condensateurs) : on allonge l'essai jusqu'à ce que la sortie soit
     * stabilisée à sa fin.
     */
    private Switching measureTransition(int from, int to, boolean rising) {
        double restA = fixture.measure(to).supplyA();
        for (double horizonS = FIRST_HORIZON_S; horizonS <= MAX_HORIZON_S; horizonS *= HORIZON_GROWTH) {
            double timeStepS = horizonS / STEPS_PER_HORIZON;
            TestFixture.Transition transition = fixture.transition(from, to, timeStepS);
            double halfV = family.supplyV() / 2.0;
            double previousV = fixture.measure(from).outputV();
            double crossingS = 0.0;
            double energyJ = 0.0;
            for (int n = 1; n <= STEPS_PER_HORIZON; n++) {
                Measurement now = transition.step();
                double outputV = now.outputV();
                if (previousV < halfV != outputV < halfV) {
                    // Passage à 50 % entre deux pas : interpolation linéaire.
                    double fraction = (halfV - previousV) / (outputV - previousV);
                    crossingS = transition.timeS() - timeStepS * (1.0 - fraction);
                }
                energyJ += family.supplyV() * (now.supplyA() - restA) * timeStepS;
                previousV = outputV;
            }
            if (rising ? isHigh(previousV) : isLow(previousV)) {
                return new Switching(crossingS, energyJ);
            }
        }
        throw new RejectedException(Reason.TOO_SLOW,
                "La sortie n'est pas stable une seconde après un changement d'entrée.");
    }
}
