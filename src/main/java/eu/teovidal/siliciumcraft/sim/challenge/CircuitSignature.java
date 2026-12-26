package eu.teovidal.siliciumcraft.sim.challenge;

import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.logic.Constant;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Port;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/**
 * Empreinte d'un <b>circuit</b>, et non de son dessin : elle sert à reconnaître un plan déjà classé. Déplacer
 * une pièce, la renommer, permuter les deux entrées d'une NAND, ranger des portes dans un sous-circuit, ajouter une
 * porte qui ne sert à rien, un ampèremètre ou une sortie que le défi ne demande pas : rien de cela ne la change.
 *
 * <p>Le circuit est un graphe dont les sommets sont les pièces et les nœuds. Chaque sommet reçoit un numéro
 * tiré de sa nature, puis, à chaque tour, un nouveau numéro tiré du sien et de ceux de ses voisins : c'est le
 * raffinement de couleurs de Weisfeiler et Leman. L'empreinte est un SHA-256 des numéros finaux, triés. Deux
 * circuits identiques ont toujours la même ; l'inverse peut faillir sur des graphes très réguliers, sans
 * gravité ici.
 */
final class CircuitSignature {

    /** Tours de raffinement : un sommet connaît son voisinage jusqu'à cette distance. */
    private static final int ROUNDS = 24;
    /** Chiffres significatifs gardés pour la valeur d'un composant. */
    private static final MathContext VALUE_PRECISION = new MathContext(3);

    /** Rôles communs à toutes les broches interchangeables d'une pièce. */
    private static final int ANY_INPUT = 0;
    private static final int OUTPUT = -1;

    /** Une pièce reliée à un nœud ; {@code role} distingue les broches qui ne sont pas interchangeables. */
    private record Link(int node, int role) {
    }

    private record Piece(long nature, List<Link> links) {
    }

    private record Named(int node, String name) {
    }

    private static final String RAIL = "rail:";

    private final List<Piece> pieces = new ArrayList<>();
    private final Set<Named> named = new HashSet<>();
    /** Nœuds reliés à un port du circuit. */
    private final Set<Integer> ports = new HashSet<>();
    /** Numéro de départ de chaque nœud : son nom pour un port ou une alimentation, 0 sinon. */
    private final long[] nodeNature;

    private CircuitSignature(int nodes) {
        nodeNature = new long[nodes];
    }

    // ---- Circuit logique ----------------------------------------------------------------

    /** Seules comptent les portes dont une sortie demandée par le défi dépend. */
    static String of(Netlist netlist, List<ChallengePort> ports) {
        List<Port> outputs = netlist.outputs().stream().filter(port -> isAsked(ports, port.name())).toList();
        CircuitSignature signature = new CircuitSignature(netlist.wires().size());
        for (Port port : netlist.inputs()) {
            signature.name(port.wire().index(), "in:" + port.name());
        }
        for (Constant constant : netlist.constants()) {
            signature.name(constant.wire().index(), "constant:" + constant.value());
        }
        for (Port port : outputs) {
            signature.name(port.wire().index(), "out:" + port.name());
        }
        for (Gate gate : usefulGates(netlist, outputs)) {
            boolean ordered = switch (gate.type()) {
                case TRI_STATE, SR_LATCH, D_LATCH, D_FLIP_FLOP -> true;
                case BUFFER, NOT, NAND, NOR, AND, OR, XOR, XNOR -> false;
            };
            List<Link> links = new ArrayList<>();
            links.add(new Link(gate.output().index(), OUTPUT));
            for (int pin = 0; pin < gate.inputs().size(); pin++) {
                links.add(new Link(gate.inputs().get(pin).index(), ordered ? pin : ANY_INPUT));
            }
            signature.pieces.add(new Piece(hash(gate.type() + " " + gate.specs()), links));
        }
        return signature.digest();
    }

    /** @param name nom d'un port ; un fil de bus porte son rang, comme « S[3] » */
    private static boolean isAsked(List<ChallengePort> ports, String name) {
        int bracket = name.indexOf('[');
        String port = bracket < 0 ? name : name.substring(0, bracket);
        return ports.stream().anyMatch(asked -> asked.name().equals(port));
    }

    private static List<Gate> usefulGates(Netlist netlist, List<Port> outputs) {
        Map<Integer, List<Gate>> drivers = new HashMap<>();
        netlist.gates().forEach(gate ->
                drivers.computeIfAbsent(gate.output().index(), wire -> new ArrayList<>()).add(gate));
        boolean[] seen = new boolean[netlist.wires().size()];
        Deque<Integer> toVisit = new ArrayDeque<>();
        outputs.forEach(port -> toVisit.add(port.wire().index()));
        List<Gate> useful = new ArrayList<>();
        while (!toVisit.isEmpty()) {
            int wire = toVisit.pop();
            if (seen[wire]) {
                continue;
            }
            seen[wire] = true;
            for (Gate gate : drivers.getOrDefault(wire, List.of())) {
                useful.add(gate);
                gate.inputs().forEach(input -> toVisit.push(input.index()));
            }
        }
        return useful;
    }

    // ---- Circuit électronique --------------------------------------------------------------

    /** Les pièces débranchées, ou reliées aux seules alimentations, ne comptent pas. */
    static String of(SchematicDesign design, List<ChallengePort> ports) {
        NetMap nets = CircuitExtractor.boardNetsOf(design);
        CircuitSignature signature = new CircuitSignature(nets.netCount());
        List<Piece> candidates = new ArrayList<>();
        for (Part part : design.parts()) {
            ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
            if (kind == null) {
                continue;
            }
            List<Link> links = new ArrayList<>();
            boolean symmetric = kind.pins().size() == 2 && isSymmetric(part.kind());
            for (int pin = 0; pin < kind.pins().size(); pin++) {
                Pin at = kind.pins().get(pin);
                links.add(new Link(nets.netAt(part.positionOf(at)).orElseThrow(), symmetric ? ANY_INPUT : pin));
            }
            int first = links.getFirst().node();
            switch (kind.role()) {
                case CIRCUIT -> candidates.add(new Piece(hash(part.kind() + values(part)), links));
                case INPUT, OUTPUT -> {
                    if (isAsked(ports, part.ref())) {
                        signature.name(first, kind.role() + ":" + part.ref());
                    }
                }
                case GROUND, SUPPLY, SUPPLY_NEGATIVE -> signature.name(first, RAIL + part.kind());
                case GENERATOR, AMMETER -> { } // instruments : pas de pièce sur la carte, un fil au plus
            }
        }
        signature.pieces.addAll(signature.connected(candidates));
        return signature.digest();
    }

    private static boolean isSymmetric(String kind) {
        return switch (kind) {
            case "resistor", "capacitor", "capacitor_hv", "inductor" -> true;
            default -> false;
        };
    }

    private static String values(Part part) {
        StringBuilder text = new StringBuilder();
        new TreeMap<>(part.values()).forEach((key, value) -> text.append(' ').append(key).append('=')
                .append(new BigDecimal(value).round(VALUE_PRECISION).stripTrailingZeros()));
        return text.toString();
    }

    /**
     * Retire les bras morts (une pièce dont une broche est seule sur son nœud), puis ce qui n'est relié à
     * aucun port autrement que par une alimentation.
     */
    private List<Piece> connected(List<Piece> candidates) {
        List<Piece> left = new ArrayList<>(candidates);
        boolean pruned = true;
        while (pruned) {
            Map<Integer, Integer> degree = new HashMap<>();
            left.forEach(piece -> piece.links().forEach(link -> degree.merge(link.node(), 1, Integer::sum)));
            pruned = left.removeIf(piece -> piece.links().size() == 2 && piece.links().stream()
                    .anyMatch(link -> degree.get(link.node()) == 1 && nodeNature[link.node()] == 0));
        }
        boolean[] reached = new boolean[nodeNature.length];
        List<Piece> kept = new ArrayList<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var pieces = left.iterator(); pieces.hasNext(); ) {
                Piece piece = pieces.next();
                if (piece.links().stream().anyMatch(link -> reached[link.node()] || ports.contains(link.node()))) {
                    piece.links().stream().filter(link -> nodeNature[link.node()] == 0)
                            .forEach(link -> reached[link.node()] = true);
                    kept.add(piece);
                    pieces.remove();
                    grew = true;
                }
            }
        }
        return kept;
    }

    // ---- Raffinement -------------------------------------------------------------------------

    private void name(int node, String name) {
        if (named.add(new Named(node, name))) { // dix symboles de masse ne valent qu'une masse
            nodeNature[node] += hash(name); // somme : l'ordre des noms d'un même nœud ne compte pas
        }
        if (!name.startsWith(RAIL)) {
            ports.add(node);
        }
    }

    private String digest() {
        long[] nodes = nodeNature.clone();
        long[] colors = new long[pieces.size()];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = pieces.get(i).nature();
        }
        for (int round = 0; round < ROUNDS; round++) {
            long[] nextNodes = new long[nodes.length];
            for (int i = 0; i < nodes.length; i++) {
                nextNodes[i] = mix(nodes[i]);
            }
            long[] nextColors = new long[colors.length];
            for (int i = 0; i < colors.length; i++) {
                long sum = 0; // une somme, puis un mélange : l'ordre des voisins ne compte pas
                for (Link link : pieces.get(i).links()) {
                    sum += mix(nodes[link.node()] ^ mix(link.role()));
                    nextNodes[link.node()] += mix(mix(colors[i]) ^ mix(link.role()));
                }
                nextColors[i] = mix(mix(colors[i]) + sum);
            }
            nodes = nextNodes;
            colors = nextColors;
        }
        Map<Integer, Long> touched = new LinkedHashMap<>();
        for (Piece piece : pieces) {
            for (Link link : piece.links()) {
                touched.put(link.node(), nodes[link.node()]);
            }
        }
        long[] all = new long[colors.length + touched.size()];
        System.arraycopy(colors, 0, all, 0, colors.length);
        int next = colors.length;
        for (long color : touched.values()) {
            all[next++] = color;
        }
        Arrays.sort(all);
        ByteBuffer bytes = ByteBuffer.allocate(Long.BYTES * all.length);
        Arrays.stream(all).forEach(bytes::putLong);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.array()));
        } catch (NoSuchAlgorithmException impossible) { // toute machine Java a SHA-256
            throw new IllegalStateException(impossible);
        }
    }

    private static long hash(String text) {
        long hash = 0;
        for (int i = 0; i < text.length(); i++) {
            hash = mix(hash + text.charAt(i));
        }
        return hash;
    }

    /** Brouillage de SplitMix64 : une bijection où chaque bit d'entrée agit sur tous ceux de sortie. */
    private static long mix(long value) {
        long mixed = value + 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return mixed ^ mixed >>> 31;
    }
}
