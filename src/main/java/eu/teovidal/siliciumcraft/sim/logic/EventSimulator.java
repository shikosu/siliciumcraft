package eu.teovidal.siliciumcraft.sim.logic;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Simulateur logique <b>événementiel</b> : une porte n'est recalculée que si une de
 * ses entrées change (voir {@code docs/06-SIMULATION-LOGIQUE.md}).
 *
 * <h2>Déroulement</h2>
 * <ol>
 *   <li>Prendre dans la file tous les événements de la date la plus proche et les
 *       appliquer aux fils ;</li>
 *   <li>réévaluer une seule fois chaque porte dont une entrée a changé ;</li>
 *   <li>si le résultat est nouveau, programmer la sortie à {@code t + retard}.</li>
 * </ol>
 * Traiter une date <b>en bloc</b> rend le résultat indépendant de l'ordre des
 * événements simultanés (c'est l'idée du « delta-cycle » de la VHDL). Si D et CLK
 * changent exactement à la même date, la bascule capture donc la nouvelle valeur de D.
 *
 * <h2>Modèle de retard : inertiel</h2>
 * Une porte réelle ne réagit pas à une impulsion plus courte que son temps de
 * propagation : sa sortie n'a pas le temps de basculer. Le simulateur fait de même,
 * comme {@code y <= a after 10 ns} en VHDL. Chaque porte a <b>au plus un</b> événement
 * en attente ; si ses entrées changent encore avant l'échéance, cet événement est
 * annulé et remplacé. (Le modèle « transport » conserverait toutes les impulsions,
 * même infiniment courtes.)
 *
 * <p>L'annulation est <b>paresseuse</b> : retirer un événement du milieu d'une
 * file à priorité coûte O(n). Il reste donc dans la file, et on l'ignore quand
 * il en sort (il compte tout de même dans le budget). Si les événements périmés
 * deviennent majoritaires, la file est purgée d'un coup : sa taille reste bornée.
 *
 * <h2>Budget</h2>
 * Le budget d'un appel compte les événements, <b>et</b> les évaluations de portes au-delà de ce qu'un
 * événement provoque d'ordinaire ({@value #FREE_EVALUATIONS_PER_EVENT} par événement, plus
 * {@value #FREE_EVALUATIONS_PER_DATE} par date). Un petit circuit ne paie donc que ses événements ; un front
 * d'horloge, un seul événement qui fait évaluer des milliers de bascules, paie ces bascules. Une date peut
 * être interrompue au milieu de ses évaluations : l'appel suivant les termine avant tout autre événement,
 * et le résultat est le même qu'avec un budget illimité.
 *
 * <h2>Éléments mémoire</h2>
 * Le retard inertiel vaut aussi pour le verrou SR : son état mémorisé est sa sortie
 * <b>actuelle</b>, donc une impulsion sur S ou R plus courte que t_pd est ignorée.
 * À l'inverse, un verrou D ou une bascule D mémorise la valeur <b>capturée</b> : une
 * fois capturée, elle le reste et sortira après t_clk→q, même si l'horloge ou la
 * validation retombe avant.
 *
 * <h2>État initial</h2>
 * À t = 0, les sorties de portes valent X et les entrées du circuit valent Z (rien
 * n'est branché). Une bascule démarre donc à X : comme en vrai, il faut un reset.
 *
 * <p>Classe non protégée contre les accès simultanés : un simulateur appartient à un seul fil.
 */
public final class EventSimulator {

    /** Plus grande date simulée : ~106 jours, avec la marge d'un retard maximal. */
    public static final long MAX_TIME_PS = Long.MAX_VALUE - GateSpecs.MAX_DELAY_PS;

    /**
     * Évaluations comprises dans le prix d'un événement (sans unité) : la sortance usuelle d'une porte.
     * Une évaluation coûte plusieurs fois moins qu'un événement.
     */
    public static final int FREE_EVALUATIONS_PER_EVENT = 4;
    /** Évaluations offertes à chaque date (sans unité) : un minuscule circuit démarre sans rien payer. */
    public static final int FREE_EVALUATIONS_PER_DATE = 4;

    /** En dessous de ce nombre d'événements périmés, la file n'est jamais purgée. */
    private static final int MIN_STALE_EVENTS_TO_PURGE = 1_024;

    /**
     * Changement à venir d'une source. Un événement périmé se reconnaît à son identité ({@code ==}), pas à
     * son contenu : deux événements égaux restent distincts.
     *
     * @param timePs date du changement
     * @param source indice de la source (voir {@link #sourceValues})
     * @param value  nouvelle valeur de la source
     */
    private record Event(long timePs, int source, Signal value) {
    }

    private final Netlist netlist;
    private final EventQueue<Event> queue = new EventQueue<>();
    private long timePs;
    /** Événements annulés encore présents dans la file. */
    private int staleEvents;

    // --- Sources : tout ce qui pilote un fil -----------------------------------
    // Indices 0 … gates-1 : sorties des portes ; puis ports d'entrée ; puis constantes.
    private final Signal[] sourceValues;
    /** Fil (nœud) piloté par chaque source. */
    private final int[] sourceWires;
    private final Map<String, Integer> inputSources = new HashMap<>();

    // --- Fils (l'indice est celui du fil) ---------------------------------------
    private final Signal[] wireValues;
    private final int[][] wireSources;
    /** Portes qui lisent chaque fil. */
    private final int[][] wireReaders;
    /** Date du dernier changement de valeur de chaque fil. */
    private final long[] changedAtPs;

    // --- Netlist recopiée en tableaux : aucune liste à parcourir pendant la simulation
    private final GateType[] types;
    private final int[][] gateInputs;
    private final long[] delaysPs;
    /** Tableau de travail par nombre d'entrées, pour évaluer une porte sans rien allouer. */
    private final Signal[][] scratch = new Signal[5][];

    // --- Portes (l'indice est celui de la porte dans la netlist) ----------------
    /**
     * Dernier résultat calculé : la valeur que la sortie a, ou aura après le retard.
     * Pour un verrou D ou une bascule D, c'est la valeur mémorisée.
     */
    private final Signal[] targets;
    /** L'unique événement en attente de chaque porte, ou null. */
    private final Event[] pending;
    /** Horloge vue à l'évaluation précédente (bascules D seulement). */
    private final Signal[] previousClocks;

    // --- Travail restant pour la date en cours ----------------------------------
    private final GateSet touchedGates;
    private final BitSet touchedWires = new BitSet();

    /** Évaluations offertes qui restent pour la date en cours. */
    private int freeEvaluations = FREE_EVALUATIONS_PER_DATE;
    /** Vrai si le budget s'est épuisé pendant les évaluations d'une date : à finir avant tout. */
    private boolean evaluating;
    /** Événements sortis de la file plus portes évaluées, depuis la création. */
    private long workCount;

    // --- Statistiques -------------------------------------------------------------
    private final long[] toggleCounts;
    /** Dernier niveau 0 ou 1 atteint par la sortie, pour compter les commutations. */
    private final Signal[] lastLevels;
    private final Set<Wire> conflicts = new LinkedHashSet<>();

    /** @param netlist circuit à simuler ; la simulation démarre à t = 0 */
    public EventSimulator(Netlist netlist) {
        this.netlist = netlist;
        List<Gate> gates = netlist.gates();
        int gateCount = gates.size();
        int sourceCount = gateCount + netlist.inputs().size() + netlist.constants().size();

        sourceValues = new Signal[sourceCount];
        sourceWires = new int[sourceCount];
        wireValues = new Signal[netlist.wires().size()];
        changedAtPs = new long[wireValues.length];
        targets = filled(gateCount, Signal.X);
        previousClocks = filled(gateCount, Signal.X);
        lastLevels = filled(gateCount, Signal.X);
        pending = new Event[gateCount];
        toggleCounts = new long[gateCount];

        touchedGates = new GateSet(gateCount);
        types = new GateType[gateCount];
        gateInputs = new int[gateCount][];
        delaysPs = new long[gateCount];
        for (int g = 0; g < gateCount; g++) {
            Gate gate = gates.get(g);
            types[g] = gate.type();
            delaysPs[g] = gate.delayPs();
            gateInputs[g] = gate.inputs().stream().mapToInt(wire -> netlist.node(wire).index()).toArray();
        }
        for (int arity = 1; arity < scratch.length; arity++) {
            scratch[arity] = new Signal[arity];
        }

        int[] sourcesOfWire = new int[wireValues.length];
        int source = 0;
        for (Gate gate : gates) {
            connectSource(source++, gate.output(), Signal.X);
        }
        for (Port input : netlist.inputs()) {
            inputSources.put(input.name(), source);
            connectSource(source++, input.wire(), Signal.Z);
        }
        for (Constant constant : netlist.constants()) {
            connectSource(source++, constant.wire(), constant.value());
        }
        for (int wire : sourceWires) {
            sourcesOfWire[wire]++;
        }
        wireSources = new int[wireValues.length][];
        wireReaders = new int[wireValues.length][];
        for (int w = 0; w < wireValues.length; w++) {
            wireSources[w] = new int[sourcesOfWire[w]];
            wireReaders[w] = netlist.readers(netlist.wires().get(w)).stream().mapToInt(Integer::intValue)
                    .toArray();
        }
        for (int s = sourceCount - 1; s >= 0; s--) {
            wireSources[sourceWires[s]][--sourcesOfWire[sourceWires[s]]] = s;
        }

        for (int w = 0; w < wireValues.length; w++) {
            wireValues[w] = resolveSources(w);
        }
        touchedGates.addAll(); // au démarrage, toutes les portes sont à évaluer
        for (int w = 0; w < wireValues.length; w++) {
            if (wireSources[w].length > 1) {
                touchedWires.set(w);
            }
        }
    }

    /**
     * Reprend une simulation sauvegardée. La date repart de 0 ; les commutations et les
     * conflits aussi, comme après {@link #resetStatistics()}.
     *
     * @param netlist la même netlist que celle de la simulation sauvegardée
     * @param state   état rendu par {@link #save()}
     * @throws IllegalArgumentException si l'état ne correspond pas à cette netlist
     */
    public EventSimulator(Netlist netlist, SimulatorState state) {
        this(netlist);
        int gateCount = targets.length;
        int drivenCount = gateCount + netlist.inputs().size(); // les constantes ne changent jamais
        requireState(state.sources().size() == drivenCount && state.targets().size() == gateCount
                && state.previousClocks().size() == gateCount);
        for (int source = 0; source < drivenCount; source++) {
            sourceValues[source] = state.sources().get(source);
        }
        for (int g = 0; g < gateCount; g++) {
            targets[g] = state.targets().get(g);
            previousClocks[g] = state.previousClocks().get(g);
            lastLevels[g] = sourceValues[g].isDefined() ? sourceValues[g] : Signal.X;
        }
        for (SimulatorState.Change change : state.changes()) {
            int source = change.source();
            requireState(source >= 0 && source < drivenCount
                    && change.delayPs() >= 0 && change.delayPs() <= MAX_TIME_PS);
            Event event = schedule(change.delayPs(), source, change.value());
            if (source < gateCount) {
                requireState(pending[source] == null && change.value() == targets[source]);
                pending[source] = event;
            }
        }
        for (int g = 0; g < gateCount; g++) {
            // Sans cet événement, la sortie resterait bloquée sur son ancienne valeur.
            requireState((pending[g] != null) == (targets[g] != sourceValues[g]));
        }
        for (int w = 0; w < wireValues.length; w++) {
            wireValues[w] = resolveSources(w);
        }
        // Le constructeur a noté toutes les portes « à évaluer » : sans effet sur celles dont
        // les entrées n'ont pas bougé, et nécessaire si le budget s'était épuisé en pleine date.
        // Cette réévaluation est offerte : facturée, un petit budget n'avancerait plus après une reprise.
        freeEvaluations = gateCount;
    }

    /**
     * Photographie l'état du circuit, pour le sauvegarder avec un chunk par exemple.
     *
     * @return de quoi reprendre la simulation exactement où elle en est
     */
    public SimulatorState save() {
        if (evaluating) {
            // Un état à moitié évalué ne se reprendrait pas à l'identique. Terminer ne change rien au
            // résultat : le temps n'avance pas, et aucune entrée de cette date n'est encore appliquée.
            finishCurrentDate(0, Integer.MAX_VALUE);
        }
        List<SimulatorState.Change> changes = queue.toList().stream()
                .filter(event -> !isStale(event))
                .map(event -> new SimulatorState.Change(
                        event.timePs() - timePs, event.source(), event.value()))
                .toList();
        int drivenCount = targets.length + netlist.inputs().size();
        return new SimulatorState(List.of(sourceValues).subList(0, drivenCount), List.of(targets),
                List.of(previousClocks), changes);
    }

    // =========================================================================
    // Commande
    // =========================================================================

    /**
     * Change une entrée à la date actuelle. L'effet n'est visible qu'après le prochain
     * appel à {@link #runUntil} ou {@link #runUntilStable}.
     *
     * @param portName nom d'un port d'entrée
     * @param value    nouvelle valeur ; {@link Signal#Z} débranche l'entrée
     */
    public void setInput(String portName, Signal value) {
        scheduleInput(portName, value, timePs);
    }

    /**
     * Programme le changement d'une entrée, par exemple pour dessiner une horloge.
     *
     * @param portName nom d'un port d'entrée
     * @param value    nouvelle valeur
     * @param atPs     date du changement, en picosecondes (pas dans le passé)
     */
    public void scheduleInput(String portName, Signal value, long atPs) {
        Integer source = inputSources.get(portName);
        if (source == null) {
            throw new IllegalArgumentException("Port d'entrée inconnu : « " + portName + " »");
        }
        requireReachable(atPs);
        schedule(atPs, source, value);
    }

    /**
     * Fait avancer la simulation jusqu'à une date, sans dépasser un budget.
     *
     * <p>Si le budget est épuisé, la méthode s'arrête sur l'événement en cours et
     * renvoie {@code late = true}. Dans le monde, on demande à chaque tick
     * {@code runUntil(timePs() + 50 ms, budget)} : une carte trop lourde prend du
     * retard sur le temps réel (elle « rame ») au lieu de ralentir le serveur.
     *
     * @param targetPs  date à atteindre, en picosecondes
     * @param maxEvents budget de l'appel : événements, plus évaluations en surnombre (voir la classe)
     * @return la date atteinte et l'éventuel retard
     */
    public RunResult runUntil(long targetPs, int maxEvents) {
        requireReachable(targetPs);
        RunResult result = processEvents(targetPs, maxEvents);
        if (result.late()) {
            return result;
        }
        timePs = targetPs; // plus rien ne se passe avant la date demandée
        return new RunResult(timePs, result.processedEvents(), false);
    }

    /**
     * Fait avancer la simulation jusqu'à ce que plus rien ne change. La date atteinte
     * est celle du dernier événement : elle donne le temps d'établissement du circuit.
     *
     * @param maxEvents nombre maximal d'événements ; un circuit qui oscille l'épuise
     *                  toujours et renvoie {@code late = true}
     * @return la date atteinte et l'éventuel retard
     */
    public RunResult runUntilStable(int maxEvents) {
        return processEvents(MAX_TIME_PS, maxEvents);
    }

    // =========================================================================
    // Lecture
    // =========================================================================

    /** @return événements sortis de la file plus portes évaluées depuis la création : le travail réel */
    public long workCount() {
        return workCount;
    }

    /** @return date du dernier changement de valeur de ce fil, en picosecondes ; 0 s'il n'a pas changé */
    public long lastChangePs(Wire wire) {
        return changedAtPs[netlist.node(wire).index()];
    }

    /** @return date simulée actuelle, en picosecondes */
    public long timePs() {
        return timePs;
    }

    /**
     * @param wire fil de la netlist
     * @return valeur actuelle du fil
     */
    public Signal signal(Wire wire) {
        return wireValues[netlist.node(wire).index()];
    }

    /**
     * @param portName nom d'un port de sortie
     * @return valeur actuelle de la sortie
     */
    public Signal output(String portName) {
        for (Port output : netlist.outputs()) {
            if (output.name().equals(portName)) {
                return signal(output.wire());
            }
        }
        throw new IllegalArgumentException("Port de sortie inconnu : « " + portName + " »");
    }

    /**
     * @param wire fil de la netlist
     * @return {@code true} si une source impose 0 et une autre 1 en ce moment (court-circuit)
     */
    public boolean isInConflict(Wire wire) {
        boolean low = false;
        boolean high = false;
        for (int source : wireSources[netlist.node(wire).index()]) {
            low |= sourceValues[source] == Signal.LOW;
            high |= sourceValues[source] == Signal.HIGH;
        }
        return low && high;
    }

    /**
     * @return les fils qui ont connu un court-circuit, même bref, depuis le début ou
     *         le dernier {@link #resetStatistics()}, et ceux qui y sont encore
     *         (vue non modifiable)
     */
    public Set<Wire> conflicts() {
        return Collections.unmodifiableSet(conflicts);
    }

    /**
     * Nombre de commutations d'une porte. On compte chaque arrivée à un niveau 0 ou 1
     * <b>opposé</b> au dernier niveau atteint ; quitter X au démarrage ne compte pas, et
     * 0 → Z → 1 compte pour une commutation.
     *
     * @param gateName nom complet de la porte, par ex. {@code fa0/xor1}
     * @return nombre de commutations depuis le début ou le dernier {@link #resetStatistics()}
     */
    public long toggleCount(String gateName) {
        return toggleCounts[netlist.gateIndex(gateName)];
    }

    /**
     * Énergie dynamique : somme sur les portes de (énergie par commutation × nombre de
     * commutations). Divisée par la durée simulée et ajoutée à
     * {@link Netlist#staticPowerW()}, elle donne la puissance moyenne (docs/06, « Puissance »).
     *
     * @return énergie en joules depuis le début ou le dernier {@link #resetStatistics()}
     */
    public double switchingEnergyJ() {
        double totalJ = 0.0;
        for (int g = 0; g < toggleCounts.length; g++) {
            totalJ += toggleCounts[g] * netlist.gates().get(g).specs().switchingEnergyJ();
        }
        return totalJ;
    }

    /**
     * Remet à zéro les commutations et la liste des conflits (l'état du circuit est
     * conservé). Un court-circuit toujours présent reste dans la liste.
     */
    public void resetStatistics() {
        Arrays.fill(toggleCounts, 0);
        conflicts.removeIf(wire -> !isInConflict(wire));
    }

    /** @return taille de la file, événements annulés compris (pour les tests) */
    int queuedEventCount() {
        return queue.size();
    }

    // =========================================================================
    // Moteur
    // =========================================================================

    /**
     * Boucle principale. Les portes touchées ne sont évaluées qu'une fois tous les
     * événements de la date en cours appliqués. Comme un retard vaut au moins 1 ps, une
     * évaluation n'ajoute jamais d'événement à cette même date.
     *
     * <p>Si le budget s'épuise au milieu d'une date, les portes restant à évaluer sont
     * notées dans {@link #touchedGates} : l'appel suivant reprend sans rien perdre.
     */
    private RunResult processEvents(long targetPs, int maxEvents) {
        if (maxEvents < 1) {
            throw new IllegalArgumentException("Budget invalide (>= 1 requis) : " + maxEvents);
        }
        int spent = 0;
        while (true) {
            Event next = queue.peek();
            if (evaluating || next == null || next.timePs() > timePs) {
                spent = finishCurrentDate(spent, maxEvents);
                if (evaluating) {
                    return new RunResult(timePs, spent, true);
                }
                next = queue.peek(); // les évaluations ont pu programmer des événements
            }
            if (next == null || next.timePs() > targetPs) {
                return new RunResult(timePs, spent, false);
            }
            if (spent >= maxEvents) {
                return new RunResult(timePs, spent, true);
            }
            queue.remove();
            spent++;
            workCount++;
            if (isStale(next)) {
                staleEvents--; // annulé : ni le temps ni les fils ne changent
                continue;
            }
            timePs = next.timePs();
            freeEvaluations += FREE_EVALUATIONS_PER_EVENT;
            apply(next);
        }
    }

    /** Applique un événement : la source change, puis son fil, et les portes qui le lisent sont notées. */
    private void apply(Event event) {
        int source = event.source();
        sourceValues[source] = event.value();
        if (source < pending.length) { // la source est une porte
            pending[source] = null;
            countToggle(source, event.value());
        }

        int wire = sourceWires[source];
        if (wireSources[wire].length > 1) { // un seul pilote ne peut pas se court-circuiter
            touchedWires.set(wire);
        }
        Signal resolved = resolveSources(wire);
        if (resolved != wireValues[wire]) {
            wireValues[wire] = resolved;
            changedAtPs[wire] = timePs;
            for (int reader : wireReaders[wire]) {
                touchedGates.add(reader);
            }
        }
    }

    /**
     * Tous les événements de la date sont appliqués : relève les conflits et évalue les portes, tant que
     * le budget le permet.
     *
     * @return le budget consommé, évaluations en surnombre comprises
     */
    private int finishCurrentDate(int spent, int maxEvents) {
        for (int w = touchedWires.nextSetBit(0); w >= 0; w = touchedWires.nextSetBit(w + 1)) {
            Wire wire = netlist.wires().get(w);
            if (isInConflict(wire)) {
                conflicts.addAll(netlist.wiresOfNode(wire));
            }
        }
        touchedWires.clear();

        evaluating = false;
        for (int g = touchedGates.first(); g >= 0; g = touchedGates.first()) {
            if (freeEvaluations > 0) {
                freeEvaluations--;
            } else if (spent < maxEvents) {
                spent++;
            } else {
                evaluating = true;
                return spent;
            }
            touchedGates.remove(g);
            workCount++;
            updateGate(g);
        }
        freeEvaluations = FREE_EVALUATIONS_PER_DATE;
        return spent;
    }

    /** Réévalue une porte et programme sa sortie selon le modèle inertiel. */
    private void updateGate(int g) {
        Signal target = evaluate(g);
        if (target == targets[g]) {
            return; // la sortie a déjà cette valeur, ou l'aura à la date déjà prévue
        }
        targets[g] = target;

        // Les entrées ont changé avant l'échéance : l'événement prévu n'aura pas lieu.
        if (pending[g] != null) {
            pending[g] = null;
            staleEvents++;
            purgeStaleEvents();
        }
        if (target != sourceValues[g]) {
            pending[g] = schedule(timePs + delaysPs[g], g, target);
        }
    }

    /** Calcule la sortie d'une porte à partir des valeurs actuelles de ses fils d'entrée. */
    private Signal evaluate(int g) {
        int[] wires = gateInputs[g];
        Signal first = wireValues[wires[0]];
        // État mémorisé : la sortie actuelle pour le verrou SR (retard inertiel), la
        // valeur capturée (targets[g]) pour le verrou D et la bascule D.
        return switch (types[g]) {
            case SR_LATCH -> GateLogic.srLatch(first, wireValues[wires[1]], sourceValues[g]);
            case D_LATCH -> GateLogic.dLatch(first, wireValues[wires[1]], targets[g]);
            case D_FLIP_FLOP -> {
                Signal previousClock = previousClocks[g];
                Signal clock = wireValues[wires[1]];
                previousClocks[g] = clock;
                yield GateLogic.dFlipFlop(first, previousClock, clock, targets[g]);
            }
            case BUFFER, NOT, NAND, NOR, AND, OR, XOR, XNOR, TRI_STATE -> {
                Signal[] inputs = scratch[wires.length];
                for (int i = 0; i < wires.length; i++) {
                    inputs[i] = wireValues[wires[i]];
                }
                yield GateLogic.combinational(types[g], inputs);
            }
        };
    }

    private Event schedule(long atPs, int source, Signal value) {
        Event event = new Event(atPs, source, value);
        queue.add(atPs, event);
        return event;
    }

    /** @return {@code true} pour un événement de porte annulé ou remplacé depuis sa création */
    private boolean isStale(Event event) {
        return event.source() < pending.length && pending[event.source()] != event;
    }

    /**
     * Retire les événements périmés quand ils forment plus de la moitié de la file.
     * Le parcours est en O(n), mais il faut au moins n/2 annulations pour le redéclencher :
     * le coût par annulation reste constant.
     */
    private void purgeStaleEvents() {
        if (staleEvents > MIN_STALE_EVENTS_TO_PURGE && staleEvents > queue.size() / 2) {
            queue.removeIf(this::isStale);
            staleEvents = 0;
        }
    }

    private void countToggle(int g, Signal value) {
        if (!value.isDefined()) {
            return;
        }
        if (value == lastLevels[g].not()) {
            toggleCounts[g]++;
        }
        lastLevels[g] = value;
    }

    /** @return valeur du fil : résolution de toutes ses sources (Z s'il n'en a aucune) */
    private Signal resolveSources(int wireIndex) {
        int[] sources = wireSources[wireIndex];
        if (sources.length == 1) {
            return sourceValues[sources[0]];
        }
        Signal result = Signal.Z;
        for (int source : sources) {
            result = result.resolve(sourceValues[source]);
        }
        return result;
    }

    private void connectSource(int source, Wire wire, Signal initialValue) {
        sourceValues[source] = initialValue;
        sourceWires[source] = wire.index();
    }

    private static void requireState(boolean consistent) {
        if (!consistent) {
            throw new IllegalArgumentException("État sauvegardé incompatible avec cette netlist");
        }
    }

    private void requireReachable(long datePs) {
        if (datePs < timePs || datePs > MAX_TIME_PS) {
            throw new IllegalArgumentException("Date hors limites : " + datePs + " ps (date actuelle : "
                    + timePs + " ps, maximum : " + MAX_TIME_PS + " ps)");
        }
    }

    private static Signal[] filled(int size, Signal value) {
        Signal[] signals = new Signal[size];
        Arrays.fill(signals, value);
        return signals;
    }
}
