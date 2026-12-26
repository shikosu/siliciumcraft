package eu.teovidal.siliciumcraft.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.StreamCodec;

class ChallengeStorageTest {

    private static final Challenge ADDER = ChallengeCatalog.find("adder").orElseThrow();
    private static final UUID ADA = new UUID(0, 1);
    private static final UUID GRACE = new UUID(0, 2);

    private static Measures adder(double parts, double delayS) {
        return Measures.of(Metric.PARTS, parts, Metric.DELAY, delayS, Metric.ENERGY, 5.0e-9);
    }

    private static ChallengeRegistry registry() {
        ChallengeRegistry registry = new ChallengeRegistry();
        registry.board(ADDER).submit(ADA, "Ada", adder(400, 2.0e-7), "aa", 1_000);
        registry.board(ADDER).submit(GRACE, "Grace", adder(600, 1.0e-7), "bb", 2_000);
        return registry;
    }

    private static CompoundTag save(ChallengeRegistry registry) {
        return registry.save(new CompoundTag(), RegistryAccess.EMPTY);
    }

    private static ChallengeRegistry load(CompoundTag tag) {
        return ChallengeRegistry.load(tag, RegistryAccess.EMPTY);
    }

    private static CompoundTag onlyEntry(CompoundTag tag) {
        ListTag list = tag.getList("challenges", Tag.TAG_COMPOUND);
        assertEquals(1, list.size());
        return list.getCompound(0);
    }

    // ---- Classement du serveur ----------------------------------------------------------------

    @Test
    @DisplayName("Aller-retour sur le disque : records, auteurs des circuits et ordre")
    void roundTrips() {
        CompoundTag tag = save(registry());
        ChallengeRegistry read = load(tag);
        Leaderboard board = read.board(ADDER);
        assertEquals(List.of("Ada", "Grace"),
                board.top(Metric.PARTS, 5, ADA).stream().map(Leaderboard.Row::name).toList());
        assertEquals(List.of("Grace", "Ada"),
                board.top(Metric.DELAY, 5, ADA).stream().map(Leaderboard.Row::name).toList());
        assertTrue(board.submit(GRACE, "Grace", adder(400, 2.0e-7), "aa", 3_000).copied(),
                "l'auteur d'un circuit est oublié au rechargement");
        assertEquals(tag, save(load(tag)));
    }

    @Test
    @DisplayName("Défi inconnu ou version plus récente : gardé et réécrit tel quel")
    void keepsWhatItCannotRead() {
        CompoundTag tag = save(registry());
        onlyEntry(tag).putInt("version", ADDER.version() + 1);
        CompoundTag unknown = onlyEntry(save(registry())).copy();
        unknown.putString("id", "un_defi_de_demain");
        tag.getList("challenges", Tag.TAG_COMPOUND).add(unknown);

        ChallengeRegistry read = load(tag);
        assertTrue(read.board(ADDER).known().isEmpty());
        assertEquals(tag, save(read));
    }

    @Test
    @DisplayName("Banc d'une version précédente : classement abandonné, ses mesures ne se comparent plus")
    void dropsOlderVersions() {
        CompoundTag tag = save(registry());
        onlyEntry(tag).putInt("version", ADDER.version() - 1);
        ChallengeRegistry read = load(tag);
        assertTrue(read.board(ADDER).known().isEmpty());
        assertTrue(save(read).getList("challenges", Tag.TAG_COMPOUND).isEmpty());
    }

    @Test
    @DisplayName("Record abîmé : ignoré, les autres sont lus ; fichier vide : aucun classement")
    void skipsDamagedEntries() {
        CompoundTag tag = save(registry());
        ListTag parts = onlyEntry(tag).getCompound("records").getList("PARTS", Tag.TAG_COMPOUND);
        parts.getCompound(0).remove("value");
        ChallengeRegistry read = load(tag);
        assertEquals(1, read.board(ADDER).values(Metric.PARTS).size());
        assertEquals(2, read.board(ADDER).values(Metric.DELAY).size());
        assertTrue(save(load(new CompoundTag())).getList("challenges", Tag.TAG_COMPOUND).isEmpty());
    }

    // ---- Carnet du joueur ------------------------------------------------------------------------

    private static PlayerChallenges reload(PlayerChallenges book) {
        Tag tag = PlayerChallenges.CODEC.encodeStart(NbtOps.INSTANCE, book).getOrThrow();
        return PlayerChallenges.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    @Test
    @DisplayName("Carnet : chaque grandeur garde sa meilleure valeur, même venue de deux circuits")
    void bookKeepsTheBestOfEach() {
        PlayerChallenges book = PlayerChallenges.EMPTY.with(ADDER, adder(400, 2.0e-7))
                .with(ADDER, adder(600, 1.0e-7));
        assertEquals(adder(400, 1.0e-7), book.best(ADDER));
        assertEquals(book, reload(book));
        assertFalse(book.hasPassedAll());
    }

    @Test
    @DisplayName("Carnet : un défi inconnu reste ; une autre version garde la réussite, pas les records")
    void bookSurvivesOtherVersions() {
        PlayerChallenges book = new PlayerChallenges(Map.of(
                "un_defi_de_demain", new PlayerChallenges.Progress(1, adder(1, 1.0e-9)),
                ADDER.id(), new PlayerChallenges.Progress(ADDER.version() + 1, adder(400, 1.0e-7))));
        PlayerChallenges read = reload(book);
        assertEquals(book, read);
        assertTrue(read.hasPassed(ADDER));
        assertEquals(Measures.NONE, read.best(ADDER));
    }

    @Test
    @DisplayName("Carnet : une entrée illisible n'efface pas les autres")
    void bookSkipsDamagedEntries() {
        CompoundTag tag = (CompoundTag) PlayerChallenges.CODEC.encodeStart(NbtOps.INSTANCE,
                PlayerChallenges.EMPTY.with(ADDER, adder(400, 1.0e-7))).getOrThrow();
        tag.putString("crc8", "abîmé");
        PlayerChallenges read = PlayerChallenges.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertEquals(PlayerChallenges.EMPTY.with(ADDER, adder(400, 1.0e-7)), read);
    }

    // ---- Paquets ------------------------------------------------------------------------------------

    private static <T> void assertTravels(StreamCodec<ByteBuf, T> codec, T value) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, value);
        assertEquals(value, codec.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    @DisplayName("Toutes les réponses du banc passent le réseau, bornes infinies et mesures absentes comprises")
    void outcomesTravel() {
        List<ChallengeOutcome> outcomes = List.of(
                new ChallengeOutcome.Passed(adder(400, 1.0e-7), Measures.NONE, false, 400),
                new ChallengeOutcome.Passed(adder(400, 1.0e-7), adder(500, 1.0e-7), true, 0),
                new ChallengeOutcome.Failed(new ChallengeFailure.Refused(
                        new ErcIssue(ErcIssue.Code.values()[0], new GridPoint(3, -4), "R1", ""))),
                new ChallengeOutcome.Failed(new ChallengeFailure.Broken(ChallengeFailure.Rule.MISSING_PORTS, "S[8]")),
                new ChallengeOutcome.Failed(new ChallengeFailure.WrongOutput(
                        ChallengeFailure.WrongOutput.NO_CYCLE, "A=3 B=5", "S=8", "S=000X0000")),
                new ChallengeOutcome.Failed(new ChallengeFailure.OutOfRange(ChallengeFailure.Check.SWING,
                        "VCC = 4.5 V", 1.2, 2.0, Double.POSITIVE_INFINITY)),
                new ChallengeOutcome.Failed(new ChallengeFailure.OutOfRange(ChallengeFailure.Check.CUTOFF, "",
                        Double.NaN, 950.0, 1_050.0)),
                new ChallengeOutcome.Failed(new ChallengeFailure.Burnt("R1", "", 1.2, 0.25, "W")),
                new ChallengeOutcome.Crashed(),
                new ChallengeOutcome.NotStarted(ChallengeOutcome.NotStarted.Reason.BUSY));
        outcomes.forEach(outcome -> assertTravels(ChallengeCodecs.OUTCOME_STREAM, outcome));
    }

    @Test
    @DisplayName("Le classement envoyé donne des noms et des valeurs, jamais d'empreinte")
    void viewHidesSignatures() {
        LeaderboardView view = LeaderboardView.of(ADDER, registry().board(ADDER), GRACE);
        assertTravels(ChallengeCodecs.VIEW_STREAM, view);
        assertEquals(ADDER.metrics(), view.boards().stream().map(LeaderboardView.Board::metric).toList());
        assertEquals(2, view.boards().getFirst().rank());
        assertEquals(List.of(400.0, 600.0), view.boards().getFirst().values());
        assertEquals(List.of(false, true), view.boards().getFirst().top().stream().map(Leaderboard.Row::own).toList());
        assertFalse(view.toString().contains("aa") || view.toString().contains("bb"));
        assertFalse(view.toString().contains(ADA.toString()), "identifiant d'un autre joueur");
    }
}
