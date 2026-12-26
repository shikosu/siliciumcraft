package eu.teovidal.siliciumcraft.network;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.block.HostDebugger;
import eu.teovidal.siliciumcraft.block.SerialHost;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.progression.PlayerTaskQueue;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFile;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Paquets du terminal, côté serveur. Une demande en trop, trop grosse ou d'un joueur qui n'a pas le droit
 * reste sans effet ; les vérifications les moins chères passent d'abord, et seul un joueur abonné à un
 * terminal (donc déjà contrôlé à l'abonnement) peut agir dessus.
 */
public final class TerminalPayloadHandlers {

    /** Plus grande image qui tienne dans la ROM du meilleur tier, en octets. */
    public static final int MAX_PROGRAM_BYTES = 256 * 1024;

    /** Assemblages : jusqu'à quelques dizaines de millisecondes, donc hors du fil du serveur. */
    public static final PlayerTaskQueue ASSEMBLY = new PlayerTaskQueue("SiliciumCraft-assembleur", 8);

    /** Tout morceau compte au moins pour 1 Kio : des paquets minuscules ne passent pas en masse. */
    private static final int MIN_CHUNK_COST = 1024;

    private TerminalPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(WatchTerminalPayload.TYPE, WatchTerminalPayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> watch(player, payload)));
        registrar.playToServer(TerminalInputPayload.TYPE, TerminalInputPayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> input(player, payload)));
        registrar.playToServer(ComputerControlPayload.TYPE, ComputerControlPayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> control(player, payload)));
        registrar.playToServer(DebuggerPayload.TYPE, DebuggerPayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> debug(player, payload)));
        registrar.playToServer(RequestSourcePayload.TYPE, RequestSourcePayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> requestSource(player, payload,
                        BlobStore.get(player.server)).ifPresent(reply ->
                        PacketDistributor.sendToPlayer(player, reply))));
        registrar.playToServer(UploadChunkPayload.TYPE, UploadChunkPayload.STREAM_CODEC,
                (payload, context) -> player(context).ifPresent(player -> upload(player, payload,
                        BlobStore.get(player.server)).ifPresent(reply ->
                        PacketDistributor.sendToPlayer(player, reply))));
    }

    private static Optional<ServerPlayer> player(IPayloadContext context) {
        return context.player() instanceof ServerPlayer player ? Optional.of(player) : Optional.empty();
    }

    private static TerminalSession session(ServerPlayer player) {
        return player.getData(ModAttachments.TERMINAL_SESSION);
    }

    /** Temps qui avance même monde gelé, en ticks. */
    private static long now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    /** @return {@code true} si le joueur est désormais abonné, ou ne l'est plus comme demandé */
    public static boolean watch(ServerPlayer player, WatchTerminalPayload payload) {
        TerminalSession session = session(player);
        if (!payload.open()) {
            TerminalBlockEntity watched = session.watched();
            if (watched != null && watched.getBlockPos().equals(payload.pos())) {
                session.leave(watched);
            }
            return true;
        }
        if (!session.watches.tryTake(now(player), 1)) {
            return false;
        }
        Level level = player.level();
        BlockPos pos = payload.pos();
        // La portée et le chunk d'abord : lire un bloc d'un chunk absent le ferait charger.
        if (!player.canInteractWithBlock(pos, TerminalBlockEntity.REACH_MARGIN) || !level.isLoaded(pos)
                || !(level.getBlockEntity(pos) instanceof TerminalBlockEntity terminal)
                || !TerminalBlockEntity.canUse(player, terminal)) {
            return false;
        }
        terminal.subscribe(player, false);
        return true;
    }

    /** @return le terminal visé, si le joueur y est abonné et peut toujours s'en servir */
    private static Optional<TerminalBlockEntity> watched(ServerPlayer player, BlockPos pos) {
        TerminalBlockEntity terminal = session(player).watched();
        return terminal != null && terminal.getBlockPos().equals(pos)
                && TerminalBlockEntity.canUse(player, terminal) ? Optional.of(terminal) : Optional.empty();
    }

    /** @return {@code true} si les touches ont été transmises à l'ordinateur */
    public static boolean input(ServerPlayer player, TerminalInputPayload payload) {
        if (payload.keys().length == 0 || payload.keys().length > TerminalInputPayload.MAX_KEYS
                || !session(player).keys.tryTake(now(player), payload.keys().length)) {
            return false;
        }
        return watched(player, payload.pos()).flatMap(TerminalBlockEntity::host).map(host -> {
            host.type(payload.keys());
            return true;
        }).orElse(false);
    }

    /** @return {@code true} si la commande a été transmise à l'ordinateur */
    public static boolean control(ServerPlayer player, ComputerControlPayload payload) {
        if (!session(player).controls.tryTake(now(player), 1)) {
            return false;
        }
        return watched(player, payload.pos()).flatMap(terminal -> terminal.host().map(host -> {
            host.control(payload.control());
            terminal.requestStatus();
            return true;
        })).orElse(false);
    }

    /** @return {@code true} si la demande est acceptée */
    public static boolean debug(ServerPlayer player, DebuggerPayload payload) {
        TerminalSession session = session(player);
        Optional<TerminalBlockEntity> terminal = watched(player, payload.pos());
        if (terminal.isEmpty()) {
            return false;
        }
        // Fermer passe toujours : cela ne fait que cesser les envois.
        if (payload.action() == DebuggerPayload.Action.CLOSE) {
            session.debugging = false;
            return true;
        }
        if (payload.target().length() > DebuggerPayload.MAX_TARGET_LENGTH
                || !session.debugs.tryTake(now(player), 1)) {
            return false;
        }
        session.debugging = true;
        Optional<HostDebugger> host = terminal.get().host().flatMap(SerialHost::debugger);
        if (host.isEmpty()) {
            return false;
        }
        HostDebugger debugger = host.get();
        switch (payload.action()) {
            // Un débogueur qu'on rouvre seul suit de nouveau pc ; à plusieurs, la vue ne saute pas.
            case OPEN -> {
                if (!terminal.get().debuggedByOthers(player)) {
                    debugger.showCode(OptionalInt.empty());
                }
            }
            case FOLLOW -> debugger.showCode(OptionalInt.empty());
            case BREAKPOINT, CODE, MEMORY -> {
                OptionalInt address = payload.target().isEmpty() ? OptionalInt.of(payload.address())
                        : debugger.resolve(payload.target());
                if (address.isEmpty()) {
                    return refuse(player, payload.pos(), DebugNoticePayload.Notice.UNKNOWN_TARGET);
                }
                if (payload.action() == DebuggerPayload.Action.CODE) {
                    debugger.showCode(address);
                } else if (payload.action() == DebuggerPayload.Action.MEMORY) {
                    debugger.showMemory(address.getAsInt());
                } else if (!debugger.toggleBreakpoint(address.getAsInt())) {
                    return refuse(player, payload.pos(), DebugNoticePayload.Notice.TOO_MANY_BREAKPOINTS);
                }
            }
            case CLOSE -> { }
        }
        terminal.get().requestStatus();
        return true;
    }

    private static boolean refuse(ServerPlayer player, BlockPos pos, DebugNoticePayload.Notice notice) {
        PacketDistributor.sendToPlayer(player, new DebugNoticePayload(pos, notice));
        return false;
    }

    private static boolean isTape(ItemStack stack) {
        return stack.is(ModItems.PROGRAM_TAPE.get());
    }

    /** @return la main qui tient une bande, la principale d'abord */
    public static Optional<InteractionHand> tapeHand(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (isTape(player.getItemInHand(hand))) {
                return Optional.of(hand);
            }
        }
        return Optional.empty();
    }

    /** @return le texte à éditer ; vide si la demande est refusée */
    public static Optional<SourceTextPayload> requestSource(ServerPlayer player, RequestSourcePayload payload,
                                                            BlobStore store) {
        if (!session(player).sources.tryTake(now(player), 1) || watched(player, payload.pos()).isEmpty()) {
            return Optional.empty();
        }
        ItemStack tape = player.getItemInHand(payload.hand());
        if (!isTape(tape)) {
            return Optional.empty();
        }
        BlobRef ref = tape.get(ModDataComponents.SOURCE);
        Optional<byte[]> stored = ref == null ? Optional.empty() : store.read(ref);
        boolean missing = ref != null && stored.isEmpty();
        byte[] text = stored.orElse(new byte[0]);
        // Un renvoi forgé (commande /give) peut désigner un fichier qui n'est pas un texte.
        if (text.length > Assembler.MAX_SOURCE_BYTES) {
            return Optional.empty();
        }
        BlobRef named = ref != null ? ref : tape.get(ModDataComponents.PROGRAM);
        return Optional.of(new SourceTextPayload(payload.pos(), payload.hand(),
                named == null ? "" : named.name(), text, missing));
    }

    /**
     * Range un morceau ; au dernier, traite le fichier.
     *
     * @return la réponse à renvoyer tout de suite ; vide tant que l'envoi continue, si le morceau est
     *         ignoré, ou si la réponse attend l'assemblage
     */
    public static Optional<UploadResultPayload> upload(ServerPlayer player, UploadChunkPayload payload,
                                                       BlobStore store) {
        TerminalSession session = session(player);
        long now = now(player);
        if (payload.data().length == 0 || payload.data().length > ChunkAssembler.CHUNK_BYTES
                || !session.uploadBytes.tryTake(session.uploadTimeMs(), Math.max(MIN_CHUNK_COST, payload.data().length))) {
            return Optional.empty();
        }
        if (watched(player, payload.pos()).isEmpty()) {
            return Optional.empty();
        }
        session.expire(now);
        TerminalSession.Upload upload = session.upload();
        if (payload.offset() == 0) {
            if (upload != null || ASSEMBLY.isBusy(player)) {
                return reply(payload, UploadResultPayload.Status.BUSY);
            }
            if (!session.uploads.tryTake(now, 1)) {
                return reply(payload, UploadResultPayload.Status.REFUSED);
            }
            ItemStack tape = player.getItemInHand(payload.hand());
            if (!isTape(tape)) {
                return reply(payload, UploadResultPayload.Status.NO_TAPE);
            }
            int max = payload.source() ? Assembler.MAX_SOURCE_BYTES : BlobStore.MAX_BLOB_BYTES;
            Optional<ChunkAssembler> chunks = ChunkAssembler.start(payload.total(), max, now);
            if (chunks.isEmpty()) {
                return reply(payload, UploadResultPayload.Status.INVALID);
            }
            upload = new TerminalSession.Upload(payload.hand(), tape, cleanName(payload.name()),
                    payload.source(), chunks.get());
            session.setUpload(upload);
        } else if (upload == null) {
            return Optional.empty(); // suite d'un envoi refusé ou abandonné
        }
        if (payload.total() != upload.chunks().total() || payload.hand() != upload.hand()
                || payload.source() != upload.source()
                || !upload.chunks().append(payload.offset(), payload.data(), now)) {
            session.setUpload(null);
            return reply(payload, UploadResultPayload.Status.REFUSED);
        }
        if (!upload.chunks().complete()) {
            return Optional.empty();
        }
        session.setUpload(null);
        if (player.getItemInHand(upload.hand()) != upload.tape() || !isTape(upload.tape())) {
            return reply(payload, UploadResultPayload.Status.NO_TAPE);
        }
        return upload.source() ? assemble(player, payload.pos(), upload, store)
                : Optional.of(writeProgram(player, payload.pos(), upload, store));
    }

    private static Optional<UploadResultPayload> reply(UploadChunkPayload payload,
                                                       UploadResultPayload.Status status) {
        return Optional.of(UploadResultPayload.of(payload.pos(), status));
    }

    /**
     * Enregistre le texte sur la bande, puis l'assemble sur un autre fil : le serveur n'accepte jamais une
     * image que le client dit avoir tirée d'un texte.
     */
    private static Optional<UploadResultPayload> assemble(ServerPlayer player, BlockPos pos,
                                                          TerminalSession.Upload upload, BlobStore store) {
        byte[] file = upload.chunks().data();
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
        } catch (CharacterCodingException notText) {
            return Optional.of(UploadResultPayload.of(pos, UploadResultPayload.Status.INVALID));
        }
        Optional<BlobRef> source = store.put(player.getUUID(), file, upload.name());
        if (source.isEmpty()) {
            return Optional.of(UploadResultPayload.of(pos, UploadResultPayload.Status.STORE_FULL));
        }
        PlayerTaskQueue.Submission submission = ASSEMBLY.submit(player, () -> Assembler.assemble(text),
                (current, result) -> PacketDistributor.sendToPlayer(current,
                        assembled(current, pos, upload, source.get(), result, store)));
        if (submission != PlayerTaskQueue.Submission.STARTED) {
            return Optional.of(UploadResultPayload.of(pos, UploadResultPayload.Status.BUSY));
        }
        upload.tape().set(ModDataComponents.SOURCE, source.get());
        // Un ancien programme ne doit pas survivre à une source qui ne le produit plus.
        upload.tape().remove(ModDataComponents.PROGRAM);
        upload.tape().remove(ModDataComponents.SYMBOLS);
        return Optional.empty();
    }

    private static UploadResultPayload assembled(ServerPlayer player, BlockPos pos, TerminalSession.Upload upload,
                                                 BlobRef source, AsmResult result, BlobStore store) {
        if (result == null) {
            return UploadResultPayload.of(pos, UploadResultPayload.Status.INVALID);
        }
        if (!result.errors().isEmpty()) {
            return new UploadResultPayload(pos, UploadResultPayload.Status.SOURCE_ERRORS, 0,
                    result.errors().size(), "");
        }
        byte[] image = result.image();
        if (image.length == 0 || image.length > MAX_PROGRAM_BYTES) {
            return UploadResultPayload.of(pos, UploadResultPayload.Status.NO_PROGRAM);
        }
        ItemStack tape = player.getItemInHand(upload.hand());
        if (tape != upload.tape() || !source.equals(tape.get(ModDataComponents.SOURCE))) {
            return UploadResultPayload.of(pos, UploadResultPayload.Status.NO_TAPE);
        }
        Optional<BlobRef> program = store.put(player.getUUID(), image, upload.name());
        if (program.isEmpty()) {
            return UploadResultPayload.of(pos, UploadResultPayload.Status.STORE_FULL);
        }
        tape.set(ModDataComponents.PROGRAM, program.get());
        // Les étiquettes sont un confort : un quota plein ne fait pas échouer l'assemblage.
        SymbolTable symbols = SymbolTable.of(result.labels());
        tape.set(ModDataComponents.SYMBOLS, symbols.entries().isEmpty() ? null
                : store.put(player.getUUID(), symbols.encode(), upload.name()).orElse(null));
        return new UploadResultPayload(pos, UploadResultPayload.Status.OK, image.length, 0, "");
    }

    /** Lit un programme compilé : le serveur l'analyse lui-même. */
    private static UploadResultPayload writeProgram(ServerPlayer player, BlockPos pos,
                                                  TerminalSession.Upload upload, BlobStore store) {
        byte[] image;
        try {
            image = ProgramFile.read(upload.chunks().data()).image();
        } catch (ProgramFileException refused) {
            return new UploadResultPayload(pos, UploadResultPayload.Status.INVALID, 0, 0,
                    refused.reason().name().toLowerCase(Locale.ROOT));
        }
        if (image.length > MAX_PROGRAM_BYTES) {
            return new UploadResultPayload(pos, UploadResultPayload.Status.INVALID, 0, 0, "too_large");
        }
        Optional<BlobRef> program = store.put(player.getUUID(), image, upload.name());
        if (program.isEmpty()) {
            return UploadResultPayload.of(pos, UploadResultPayload.Status.STORE_FULL);
        }
        upload.tape().set(ModDataComponents.PROGRAM, program.get());
        upload.tape().remove(ModDataComponents.SOURCE);
        upload.tape().remove(ModDataComponents.SYMBOLS);
        return new UploadResultPayload(pos, UploadResultPayload.Status.OK, image.length, 0, "");
    }

    /** Ni contrôle ni code de mise en forme dans le nom d'une bande. */
    public static String cleanName(String name) {
        StringBuilder clean = new StringBuilder();
        name.chars().filter(c -> c >= 0x20 && c != 0x7F && c != '§' && !Character.isSurrogate((char) c))
                .limit(BlobRef.MAX_NAME_LENGTH).forEach(c -> clean.append((char) c));
        return clean.toString().strip();
    }
}
