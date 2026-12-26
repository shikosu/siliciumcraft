package eu.teovidal.siliciumcraft.challenge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Écriture des défis : sauvegarde du classement et du carnet, et réseau.
 *
 * <p>{@link PlayerChallenges} a ses propres codecs, faits avec {@link #MEASURES}. Aucun champ d'ici ne doit s'en servir :
 * chargées l'une par l'autre, l'une des deux classes lirait {@code null} chez l'autre.
 */
public final class ChallengeCodecs {

    public static final Codec<Metric> METRIC = CheckedCodecs.enumByName(Metric.class);

    /** {@code guarded} : une mesure infinie donne une erreur de codec, pas une exception. */
    public static final Codec<Measures> MEASURES =
            CheckedCodecs.guarded(Codec.unboundedMap(METRIC, Codec.DOUBLE).xmap(Measures::new, Measures::values));

    // ---- Classement --------------------------------------------------------------------------

    static final Codec<Leaderboard.Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Leaderboard.Entry::player),
            Codec.STRING.fieldOf("name").forGetter(Leaderboard.Entry::name),
            Codec.DOUBLE.fieldOf("value").forGetter(Leaderboard.Entry::value),
            Codec.STRING.fieldOf("signature").forGetter(Leaderboard.Entry::signature),
            Codec.LONG.fieldOf("date").forGetter(Leaderboard.Entry::dateMs)
    ).apply(instance, Leaderboard.Entry::new));

    static final Codec<Leaderboard.Known> KNOWN = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("signature").forGetter(Leaderboard.Known::signature),
            UUIDUtil.CODEC.fieldOf("author").forGetter(Leaderboard.Known::author)
    ).apply(instance, Leaderboard.Known::new));

    private static final Codec<Leaderboard.Row> ROW = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("rank").forGetter(Leaderboard.Row::rank),
            Codec.STRING.fieldOf("name").forGetter(Leaderboard.Row::name),
            Codec.DOUBLE.fieldOf("value").forGetter(Leaderboard.Row::value),
            Codec.LONG.fieldOf("date").forGetter(Leaderboard.Row::dateMs),
            Codec.BOOL.fieldOf("own").forGetter(Leaderboard.Row::own)
    ).apply(instance, Leaderboard.Row::new));

    private static final Codec<LeaderboardView.Board> BOARD = RecordCodecBuilder.create(instance -> instance.group(
            METRIC.fieldOf("metric").forGetter(LeaderboardView.Board::metric),
            ROW.listOf(0, LeaderboardView.TOP).fieldOf("top").forGetter(LeaderboardView.Board::top),
            Codec.INT.fieldOf("rank").forGetter(LeaderboardView.Board::rank),
            Codec.DOUBLE.listOf(0, Leaderboard.MAX_PLAYERS).fieldOf("values")
                    .forGetter(LeaderboardView.Board::values)
    ).apply(instance, LeaderboardView.Board::new));

    private static final Codec<LeaderboardView> VIEW = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("challenge").forGetter(LeaderboardView::challenge),
            BOARD.listOf().fieldOf("boards").forGetter(LeaderboardView::boards)
    ).apply(instance, LeaderboardView::new));

    // ---- Échecs ---------------------------------------------------------------------------------

    private enum FailureKind {
        REFUSED, BROKEN, WRONG_OUTPUT, OUT_OF_RANGE, BURNT;

        static FailureKind of(ChallengeFailure failure) {
            return switch (failure) {
                case ChallengeFailure.Refused refused -> REFUSED;
                case ChallengeFailure.Broken broken -> BROKEN;
                case ChallengeFailure.WrongOutput wrong -> WRONG_OUTPUT;
                case ChallengeFailure.OutOfRange range -> OUT_OF_RANGE;
                case ChallengeFailure.Burnt burnt -> BURNT;
            };
        }

        private MapCodec<? extends ChallengeFailure> codec() {
            return switch (this) {
                case REFUSED -> ISSUE.xmap(ChallengeFailure.Refused::new, ChallengeFailure.Refused::issue);
                case BROKEN -> RecordCodecBuilder.<ChallengeFailure.Broken>mapCodec(instance -> instance.group(
                        CheckedCodecs.enumByName(ChallengeFailure.Rule.class).fieldOf("rule")
                                .forGetter(ChallengeFailure.Broken::rule),
                        Codec.STRING.fieldOf("detail").forGetter(ChallengeFailure.Broken::detail)
                ).apply(instance, ChallengeFailure.Broken::new));
                case WRONG_OUTPUT -> RecordCodecBuilder.<ChallengeFailure.WrongOutput>mapCodec(instance ->
                        instance.group(
                                Codec.INT.fieldOf("cycle").forGetter(ChallengeFailure.WrongOutput::cycle),
                                Codec.STRING.fieldOf("inputs").forGetter(ChallengeFailure.WrongOutput::inputs),
                                Codec.STRING.fieldOf("expected").forGetter(ChallengeFailure.WrongOutput::expected),
                                Codec.STRING.fieldOf("obtained").forGetter(ChallengeFailure.WrongOutput::obtained)
                        ).apply(instance, ChallengeFailure.WrongOutput::new));
                case OUT_OF_RANGE -> RecordCodecBuilder.<ChallengeFailure.OutOfRange>mapCodec(instance ->
                        instance.group(
                                CheckedCodecs.enumByName(ChallengeFailure.Check.class).fieldOf("check")
                                        .forGetter(ChallengeFailure.OutOfRange::check),
                                Codec.STRING.fieldOf("condition").forGetter(ChallengeFailure.OutOfRange::condition),
                                Codec.DOUBLE.fieldOf("value").forGetter(ChallengeFailure.OutOfRange::value),
                                Codec.DOUBLE.fieldOf("min").forGetter(ChallengeFailure.OutOfRange::min),
                                Codec.DOUBLE.fieldOf("max").forGetter(ChallengeFailure.OutOfRange::max)
                        ).apply(instance, ChallengeFailure.OutOfRange::new));
                case BURNT -> RecordCodecBuilder.<ChallengeFailure.Burnt>mapCodec(instance -> instance.group(
                        Codec.STRING.fieldOf("ref").forGetter(ChallengeFailure.Burnt::ref),
                        Codec.STRING.fieldOf("condition").forGetter(ChallengeFailure.Burnt::condition),
                        Codec.DOUBLE.fieldOf("value").forGetter(ChallengeFailure.Burnt::value),
                        Codec.DOUBLE.fieldOf("limit").forGetter(ChallengeFailure.Burnt::limit),
                        Codec.STRING.fieldOf("unit").forGetter(ChallengeFailure.Burnt::unit)
                ).apply(instance, ChallengeFailure.Burnt::new));
            };
        }
    }

    private static final MapCodec<ErcIssue> ISSUE = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CheckedCodecs.enumByName(ErcIssue.Code.class).fieldOf("code").forGetter(ErcIssue::code),
            Codec.INT.fieldOf("x").forGetter(issue -> issue.at().x()),
            Codec.INT.fieldOf("y").forGetter(issue -> issue.at().y()),
            Codec.STRING.fieldOf("detail").forGetter(ErcIssue::detail),
            Codec.STRING.fieldOf("path").forGetter(ErcIssue::path)
    ).apply(instance, (code, x, y, detail, path) -> new ErcIssue(code, new GridPoint(x, y), detail, path)));

    static final Codec<ChallengeFailure> FAILURE = CheckedCodecs.enumByName(FailureKind.class)
            .dispatch("type", FailureKind::of, FailureKind::codec);

    // ---- Réponses du serveur -----------------------------------------------------------------------

    private enum OutcomeKind {
        PASSED, FAILED, CRASHED, NOT_STARTED;

        static OutcomeKind of(ChallengeOutcome outcome) {
            return switch (outcome) {
                case ChallengeOutcome.Passed passed -> PASSED;
                case ChallengeOutcome.Failed failed -> FAILED;
                case ChallengeOutcome.Crashed crashed -> CRASHED;
                case ChallengeOutcome.NotStarted notStarted -> NOT_STARTED;
            };
        }

        private MapCodec<? extends ChallengeOutcome> codec() {
            return switch (this) {
                case PASSED -> RecordCodecBuilder.<ChallengeOutcome.Passed>mapCodec(instance -> instance.group(
                        MEASURES.fieldOf("measures").forGetter(ChallengeOutcome.Passed::measures),
                        MEASURES.fieldOf("before").forGetter(ChallengeOutcome.Passed::before),
                        Codec.BOOL.fieldOf("copied").forGetter(ChallengeOutcome.Passed::copied),
                        Codec.INT.fieldOf("experience").forGetter(ChallengeOutcome.Passed::experience)
                ).apply(instance, ChallengeOutcome.Passed::new));
                case FAILED -> FAILURE.fieldOf("failure")
                        .xmap(ChallengeOutcome.Failed::new, ChallengeOutcome.Failed::failure);
                case CRASHED -> MapCodec.unit(new ChallengeOutcome.Crashed());
                case NOT_STARTED -> CheckedCodecs.enumByName(ChallengeOutcome.NotStarted.Reason.class)
                        .fieldOf("reason")
                        .xmap(ChallengeOutcome.NotStarted::new, ChallengeOutcome.NotStarted::reason);
            };
        }
    }

    static final Codec<ChallengeOutcome> OUTCOME = CheckedCodecs.enumByName(OutcomeKind.class)
            .dispatch("type", OutcomeKind::of, OutcomeKind::codec);

    public static final StreamCodec<ByteBuf, ChallengeOutcome> OUTCOME_STREAM = ByteBufCodecs.fromCodec(OUTCOME);
    public static final StreamCodec<ByteBuf, LeaderboardView> VIEW_STREAM = ByteBufCodecs.fromCodec(VIEW);

    private ChallengeCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
