package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

/**
 * Classements d'un défi : un par grandeur, où chaque joueur a au plus un record.
 *
 * <ul>
 *   <li><b>Égalités</b> : deux valeurs égales ont le même rang, et le suivant saute d'autant (1, 1, 3). Entre elles,
 *       la plus ancienne est écrite d'abord.</li>
 *   <li><b>Copies</b> : un circuit déjà présenté par quelqu'un d'autre n'entre pas au classement. On reconnaît le
 *       circuit à son empreinte ({@link CircuitSignature}), pas à son dessin.</li>
 *   <li><b>Taille</b> : {@link #MAX_PLAYERS} records par grandeur, les moins bons partent ; {@link #MAX_SIGNATURES}
 *       circuits connus, les plus anciens qui ne sont pas au classement partent.</li>
 * </ul>
 */
public final class Leaderboard {

    public static final int MAX_PLAYERS = 256;
    /** Plus que les records de toutes les grandeurs réunies : il y a toujours une empreinte à oublier. */
    public static final int MAX_SIGNATURES = 2_048;

    /**
     * Record d'un joueur.
     *
     * @param name      nom du joueur ce jour-là : on l'affiche même s'il n'est pas connecté
     * @param signature empreinte du circuit ; elle ne quitte jamais le serveur
     * @param dateMs    date, en millisecondes depuis 1970
     */
    public record Entry(UUID player, String name, double value, String signature, long dateMs) {
    }

    /** Circuit connu, et le premier joueur à l'avoir présenté. */
    public record Known(String signature, UUID author) {
    }

    /**
     * Ligne d'un classement, vue par un joueur.
     *
     * @param own vrai si c'est la sienne ; à égalité, le rang ne suffit pas à le dire
     */
    public record Row(int rank, String name, double value, long dateMs, boolean own) {
    }

    /**
     * Effet d'une réussite.
     *
     * @param copied   vrai si un autre joueur a déjà présenté ce circuit : rien n'a changé
     * @param improved grandeurs où le joueur vient de battre son record au classement
     */
    public record Outcome(boolean copied, Set<Metric> improved) {
        public Outcome {
            improved = Set.copyOf(improved);
        }
    }

    private final Map<Metric, Map<UUID, Entry>> records = new EnumMap<>(Metric.class);
    /** Du plus ancien au plus récent. */
    private final Map<String, UUID> authors = new LinkedHashMap<>();

    /** Inscrit une réussite. */
    public Outcome submit(UUID player, String name, Measures measures, String signature, long dateMs) {
        UUID author = authors.putIfAbsent(signature, player);
        if (author != null && !author.equals(player)) {
            return new Outcome(true, Set.of());
        }
        Set<Metric> improved = EnumSet.noneOf(Metric.class);
        measures.values().forEach((metric, value) -> {
            Map<UUID, Entry> board = records.computeIfAbsent(metric, key -> new HashMap<>());
            Entry best = board.get(player);
            if (best == null || metric.isBetter(value, best.value())) {
                board.put(player, new Entry(player, name, value, signature, dateMs));
                if (board.size() > MAX_PLAYERS) {
                    board.remove(sorted(metric).getLast().player());
                }
                if (board.containsKey(player)) {
                    improved.add(metric);
                }
            }
        });
        forgetOldSignatures();
        return new Outcome(false, improved);
    }

    private void forgetOldSignatures() {
        if (authors.size() <= MAX_SIGNATURES) {
            return;
        }
        Set<String> ranked = new HashSet<>();
        records.values().forEach(board -> board.values().forEach(entry -> ranked.add(entry.signature())));
        Iterator<String> oldest = authors.keySet().iterator();
        while (authors.size() > MAX_SIGNATURES && oldest.hasNext()) {
            if (!ranked.contains(oldest.next())) {
                oldest.remove();
            }
        }
    }

    // ---- Lecture ------------------------------------------------------------------------

    /** Les meilleurs d'abord ; à égalité, le plus ancien. L'identifiant départage deux records du même instant. */
    private List<Entry> sorted(Metric metric) {
        List<Entry> entries = new ArrayList<>(records.getOrDefault(metric, Map.of()).values());
        entries.sort(Comparator.comparing(Entry::value, metric::compare).thenComparingLong(Entry::dateMs)
                .thenComparing(Entry::player));
        return entries;
    }

    /**
     * Les premières lignes du classement. Si le joueur est à égalité avec la dernière, il y prend sa place : seule la
     * date l'en séparait, et il a le même rang.
     *
     * @param viewer joueur qui regarde
     */
    public List<Row> top(Metric metric, int count, UUID viewer) {
        List<Entry> entries = sorted(metric);
        List<Row> rows = new ArrayList<>();
        int rank = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (i == 0 || entry.value() != entries.get(i - 1).value()) {
                rank = i + 1;
            }
            boolean own = entry.player().equals(viewer);
            Row row = new Row(rank, entry.name(), entry.value(), entry.dateMs(), own);
            if (i < count) {
                rows.add(row);
            } else if (rank > count) {
                break;
            } else if (own) {
                rows.set(count - 1, row);
            }
        }
        return rows;
    }

    /** @return le rang de ce joueur ; vide s'il n'est pas classé */
    public OptionalInt rank(Metric metric, UUID player) {
        Map<UUID, Entry> board = records.getOrDefault(metric, Map.of());
        Entry own = board.get(player);
        return own == null ? OptionalInt.empty() : OptionalInt.of(1 + (int) board.values().stream()
                .filter(entry -> metric.isBetter(entry.value(), own.value())).count());
    }

    /** @return toutes les valeurs classées, de la meilleure à la moins bonne */
    public List<Double> values(Metric metric) {
        return sorted(metric).stream().map(Entry::value).toList();
    }

    // ---- Sauvegarde ------------------------------------------------------------------------

    /** @return les records d'une grandeur, sans ordre particulier */
    public Collection<Entry> entries(Metric metric) {
        return List.copyOf(records.getOrDefault(metric, Map.of()).values());
    }

    /** @return les circuits connus, du plus ancien au plus récent */
    public List<Known> known() {
        return authors.entrySet().stream().map(entry -> new Known(entry.getKey(), entry.getValue())).toList();
    }

    /** Remet un classement lu dans la sauvegarde ; ce qui dépasse les limites est ignoré. */
    public void restore(Metric metric, Collection<Entry> entries) {
        Map<UUID, Entry> board = records.computeIfAbsent(metric, key -> new HashMap<>());
        entries.stream().limit(MAX_PLAYERS).forEach(entry -> board.put(entry.player(), entry));
    }

    public void restoreKnown(Collection<Known> known) {
        known.stream().limit(MAX_SIGNATURES).forEach(one -> authors.putIfAbsent(one.signature(), one.author()));
    }
}
