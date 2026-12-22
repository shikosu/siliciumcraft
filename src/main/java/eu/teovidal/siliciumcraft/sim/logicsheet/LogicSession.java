package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.logic.EventSimulator;
import eu.teovidal.siliciumcraft.sim.logic.RunResult;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Wire;

/**
 * Simulation interactive d'un plan logique : le joueur bascule les entrées, les horloges tournent.
 * Le moteur événementiel est assez rapide pour tourner sur le fil de l'écran, avec un budget.
 */
public final class LogicSession {

    /** Plus longue demi-période d'une horloge de test : 1 s, en picosecondes. */
    public static final long MAX_HALF_PERIOD_PS = 1_000_000_000_000L;

    private final CompiledLogic logic;
    private final EventSimulator simulator;
    /** Niveau et prochain front de chaque horloge. */
    private final Map<String, Signal> clockLevel = new HashMap<>();
    private final Map<String, Long> nextEdgePs = new HashMap<>();

    /** Toutes les entrées et toutes les horloges démarrent à 0. */
    public LogicSession(CompiledLogic logic) {
        this.logic = logic;
        this.simulator = new EventSimulator(logic.netlist());
        logic.netlist().inputs().forEach(port -> simulator.setInput(port.name(), Signal.LOW));
        logic.clocks().forEach((port, halfPeriodPs) -> {
            clockLevel.put(port, Signal.LOW);
            nextEdgePs.put(port, halfPeriodPs);
        });
    }

    /**
     * Applique une valeur à une entrée du circuit, à l'instant présent.
     *
     * @param value valeur, bit 0 = poids faible
     */
    public void setInput(String ref, int width, int value) {
        for (int bit = 0; bit < width; bit++) {
            simulator.setInput(CompiledLogic.portName(ref, width, bit),
                    (value >>> bit & 1) != 0 ? Signal.HIGH : Signal.LOW);
        }
    }

    /**
     * Avance la simulation, en produisant les fronts des horloges.
     *
     * @param durationPs durée simulée demandée
     * @param maxEvents  budget d'événements ; épuisé, la simulation s'arrête plus tôt
     * @return {@code true} si toute la durée a été simulée
     */
    public boolean advance(long durationPs, int maxEvents) {
        long targetPs = simulator.timePs() + durationPs;
        int budget = maxEvents;
        while (budget > 0) {
            long edgePs = nextEdge();
            RunResult result = simulator.runUntil(Math.min(edgePs, targetPs), budget);
            budget -= result.processedEvents();
            if (result.late()) {
                return false;
            }
            if (edgePs > targetPs) {
                return true;
            }
            for (Map.Entry<String, Long> next : nextEdgePs.entrySet()) {
                if (next.getValue() == edgePs) {
                    Signal level = clockLevel.get(next.getKey()) == Signal.HIGH ? Signal.LOW : Signal.HIGH;
                    clockLevel.put(next.getKey(), level);
                    simulator.setInput(next.getKey(), level);
                    next.setValue(edgePs + logic.clocks().get(next.getKey()));
                    budget--; // un front coûte aussi : une horloge trop rapide ne bloque rien
                }
            }
        }
        return false;
    }

    /**
     * Propage un changement pendant que le temps est arrêté : avance jusqu'à la stabilité sans
     * produire de front d'horloge. Un front dépassé est repoussé d'une demi-période.
     */
    public void settle(int maxEvents) {
        simulator.runUntilStable(maxEvents);
        nextEdgePs.replaceAll((port, edgePs) ->
                edgePs > simulator.timePs() ? edgePs : simulator.timePs() + logic.clocks().get(port));
    }

    /**
     * Avance jusqu'au prochain front d'horloge, puis jusqu'à juste avant le suivant : les sorties
     * montrent l'effet du front.
     *
     * @return {@code false} s'il n'y a pas d'horloge ou si le budget n'a pas suffi
     */
    public boolean stepEdge(int maxEvents) {
        return !nextEdgePs.isEmpty()
                && advance(nextEdge() - simulator.timePs(), maxEvents)
                && advance(nextEdge() - 1 - simulator.timePs(), maxEvents);
    }

    private long nextEdge() {
        return nextEdgePs.values().stream().mapToLong(Long::longValue).min().orElse(Long.MAX_VALUE);
    }

    public long timePs() {
        return simulator.timePs();
    }

    /** @return les valeurs d'une équipotentielle, bit de poids faible d'abord */
    public List<Signal> signals(int net) {
        return logic.wires().get(net).stream().map(simulator::signal).toList();
    }

    /** @return {@code true} si deux sorties se contredisent sur cette équipotentielle */
    public boolean isInConflict(int net) {
        return logic.wires().get(net).stream().anyMatch(simulator::isInConflict);
    }

    /** @return l'énergie de commutation dépensée depuis le début, en joules */
    public double switchingEnergyJ() {
        return simulator.switchingEnergyJ();
    }

    /** @return la valeur lue sur des fils, ou −1 si un bit n'est ni 0 ni 1 */
    public long value(List<Wire> wires) {
        long value = 0;
        for (int bit = 0; bit < wires.size(); bit++) {
            Signal signal = simulator.signal(wires.get(bit));
            if (signal != Signal.HIGH && signal != Signal.LOW) {
                return -1;
            }
            value |= (signal == Signal.HIGH ? 1L : 0L) << bit;
        }
        return value;
    }
}
