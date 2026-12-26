package eu.teovidal.siliciumcraft.energy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.sim.grid.GridNetlist;
import eu.teovidal.siliciumcraft.sim.grid.GridSolution;
import eu.teovidal.siliciumcraft.sim.grid.GridSolver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Un réseau : un ensemble de câbles et d'appareils tous reliés entre eux (composante
 * connexe). Sa topologie est figée à la construction ; si un bloc est ajouté ou retiré,
 * {@link GridManager} jette le réseau et en reconstruit un ou plusieurs.
 *
 * <p>Modèle électrique : chaque bloc est un nœud du circuit. Le nœud d'un câble est au
 * centre du bloc, donc un demi-bloc de câble (R/2) le sépare de chacune de ses faces :
 * deux câbles voisins sont reliés par R/2 + R/2 = R, un câble et un appareil par R/2. Une
 * ligne de 50 câbles entre deux appareils vaut bien 50·R.
 */
final class GridNetwork implements NetworkIndex.Network<GridBlockEntity> {

    /** Blocs du réseau ; l'indice dans la liste est le numéro de nœud du circuit. */
    private final List<GridBlockEntity> nodes = new ArrayList<>();
    private final List<GridNetlist.Link> links = new ArrayList<>();

    /** Sources qui ne débitent que si leur chunk est simulé. */
    private final List<GridDeviceBlockEntity> tickedSources = new ArrayList<>();
    /** Pour chacune, ce que valait {@code canSupply()} au dernier calcul. */
    private boolean[] suppliedAtLastSolve;

    /** Évite de répéter la même erreur dans le journal ; remis à faux dès qu'un calcul réussit. */
    private boolean failureLogged;

    /** Vrai tant qu'au moins un câble est chaud ou en surintensité. */
    private boolean heating;

    /**
     * Construit le réseau qui contient {@code start}, par parcours en largeur de proche en
     * proche. Le parcours ne consulte que {@code members}, jamais le monde : il ne peut donc
     * pas provoquer le chargement d'un chunk voisin.
     *
     * @param start   bloc de départ
     * @param members tous les blocs de réseau chargés, par position
     */
    GridNetwork(GridBlockEntity start, Map<BlockPos, GridBlockEntity> members) {
        Map<BlockPos, Integer> indexOf = new HashMap<>();
        nodes.add(start);
        indexOf.put(start.getBlockPos(), 0);
        // La liste grandit pendant le parcours : elle sert aussi de file d'attente.
        for (int i = 0; i < nodes.size(); i++) {
            GridBlockEntity node = nodes.get(i);
            for (Direction side : Direction.values()) {
                GridBlockEntity neighbour = members.get(node.getBlockPos().relative(side));
                if (neighbour == null || !areLinked(node, side, neighbour)) {
                    continue;
                }
                Integer j = indexOf.get(neighbour.getBlockPos());
                if (j == null) {
                    j = nodes.size();
                    indexOf.put(neighbour.getBlockPos(), j);
                    nodes.add(neighbour);
                }
                if (i < j) { // chaque paire est vue deux fois, une depuis chaque bloc
                    double ohms = halfBlockOhm(node) + halfBlockOhm(neighbour);
                    links.add(new GridNetlist.Link(i, j, ohms > 0.0 ? ohms : CONTACT_OHM));
                }
            }
        }
        for (GridBlockEntity node : nodes) {
            if (node instanceof GridDeviceBlockEntity device && device.needsTickingToSupply()) {
                tickedSources.add(device);
            }
        }
        suppliedAtLastSolve = new boolean[tickedSources.size()];
    }

    /**
     * La zone simulée change quand les joueurs se déplacent, sans aucun évènement de bloc :
     * on compare donc à chaque tick. Coût : une recherche par source, rien pour les câbles.
     *
     * @return vrai si une source est entrée dans la zone simulée ou en est sortie
     */
    boolean supplyChanged() {
        for (int i = 0; i < tickedSources.size(); i++) {
            if (tickedSources.get(i).canSupply() != suppliedAtLastSolve[i]) {
                return true;
            }
        }
        return false;
    }

    /** Résistance du contact entre deux appareils {@link GridRelay} accolés, en ohms. */
    private static final double CONTACT_OHM = 0.01;

    /**
     * Il faut une prise de chaque côté, et un câble : deux appareils accolés ne se relient pas, sauf deux
     * {@link GridRelay}.
     */
    private static boolean areLinked(GridBlockEntity node, Direction side, GridBlockEntity neighbour) {
        return (node instanceof CableBlockEntity || neighbour instanceof CableBlockEntity
                || node instanceof GridRelay && neighbour instanceof GridRelay)
                && node.connectsTo(side) && neighbour.connectsTo(side.getOpposite());
    }

    private static double halfBlockOhm(GridBlockEntity node) {
        return node instanceof CableBlockEntity cable ? cable.spec().blockResistanceOhm() / 2.0 : 0.0;
    }

    @Override
    public List<GridBlockEntity> nodes() {
        return nodes;
    }

    boolean failureLogged() {
        return failureLogged;
    }

    void setFailureLogged(boolean failureLogged) {
        this.failureLogged = failureLogged;
    }

    /**
     * Calcule le réseau et distribue le résultat à tous ses blocs.
     *
     * <p>En cas d'échec (matrice singulière, non-convergence, réseau trop grand…), le réseau
     * passe « hors tension » : 0 V et 0 A partout. On intercepte volontairement toute
     * {@code RuntimeException} du calcul : elle ne doit jamais arrêter le serveur.
     */
    void solve() {
        GridNetlist netlist = new GridNetlist();
        GridTerminal[] terminals = new GridTerminal[nodes.size()]; // null pour un câble
        int[] terminalIndex = new int[nodes.size()]; // numéro de la source ou de la charge dans la netlist
        GridSolution solution;
        for (int i = 0; i < tickedSources.size(); i++) {
            suppliedAtLastSolve[i] = tickedSources.get(i).canSupply();
        }
        try {
            nodes.forEach(node -> netlist.addNode());
            links.forEach(link -> netlist.addLink(link.nodeA(), link.nodeB(), link.ohms()));
            for (int i = 0; i < nodes.size(); i++) {
                if (nodes.get(i) instanceof GridDeviceBlockEntity device) {
                    terminals[i] = device.canSupply() ? device.terminal() : GridTerminal.OPEN;
                    terminalIndex[i] = switch (terminals[i]) {
                        case GridTerminal.Source source -> netlist.addSource(i, source.emfV(), source.internalOhm());
                        case GridTerminal.Load load -> netlist.addLoad(i, load.ohms());
                        case GridTerminal.Open open -> -1;
                    };
                }
            }
            solution = GridSolver.solve(netlist);
        } catch (RuntimeException error) {
            if (!failureLogged) {
                SiliciumCraft.LOGGER.warn("Réseau d'énergie de {} blocs près de {} mis hors tension : {}",
                        nodes.size(), nodes.getFirst().getBlockPos().toShortString(), error.toString());
                failureLogged = true;
            }
            publishUnpowered();
            return;
        }
        failureLogged = false;
        publish(solution, terminals, terminalIndex);
    }

    private void publish(GridSolution solution, GridTerminal[] terminals, int[] terminalIndex) {
        // Un câble a jusqu'à six bras parcourus par des courants différents : on cumule |I| et I².
        double[] armSumA = new double[nodes.size()];
        double[] armSumA2 = new double[nodes.size()];
        for (int k = 0; k < links.size(); k++) {
            GridNetlist.Link link = links.get(k);
            double linkA = solution.linkCurrentA(k);
            for (int end : new int[] {link.nodeA(), link.nodeB()}) {
                armSumA[end] += Math.abs(linkA);
                armSumA2[end] += linkA * linkA;
            }
        }

        heating = false;
        for (int i = 0; i < nodes.size(); i++) {
            double voltageV = solution.voltageV(i);
            if (nodes.get(i) instanceof CableBlockEntity cable) {
                // Loi des nœuds : ce qui entre ressort, donc le courant traversant est la
                // moitié de la somme. Chaque bras dissipe (R/2)·I².
                cable.onGridSolved(voltageV, armSumA[i] / 2.0, halfBlockOhm(cable) * armSumA2[i]);
                heating |= cable.needsHeatUpdate();
            } else if (nodes.get(i) instanceof GridDeviceBlockEntity device) {
                device.onGridSolved(voltageV, switch (terminals[i]) {
                    case GridTerminal.Source source -> solution.sourceCurrentA(terminalIndex[i]);
                    case GridTerminal.Load load -> solution.loadCurrentA(terminalIndex[i]);
                    case GridTerminal.Open open -> 0.0;
                });
            } else { // contacteur, disjoncteur : traversé comme un câble, le multimètre doit pouvoir le lire
                nodes.get(i).setMeasurement(voltageV, armSumA[i] / 2.0);
                if (nodes.get(i) instanceof CircuitBreakerBlockEntity breaker) {
                    heating |= breaker.needsThermalUpdate();
                }
            }
        }
    }

    private void publishUnpowered() {
        heating = false;
        for (GridBlockEntity node : nodes) {
            if (node instanceof CableBlockEntity cable) {
                cable.onGridSolved(0.0, 0.0, 0.0);
                heating |= cable.needsHeatUpdate(); // un câble encore chaud continue de refroidir
            } else if (node instanceof GridDeviceBlockEntity device) {
                device.onGridSolved(0.0, 0.0);
            } else {
                node.setMeasurement(0.0, 0.0);
                if (node instanceof CircuitBreakerBlockEntity breaker) {
                    heating |= breaker.needsThermalUpdate(); // un bilame chaud continue de refroidir
                }
            }
        }
    }

    /**
     * Fait évoluer la chaleur des câbles et des bilames de disjoncteur d'un pas de temps. Ne coûte rien si
     * aucun n'est chaud ni parcouru par un courant qui l'échauffe.
     *
     * @param overheat {@code false} : les câbles ne font que refroidir, et rien ne fond
     * @param tripping reçoit les disjoncteurs qui déclenchent pendant ce pas
     * @return le câble qui fond pendant ce pas, ou {@code null}. Un seul à la fois : dans une
     *         ligne, tous les câbles chauffent pareil, mais le premier qui cède ouvre le
     *         circuit et sauve les autres, comme un fusible. Aucun si un disjoncteur déclenche :
     *         il agit le premier.
     */
    @Nullable
    CableBlockEntity updateHeat(double timeStepS, boolean overheat, List<CircuitBreakerBlockEntity> tripping) {
        if (!heating) {
            return null;
        }
        heating = false;
        int trippedBefore = tripping.size();
        CableBlockEntity melting = null;
        for (GridBlockEntity node : nodes) {
            if (node instanceof CableBlockEntity cable) {
                cable.updateHeat(timeStepS, overheat);
                heating |= cable.needsHeatUpdate();
                // Avec des sections mélangées, c'est la part de la limite atteinte qui désigne le plus exposé.
                if (overheat && cable.isMelting() && (melting == null || cable.heatFraction() > melting.heatFraction())) {
                    melting = cable;
                }
            } else if (node instanceof CircuitBreakerBlockEntity breaker) {
                if (breaker.updateThermal(timeStepS)) {
                    tripping.add(breaker);
                }
                heating |= breaker.needsThermalUpdate();
            }
        }
        return tripping.size() > trippedBefore ? null : melting;
    }
}
