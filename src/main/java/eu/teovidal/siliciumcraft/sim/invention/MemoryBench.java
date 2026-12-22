package eu.teovidal.siliciumcraft.sim.invention;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;

import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Reason;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.InputLevels;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Measurement;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.OutputLoad;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Pull;
import eu.teovidal.siliciumcraft.sim.invention.TestFixture.Response;
import eu.teovidal.siliciumcraft.sim.logic.GateLogic;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.Signal;

/**
 * Banc de test des mémoires : verrou SR, verrou D et bascule D (voir {@code docs/05-INVENTION.md}).
 *
 * <p>La sortie d'une mémoire dépend du passé : une table de vérité ne suffit pas, et le régime
 * continu a plusieurs solutions. Le banc envoie donc une <b>séquence</b> d'entrées, en transitoire,
 * et compare les sorties à celles de chaque mémoire théorique. L'état passe d'une étape à la
 * suivante par la charge des condensateurs.
 */
final class MemoryBench {

    private static final int START_ROW = 0b00;
    /**
     * Séquence de test : chaque chiffre est l'entrée qui change. À partir de {@link #START_ROW}, elle
     * passe par toutes les situations (entrées, état mémorisé, entrée qui change) des trois
     * mémoires, quel que soit l'ordre des broches ; {@code MemoryBenchTest} le vérifie.
     */
    private static final String FLIPS = "010011010010001011011001011";

    /** Précision des marges de bruit, en volts : chaque essai rejoue toute la séquence. */
    private static final double MARGIN_PRECISION_V = 0.1;
    /** Précision relative de t_setup (sans unité). */
    private static final double SETUP_PRECISION_REL = 0.05;
    /** Recherche de t_setup : première durée essayée, en secondes, puis facteur d'agrandissement. */
    private static final double FIRST_SETUP_S = 1.0e-12;
    private static final double SETUP_GROWTH = 4.0;

    private final TestFixture fixture;
    private final LogicFamily family;

    MemoryBench(TestFixture fixture, LogicFamily family) {
        this.fixture = fixture;
        this.family = family;
    }

    /**
     * Étape de la séquence, une fois la sortie stabilisée.
     *
     * @param previousRow entrées avant l'étape
     * @param row         entrées pendant l'étape
     */
    private record Phase(int previousRow, int row, Response response) {
        double outputV() {
            return response.end().outputV();
        }

        Measurement end() {
            return response.end();
        }
    }

    /**
     * Mémoire théorique, avec l'ordre des broches du joueur.
     *
     * @param swapped {@code true} si l'entrée 0 est R ou l'horloge, et l'entrée 1 est S ou D
     */
    record Hypothesis(GateType type, boolean swapped) {

        static final List<Hypothesis> ALL = List.of(
                new Hypothesis(GateType.SR_LATCH, false), new Hypothesis(GateType.SR_LATCH, true),
                new Hypothesis(GateType.D_LATCH, false), new Hypothesis(GateType.D_LATCH, true),
                new Hypothesis(GateType.D_FLIP_FLOP, false), new Hypothesis(GateType.D_FLIP_FLOP, true));

        /** @return l'état suivant ; {@code X} s'il n'est pas défini */
        Signal next(int previousRow, int row, Signal state) {
            Signal data = first(row);   // S ou D
            Signal clock = second(row); // R, E ou CLK
            return switch (type) {
                case SR_LATCH -> GateLogic.srLatch(data, clock, state);
                case D_LATCH -> GateLogic.dLatch(data, clock, state);
                case D_FLIP_FLOP -> GateLogic.dFlipFlop(data, second(previousRow), clock, state);
                default -> throw new IllegalStateException(type + " n'est pas une mémoire");
            };
        }

        /** @return les entrées à appliquer pour ces valeurs de D et de l'horloge */
        int row(boolean data, boolean clock) {
            boolean input0 = swapped ? clock : data;
            boolean input1 = swapped ? data : clock;
            return (input0 ? 1 : 0) | (input1 ? 2 : 0);
        }

        private Signal first(int row) {
            return bit(row, swapped ? 1 : 0);
        }

        private Signal second(int row) {
            return bit(row, swapped ? 0 : 1);
        }

        private static Signal bit(int row, int index) {
            return (row >> index & 1) != 0 ? Signal.HIGH : Signal.LOW;
        }
    }

    /** @return les entrées successives de la séquence, la première étant celle de la mise en route */
    static int[] rows() {
        int[] rows = new int[FLIPS.length() + 1];
        rows[0] = START_ROW;
        for (int i = 0; i < FLIPS.length(); i++) {
            rows[i + 1] = rows[i] ^ 1 << (FLIPS.charAt(i) - '0');
        }
        return rows;
    }

    // ---- Reconnaissance ---------------------------------------------------------

    /**
     * @return {@code true} si une même combinaison d'entrées donne un 0 et un 1 selon le passé. Le
     *         tirage vers la masse évite de prendre une sortie déconnectée (Z), qui garde sa charge,
     *         pour une mémoire
     */
    boolean remembers() {
        int lowRows = 0; // un bit par combinaison d'entrées
        int highRows = 0;
        for (Phase phase : play(fixture.nominalLevels(), new OutputLoad(Pull.DOWN, 0.0), always -> true)) {
            if (family.isLow(phase.outputV())) {
                lowRows |= 1 << phase.row();
            } else if (family.isHigh(phase.outputV())) {
                highRows |= 1 << phase.row();
            }
        }
        return (lowRows & highRows) != 0;
    }

    /**
     * Joue la séquence.
     *
     * @param goOn test appelé après chaque étape : {@code false} arrête la séquence
     */
    private List<Phase> play(InputLevels levels, OutputLoad load, Predicate<List<Phase>> goOn) {
        List<Phase> phases = new ArrayList<>();
        int previousRow = START_ROW;
        Measurement state = null; // mise sous tension : condensateurs vides
        for (int row : rows()) {
            Response response = fixture.respond(state, row, levels, load, TestFixture.SETTLE_S);
            phases.add(new Phase(previousRow, row, response));
            state = response.end();
            previousRow = row;
            if (!goOn.test(phases)) {
                break;
            }
        }
        return phases;
    }

    /** @return {@code true} si toutes les sorties observées sont celles de cette mémoire */
    private boolean matches(Hypothesis hypothesis, List<Phase> phases) {
        Signal state = Signal.X;
        for (Phase phase : phases) {
            state = hypothesis.next(phase.previousRow(), phase.row(), state);
            boolean wrong = state == Signal.HIGH && !family.isHigh(phase.outputV())
                    || state == Signal.LOW && !family.isLow(phase.outputV());
            if (wrong) {
                return false;
            }
        }
        return true;
    }

    // ---- Mesures ------------------------------------------------------------------

    /** Reconnaît la mémoire et la mesure. À n'appeler que si {@link #remembers()}. */
    InventionReport run() {
        List<Phase> phases = play(fixture.nominalLevels(), OutputLoad.NONE, always -> true);
        for (Phase phase : phases) {
            fixture.requireSurvival(phase.end());
            if (!family.isLow(phase.outputV()) && !family.isHigh(phase.outputV())) {
                throw new RejectedException(Reason.INVALID_LEVEL, String.format(
                        "Pendant la séquence, la sortie vaut %.2f V. En %s, il faut moins de %.2f V ou"
                                + " plus de %.2f V.", phase.outputV(), family.name(),
                        family.maxOutputLowV(), family.minOutputHighV()));
            }
        }
        Hypothesis memory = Hypothesis.ALL.stream().filter(h -> matches(h, phases)).findFirst()
                .orElseThrow(() -> new RejectedException(Reason.UNKNOWN_FUNCTION,
                        "Ce circuit a une mémoire, mais ce n'est ni un verrou SR actif à 1, ni un"
                                + " verrou D, ni une bascule D sur front montant."));

        requireStatic(phases);
        double noiseMarginLowV = highestLowInput(memory) - family.maxOutputLowV();
        double noiseMarginHighV = family.minOutputHighV() - lowestHighInput(memory);
        if (!(noiseMarginLowV > 0.0 && noiseMarginHighV > 0.0)) {
            throw InventionBench.noNoiseMargin(noiseMarginLowV, noiseMarginHighV);
        }
        return new InventionReport.Accepted(memory.type(), 2, family, measureSpecs(memory, phases),
                noiseMarginHighV, noiseMarginLowV);
    }

    /**
     * Refuse une mémoire dynamique : son état n'est qu'une charge dans un condensateur, et il
     * s'efface tout seul. Chaque situation (entrées et sortie) est maintenue jusqu'à ce que toute
     * charge isolée ait fui.
     */
    private void requireStatic(List<Phase> phases) {
        Set<Integer> checked = new HashSet<>();
        for (Phase phase : phases) {
            boolean high = family.isHigh(phase.outputV());
            if (!checked.add(phase.row() << 1 | (high ? 1 : 0))) {
                continue;
            }
            double heldV = fixture.respond(phase.end(), phase.row(), fixture.nominalLevels(),
                    OutputLoad.NONE, fixture.leakageS()).end().outputV();
            if (!(high ? family.isHigh(heldV) : family.isLow(heldV))) {
                throw new RejectedException(Reason.UNKNOWN_FUNCTION, "La mémoire s'efface toute seule :"
                        + " son état n'est qu'une charge dans un condensateur. Rebouclez la sortie pour"
                        + " qu'il s'entretienne.");
            }
        }
    }

    private GateSpecs measureSpecs(Hypothesis memory, List<Phase> phases) {
        double worstDelayS = 0.0;
        double supplySumA = 0.0;
        List<Response> switchings = new ArrayList<>();
        for (int i = 0; i < phases.size(); i++) {
            Phase phase = phases.get(i);
            supplySumA += phase.response().end().supplyA();
            if (i > 0 && family.isHigh(phase.outputV()) != family.isHigh(phases.get(i - 1).outputV())) {
                worstDelayS = Math.max(worstDelayS, phase.response().crossingS());
                switchings.add(phase.response());
            }
        }
        long delayPs = InventionBench.picoseconds(worstDelayS);
        double energyJ = Response.meanEnergyJ(switchings);
        double staticPowerW = Math.max(0.0, family.supplyV() * supplySumA / phases.size());
        int fanOut = measureFanOut(phases);
        if (memory.type() == GateType.SR_LATCH) {
            return GateSpecs.combinational(delayPs, energyJ, staticPowerW, fanOut);
        }
        double setupS = Math.max(measureSetup(memory, false), measureSetup(memory, true));
        return GateSpecs.clocked(InventionBench.picoseconds(setupS), delayPs, energyJ, staticPowerW,
                fanOut);
    }

    /** V_IL,max, par dichotomie sur toute la séquence. */
    private double highestLowInput(Hypothesis memory) {
        return threshold(0.0, family.supplyV(),
                lowV -> works(memory, new InputLevels(lowV, family.supplyV())));
    }

    /** V_IH,min, par dichotomie sur toute la séquence. */
    private double lowestHighInput(Hypothesis memory) {
        return threshold(family.supplyV(), 0.0, highV -> works(memory, new InputLevels(0.0, highV)));
    }

    /** @return la dernière tension acceptée en allant de {@code goodV}, acceptée, vers {@code badV} */
    private static double threshold(double goodV, double badV, DoublePredicate accepted) {
        while (Math.abs(badV - goodV) > MARGIN_PRECISION_V) {
            double middleV = (goodV + badV) / 2.0;
            if (accepted.test(middleV)) {
                goodV = middleV;
            } else {
                badV = middleV;
            }
        }
        return goodV;
    }

    private boolean works(Hypothesis memory, InputLevels levels) {
        try {
            // S'arrête à la première erreur : inutile de jouer la suite.
            return matches(memory, play(levels, OutputLoad.NONE, phases -> matches(memory, phases)));
        } catch (NonConvergenceException | UnstableException unstable) {
            return false;
        }
    }

    /** Charge la sortie dans chaque situation stable : elle doit garder son niveau, et son état. */
    private int measureFanOut(List<Phase> phases) {
        double inputHighA = 0.0; // entre dans l'entrée : la sortie à 1 doit le fournir
        double inputLowA = 0.0;  // sort de l'entrée : la sortie à 0 doit l'absorber
        for (Phase phase : phases) {
            for (int i = 0; i < 2; i++) {
                double inputA = phase.response().end().inputA(i);
                if ((phase.row() >> i & 1) != 0) {
                    inputHighA = Math.max(inputHighA, inputA);
                } else {
                    inputLowA = Math.max(inputLowA, -inputA);
                }
            }
        }
        double sourcedA = inputHighA;
        double sunkA = inputLowA;
        return InventionBench.largestFanOut(inputs -> phases.stream().allMatch(phase ->
                drives(phase, family.isHigh(phase.outputV()) ? inputs * sourcedA : -inputs * sunkA)));
    }

    private boolean drives(Phase phase, double loadA) {
        try {
            double outputV = fixture.respond(phase.end(), phase.row(), fixture.nominalLevels(),
                    new OutputLoad(null, loadA), TestFixture.SETTLE_S).end().outputV();
            return family.isHigh(phase.outputV()) ? family.isHigh(outputV) : family.isLow(outputV);
        } catch (NonConvergenceException | UnstableException overloaded) {
            return false; // charge absurde pour cette sortie : elle ne tient pas
        }
    }

    /**
     * t_setup : la plus courte durée entre un changement de D et le front qui la capture, telle que
     * la nouvelle valeur soit bien mémorisée.
     *
     * <pre>
     *   D    ____/‾‾‾‾‾‾‾‾        bascule D : CLK monte      verrou D : E descend
     *   CLK  _________/‾‾‾
     *            |◄──►| t_setup
     * </pre>
     *
     * @param data nouvelle valeur de D
     * @return la durée en secondes, à 5 % près
     */
    private double measureSetup(Hypothesis memory, boolean data) {
        boolean idleClock = memory.type() == GateType.D_LATCH; // verrou transparent, ou CLK à 0
        // Mémorise d'abord l'autre valeur, puis revient au repos.
        Measurement ready = null;
        for (boolean clock : new boolean[] {false, true, idleClock}) {
            ready = fixture.settle(ready, memory.row(!data, clock)).end();
        }

        double tooShortS = 0.0;
        double enoughS = FIRST_SETUP_S;
        while (!captures(memory, ready, data, idleClock, enoughS)) {
            tooShortS = enoughS;
            enoughS *= SETUP_GROWTH;
            if (enoughS > TestFixture.SETTLE_S) {
                throw new RejectedException(Reason.TOO_SLOW,
                        "D doit rester stable plus d'une seconde avant l'horloge.");
            }
        }
        // Une picoseconde suffit parfois : inutile de chercher plus court.
        while (enoughS > FIRST_SETUP_S && enoughS - tooShortS > SETUP_PRECISION_REL * enoughS) {
            double middleS = (tooShortS + enoughS) / 2.0;
            if (captures(memory, ready, data, idleClock, middleS)) {
                enoughS = middleS;
            } else {
                tooShortS = middleS;
            }
        }
        return enoughS;
    }

    private boolean captures(Hypothesis memory, Measurement ready, boolean data, boolean idleClock,
                             double setupS) {
        try {
            Measurement atEdge = fixture.respond(ready, memory.row(data, idleClock),
                    fixture.nominalLevels(), OutputLoad.NONE, setupS).end();
            double outputV = fixture.settle(atEdge, memory.row(data, !idleClock)).end().outputV();
            return data ? family.isHigh(outputV) : family.isLow(outputV);
        } catch (UnstableException undecided) {
            return false;
        }
    }
}
