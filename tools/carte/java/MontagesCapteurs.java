package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.block.display.LedMatrixBlockEntity;
import eu.teovidal.siliciumcraft.block.display.SevenSegmentBlockEntity;
import eu.teovidal.siliciumcraft.board.AmbientReader;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.network.ComputerControlPayload;
import eu.teovidal.siliciumcraft.network.DebuggerPayload;
import eu.teovidal.siliciumcraft.network.TerminalInputPayload;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Capteurs, afficheurs et programmes d'exemple : une veilleuse à photorésistance, un thermomètre à CTN, une flèche de
 * chantier en matrices de DEL, et trois montages pour les petits programmes livrés avec le mod.
 *
 * <p>Clés ajoutées aux plans : {@code "ordinateur"} (programme d'un châssis complet, étiquettes comprises),
 * {@code "clics"} (réglage d'un afficheur), {@code "pancarte"} et {@code "commande"} (panneau de bois qui lance une
 * commande quand on clique dessus).
 */
final class MontagesCapteurs implements FamilleDeMontages {

    private static final Path PROGRAMMES = Path.of(System.getProperty("carte.dossier", "."), "programmes");
    private static final UUID AUTEUR = new UUID(0, 1);
    private static final GameProfile VISITEUR = new GameProfile(new UUID(0, 2), "Visiteur");
    /** Celui qui reste devant le terminal : un joueur qui s'éloigne n'y est plus abonné. */
    private static final GameProfile OPERATEUR = new GameProfile(new UUID(0, 3), "Operateur");

    /** L'essai de chaque montage de la famille, créé au premier tick de la vérification. */
    private final Map<String, Essai> essais = new HashMap<>();

    @Override
    public String nom() {
        return "capteurs";
    }

    @Override
    public String titre() {
        return "capteurs, afficheurs, programmes";
    }

    // ---- Construction ---------------------------------------------------------------------------------------

    @Override
    public Optional<BoardDesign> carte(String nom) {
        return switch (nom) {
            case "veilleuse" -> Optional.of(DessinsCapteurs.veilleuse());
            case "sonde" -> Optional.of(DessinsCapteurs.sonde());
            case "fleche" -> Optional.of(DessinsCapteurs.fleche());
            default -> Optional.empty();
        };
    }

    /** {@code "@bande:<programme>"} : une bande qui porte le texte et le programme, comme écrite par le joueur. */
    @Override
    public Optional<ItemStack> objet(String nom) {
        if (!nom.startsWith("bande:")) {
            return Optional.empty();
        }
        String programme = nom.substring("bande:".length());
        ItemStack bande = ModItems.PROGRAM_TAPE.toStack();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        bande.set(ModDataComponents.SOURCE, BlobStore.get(server)
                .put(AUTEUR, source(programme).getBytes(StandardCharsets.UTF_8), programme).orElseThrow());
        graver(server, bande, programme);
        return Optional.of(bande);
    }

    /** Le texte d'un programme livré avec le mod, ou écrit pour la carte dans {@code tools/carte/programmes}. */
    private static String source(String programme) {
        for (ExampleProgram example : ExampleProgram.values()) {
            if (example.fileName().equals(programme + ".s")) {
                return example.source();
            }
        }
        try {
            return Files.readString(PROGRAMMES.resolve(programme + ".s"));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Met le programme et ses étiquettes sur une bande ou une carte ROM, comme le graveur de ROM. */
    private static void graver(MinecraftServer server, ItemStack support, String programme) {
        AsmResult built = Assembler.assemble(source(programme));
        if (!built.errors().isEmpty()) {
            throw new IllegalStateException(programme + " : " + built.errors());
        }
        BlobStore store = BlobStore.get(server);
        support.set(ModDataComponents.PROGRAM, store.put(AUTEUR, built.image(), programme).orElseThrow());
        support.set(ModDataComponents.SYMBOLS,
                store.put(AUTEUR, SymbolTable.of(built.labels()).encode(), programme).orElseThrow());
    }

    /** Alimentation, processeur, RAM, ROM gravée, entrées-sorties : les cinq cartes d'un ordinateur complet. */
    private static void ordinateur(ServerLevel level, ChassisBlockEntity chassis, String programme) {
        ItemStack rom = memoire(ModItems.ROM_CARD.toStack(), MacroKind.ROM);
        graver(level.getServer(), rom, programme);
        List<ItemStack> cartes = List.of(ModItems.POWER_CARD.toStack(),
                CardStacks.mount(ModItems.CPU_CARD.toStack(), List.of(ComputerTestKit.chip(ComputerTestKit.CPU))),
                memoire(ModItems.RAM_CARD.toStack(), MacroKind.RAM), rom, ModItems.IO_CARD.toStack());
        for (int slot = 0; slot < cartes.size(); slot++) {
            chassis.items().setStackInSlot(slot, cartes.get(slot));
        }
        chassis.setChanged();
    }

    private static ItemStack memoire(ItemStack vierge, MacroKind kind) {
        return CardStacks.mount(vierge, Collections.nCopies(4, ComputerTestKit.chip(MacroSpec.memory(kind))));
    }

    @Override
    public void regler(ServerLevel level, BlockPos at, JsonObject block) {
        if (block.has("ordinateur")) {
            ordinateur(level, (ChassisBlockEntity) level.getBlockEntity(at), block.get("ordinateur").getAsString());
        }
        if (block.has("clics")) {
            for (int i = 0; i < block.get("clics").getAsInt(); i++) {
                cliquer(level, at);
            }
        }
        if (block.has("pancarte")) {
            pancarte((SignBlockEntity) level.getBlockEntity(at), block);
        }
    }

    /** Écrit les deux faces ; la commande est sur chaque ligne, et la cire évite d'ouvrir l'éditeur de texte. */
    private static void pancarte(SignBlockEntity sign, JsonObject block) {
        SignText text = new SignText();
        ClickEvent click = new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + block.get("commande").getAsString());
        for (int line = 0; line < block.getAsJsonArray("pancarte").size(); line++) {
            text = text.setMessage(line, Component.literal(block.getAsJsonArray("pancarte").get(line).getAsString())
                    .withStyle(style -> style.withClickEvent(click)));
        }
        sign.setText(text, true);
        sign.setText(text, false);
        sign.setWaxed(true);
    }

    // ---- Vérification : le joueur, étape par étape ------------------------------------------------------------

    /** Clic main vide d'un joueur qui se tient au sud du bloc. */
    private static void cliquer(ServerLevel level, BlockPos at) {
        cliquer(level, at, joueur(level, VISITEUR, at));
    }

    private static void cliquer(ServerLevel level, BlockPos at, FakePlayer player) {
        level.getBlockState(at).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static FakePlayer joueur(ServerLevel level, GameProfile profil, BlockPos near) {
        FakePlayer player = FakePlayerFactory.get(level, profil);
        player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return player;
    }

    /**
     * Un geste, puis ce que le joueur doit voir.
     *
     * @param tenue ticks d'affilée pendant lesquels cela doit rester vrai
     */
    private record Etape(String nom, Runnable geste, int tenue, BooleanSupplier attendu) {
    }

    /** Une étape qui n'a pas abouti en 30 s de jeu n'aboutira plus. */
    private static final int ABANDON_TICKS = 600;
    /** Plus que la vérification entière : elle finit bien avant. */
    private static final int SPRINT_TICKS = 40_000;

    /** Joue les étapes l'une après l'autre et note combien de ticks chacune a pris. */
    private static final class Essai {
        private final Deque<Etape> suite;
        private final StringBuilder notes = new StringBuilder();
        private int debut = -1;
        private int tenus;
        private boolean abandon;

        private Essai(List<Etape> etapes) {
            suite = new ArrayDeque<>(etapes);
        }

        void tick(ServerLevel level, int tick) {
            if (abandon || suite.isEmpty()) {
                return;
            }
            Etape etape = suite.peek();
            if (debut < 0) {
                debut = tick;
                tenus = 0;
                etape.geste().run();
                return;
            }
            tenus = etape.attendu().getAsBoolean() ? tenus + 1 : 0;
            if (tenus >= etape.tenue()) {
                notes.append("\n   ").append(etape.nom()).append(" : ").append(tick - debut - tenus + 1)
                        .append(" ticks");
                suite.remove();
                debut = -1;
            } else if (tick - debut > ABANDON_TICKS) {
                abandon = true;
                accelerer(level); // une étape jouée à vitesse normale ne doit pas retenir les autres montages
            }
        }

        boolean fini() {
            return suite.isEmpty();
        }

        @Override
        public String toString() {
            return notes + (fini() ? "" : "\n   BLOQUÉ à : " + suite.peek().nom());
        }
    }

    private static final Runnable RIEN = () -> {
    };

    /** La vérification enchaîne les ticks aussi vite qu'elle peut. */
    private static void accelerer(ServerLevel level) {
        level.getServer().tickRateManager().requestGameToSprint(SPRINT_TICKS);
    }

    @Override
    public void jouer(ServerLevel level, String plan, BlockPos origine, int tick) {
        Essai essai = essais.computeIfAbsent(plan, id -> new Essai(switch (id) {
            case "veilleuse" -> veilleuse(level, origine);
            case "thermometre" -> thermometre(level, origine);
            case "fleche" -> fleche(level, origine);
            case "clignotants" -> clignotants(level, origine);
            case "bonjour" -> bonjour(level, origine);
            case "entree" -> entree(level, origine);
            default -> List.of();
        }));
        essai.tick(level, tick);
    }

    @Override
    public boolean reussi(ServerLevel level, String plan, BlockPos origine, int tick) {
        return essais.containsKey(plan) && essais.get(plan).fini();
    }

    @Override
    public String etat(ServerLevel level, String plan, BlockPos origine) {
        String notes = essais.containsKey(plan) ? essais.get(plan).toString() : "";
        return notes + switch (plan) {
            case "veilleuse" -> {
                PcbBlockEntity carte = bloc(level, origine.offset(6, 1, 1));
                yield "\n   mesure " + carte.sensedLux() + " lx, défaut " + carte.defect();
            }
            case "thermometre" -> "\n   code " + code(level, origine.offset(5, 1, 1)) + ", affiché « "
                    + chiffres(level, origine.offset(8, 1, 1)) + " »";
            case "fleche" -> "\n   image " + Long.toHexString(
                    MontagesCapteurs.<LedMatrixBlockEntity>bloc(level, origine.offset(6, 1, 1)).shown());
            default -> "";
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> T bloc(ServerLevel level, BlockPos at) {
        return (T) level.getBlockEntity(at);
    }

    private static boolean allumee(ServerLevel level, BlockPos lampe) {
        return level.getBlockState(lampe).getValue(LampBlock.LIT);
    }

    // ---- Veilleuse --------------------------------------------------------------------------------------------

    /**
     * Le jour, la nuit, puis les deux seuils : un bloc de lumière invisible au-dessus de la carte lui donne chaque
     * niveau voulu. Les seuils attendus viennent du calcul de {@link DessinsCapteurs#veilleuse}.
     */
    private static List<Etape> veilleuse(ServerLevel level, BlockPos origine) {
        PcbBlockEntity carte = bloc(level, origine.offset(6, 1, 1));
        BlockPos lampe = origine.offset(9, 5, 2);
        List<Etape> etapes = new ArrayList<>();
        etapes.add(new Etape("plein jour, lampe éteinte", RIEN, 40,
                () -> !allumee(level, lampe) && mesure(carte, 15)));
        etapes.add(new Etape("clic « la nuit », lampe allumée sans clignoter",
                () -> cliquer(level, origine.offset(3, 1, 2)), 100,
                () -> allumee(level, lampe) && mesure(carte, 7)));
        int[] niveaux = {8, 9, 10, 9, 8, 7};
        boolean[] eclaire = {true, true, false, false, false, true};
        for (int i = 0; i < niveaux.length; i++) {
            int niveau = niveaux[i];
            boolean attendu = eclaire[i];
            etapes.add(new Etape("lumière " + niveau + ", lampe " + (attendu ? "allumée" : "éteinte"),
                    () -> level.setBlock(carte.getBlockPos().above(), Blocks.LIGHT.defaultBlockState()
                            .setValue(LightBlock.LEVEL, niveau + 1), Block.UPDATE_ALL), 20,
                    () -> mesure(carte, niveau) && allumee(level, lampe) == attendu));
        }
        etapes.add(new Etape("lumière retirée, lampe allumée",
                () -> level.removeBlock(carte.getBlockPos().above(), false), 20, () -> allumee(level, lampe)));
        etapes.add(new Etape("clic « le jour », lampe éteinte", () -> cliquer(level, origine.offset(4, 1, 2)), 40,
                () -> !allumee(level, lampe) && mesure(carte, 15)));
        return etapes;
    }

    private static boolean mesure(PcbBlockEntity carte, int niveau) {
        return carte.sensedLux().equals(Optional.of(AmbientReader.luxOfLight(niveau)));
    }

    // ---- Thermomètre ------------------------------------------------------------------------------------------

    /** Segments a à g de chaque caractère que le thermomètre sait écrire. */
    private static final Map<Long, Character> CARACTERES = Map.ofEntries(Map.entry(0x3FL, '0'), Map.entry(0x06L, '1'),
            Map.entry(0x5BL, '2'), Map.entry(0x4FL, '3'), Map.entry(0x66L, '4'), Map.entry(0x6DL, '5'),
            Map.entry(0x7DL, '6'), Map.entry(0x07L, '7'), Map.entry(0x7FL, '8'), Map.entry(0x6FL, '9'),
            Map.entry(0x40L, '-'), Map.entry(0x63L, '°'), Map.entry(0x39L, 'C'), Map.entry(0L, ' '));

    /** Ce qu'un joueur lit sur les quatre chiffres, de gauche à droite. */
    private static String chiffres(ServerLevel level, BlockPos gauche) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            SevenSegmentBlockEntity chiffre = bloc(level, gauche.east(i));
            text.append(CARACTERES.getOrDefault(chiffre.shown(), '?'));
        }
        return text.toString();
    }

    /** Le nombre porté par un bus de 8 bits ; -1 si un conducteur n'est pas piloté. */
    private static int code(ServerLevel level, BlockPos cable) {
        return BoardManager.get(level).signals().readingAt(cable)
                .map(reading -> (reading.word().low() | reading.word().high()) == 0xFF ? reading.word().high() : -1)
                .orElse(-1);
    }

    /** Un bloc chaud ou froid posé devant la sonde ; les codes attendus viennent de {@link DessinsCapteurs#sonde}. */
    private static List<Etape> thermometre(ServerLevel level, BlockPos origine) {
        return List.of(temperature(level, origine, "au repos", Blocks.AIR, 72, "21°C"),
                temperature(level, origine, "bloc de magma", Blocks.MAGMA_BLOCK, 147, "51°C"),
                temperature(level, origine, "glace compactée", Blocks.PACKED_ICE, 41, " 6°C"),
                temperature(level, origine, "feu de camp", Blocks.CAMPFIRE, 169, "61°C"),
                temperature(level, origine, "bloc retiré", Blocks.AIR, 72, "21°C"));
    }

    private static Etape temperature(ServerLevel level, BlockPos origine, String nom, Block pose, int code,
                                     String affiche) {
        return new Etape(nom + ", code " + code + ", « " + affiche + " »",
                () -> level.setBlock(origine.offset(4, 1, 2), pose.defaultBlockState(), Block.UPDATE_ALL), 20,
                () -> code(level, origine.offset(5, 1, 1)) == code
                        && chiffres(level, origine.offset(8, 1, 1)).equals(affiche));
    }

    // ---- Flèche de chantier -------------------------------------------------------------------------------------

    private static final int MATRICES = 3;
    private static final int IMAGES = 4;

    private static List<Etape> fleche(ServerLevel level, BlockPos origine) {
        List<LedMatrixBlockEntity> matrices = IntStream.range(0, MATRICES)
                .<LedMatrixBlockEntity>mapToObj(i -> bloc(level, origine.offset(6 + i, 1, 1))).toList();
        BlockPos run = origine.offset(3, 1, 1);
        BlockPos sens = origine.offset(4, 1, 2);
        long[] figee = {0L};
        return List.of(
                new Etape("sous tension, tout éteint", RIEN, 20,
                        () -> matrices.stream().allMatch(matrix -> matrix.powered() && matrix.shown() == 0L)),
                new Etape("levier RUN, 4 images de suite vers la gauche", () -> cliquer(level, run), 1,
                        defile(matrices, false)),
                new Etape("levier SENS, 4 images de suite vers la droite", () -> cliquer(level, sens), 1,
                        defile(matrices, true)),
                new Etape("RUN baissé, image figée", () -> cliquer(level, run), 40, () -> {
                    boolean same = matrices.stream().allMatch(matrix -> matrix.shown() == figee[0]);
                    figee[0] = matrices.getFirst().shown();
                    return same && figee[0] != 0L;
                }));
    }

    /**
     * @return vrai quand toutes les matrices ont montré, ensemble, quatre images entières de ce sens, chacune suivie de
     *         la bonne ; entre deux, le balayage laisse voir le haut de l'une et le bas de l'autre
     */
    private static BooleanSupplier defile(List<LedMatrixBlockEntity> matrices, boolean droite) {
        int[] suivi = {-1, 0}; // dernière image entière, images d'affilée dans l'ordre
        return () -> {
            long image = matrices.getFirst().shown();
            if (matrices.stream().allMatch(matrix -> matrix.shown() == image)) {
                IntStream.range(0, IMAGES).filter(t -> DessinsCapteurs.image(t, droite) == image && t != suivi[0])
                        .forEach(t -> {
                            suivi[1] = t == (suivi[0] + 1) % IMAGES ? suivi[1] + 1 : 0;
                            suivi[0] = t;
                        });
            }
            return suivi[1] >= IMAGES;
        };
    }

    // ---- Clignotant et chenillard ---------------------------------------------------------------------------------

    /** Un quart de seconde, la durée d'un pas des deux programmes, en ticks. */
    private static final int PAS_TICKS = 5;
    private static final int PAS_SUIVIS = 12;

    /**
     * Ces deux étapes se jouent à 20 ticks par seconde. La vérification enchaîne les ticks aussi vite qu'elle peut ;
     * l'ordinateur, calculé sur un autre fil, prend alors du retard et son rythme en ticks n'est plus celui du joueur.
     */
    private static List<Etape> clignotants(ServerLevel level, BlockPos origine) {
        BlockPos lampe = origine.offset(5, 1, 2);
        // L'ordre du programme : droite, gauche, avant, dessus.
        List<BlockPos> ronde = Stream.of(new int[] {9, 1, 1}, new int[] {7, 1, 1}, new int[] {8, 1, 2},
                new int[] {8, 2, 1}).map(at -> origine.offset(at[0], at[1], at[2])).toList();
        return List.of(
                new Etape("clignotant : " + PAS_SUIVIS + " changements, un tous les " + PAS_TICKS + " ticks",
                        () -> level.getServer().tickRateManager().stopSprinting(), 1, clignote(level, lampe)),
                new Etape("chenillard : " + PAS_SUIVIS + " lampes allumées dans l'ordre", RIEN, 1,
                        tourne(level, ronde)),
                new Etape("fin", () -> accelerer(level), 1, () -> true));
    }

    private static BooleanSupplier clignote(ServerLevel level, BlockPos lampe) {
        boolean[] avant = {allumee(level, lampe)};
        int[] compte = {0, 0}; // ticks depuis le dernier changement, changements réguliers d'affilée
        return () -> {
            compte[0]++;
            if (allumee(level, lampe) != avant[0]) {
                avant[0] = !avant[0];
                compte[1] = compte[0] == PAS_TICKS ? compte[1] + 1 : 0;
                compte[0] = 0;
            }
            return compte[1] >= PAS_SUIVIS;
        };
    }

    private static BooleanSupplier tourne(ServerLevel level, List<BlockPos> ronde) {
        boolean[] avant = new boolean[ronde.size()];
        int[] suivi = {-1, 0}; // dernière lampe allumée, allumages d'affilée dans l'ordre
        return () -> {
            for (int i = 0; i < avant.length; i++) {
                boolean lit = level.getBlockState(ronde.get(i)).getValue(RedstoneLampBlock.LIT);
                if (lit && !avant[i]) {
                    suivi[1] = i == (suivi[0] + 1) % avant.length ? suivi[1] + 1 : 0;
                    suivi[0] = i;
                }
                avant[i] = lit;
            }
            return suivi[1] >= PAS_SUIVIS;
        };
    }

    // ---- Terminal et débogueur --------------------------------------------------------------------------------------

    private static String ecran(TerminalBlockEntity terminal) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < TerminalBuffer.ROWS; row++) {
            text.append(terminal.screen().line(row).stripTrailing()).append('\n');
        }
        return text.toString().stripTrailing();
    }

    /**
     * Les gestes d'écran passent par les méthodes que les paquets du terminal appellent sur le serveur : taper une
     * touche ({@code input}), un bouton de marche ({@code control}), le débogueur ({@code debug}).
     */
    private static List<Etape> bonjour(ServerLevel level, BlockPos origine) {
        ChassisBlockEntity chassis = bloc(level, origine.offset(3, 1, 1));
        TerminalBlockEntity terminal = bloc(level, origine.offset(4, 1, 1));
        BlockPos at = terminal.getBlockPos();
        FakePlayer player = joueur(level, OPERATEUR, at);
        int envoyer = Assembler.assemble(source("hello")).labels().get("envoyer");
        String accueil = "Bonjour ! Hello!\nTapez quelque chose / type something :";
        return List.of(
                new Etape("phrase d'accueil", RIEN, 1, () -> ecran(terminal).equals(accueil)),
                new Etape("deux touches répétées", () -> {
                    cliquer(level, at, player);
                    taper(player, at, "ok");
                }, 1, () -> ecran(terminal).equals(accueil + "\nok")),
                new Etape("point d'arrêt sur « envoyer », rien ne s'arrête encore", () -> {
                    exiger(TerminalPayloadHandlers.debug(player,
                            new DebuggerPayload(at, DebuggerPayload.Action.OPEN, 0, "")));
                    exiger(TerminalPayloadHandlers.debug(player,
                            new DebuggerPayload(at, DebuggerPayload.Action.BREAKPOINT, 0, "envoyer")));
                    exiger(TerminalPayloadHandlers.debug(player,
                            new DebuggerPayload(at, DebuggerPayload.Action.CLOSE, 0, "")));
                }, 20, () -> chassis.status() == ChassisStatus.RUNNING),
                new Etape("touche A : arrêt avant de l'écrire", () -> taper(player, at, "A"), 20,
                        () -> chassis.status() != ChassisStatus.RUNNING && pc(chassis) == envoyer
                                && ecran(terminal).equals(accueil + "\nok")),
                new Etape("« Pas à pas » : une instruction", () -> commander(player, at, Computer.Control.STEP), 5,
                        () -> pc(chassis) == envoyer + 4),
                new Etape("« Marche » : la lettre s'écrit",
                        () -> commander(player, at, Computer.Control.RUN), 20,
                        () -> chassis.status() == ChassisStatus.RUNNING && ecran(terminal).equals(accueil + "\nokA")));
    }

    private static int pc(ChassisBlockEntity chassis) {
        return chassis.monitor().map(monitor -> monitor.pc()).orElse(-1);
    }

    private static void taper(FakePlayer player, BlockPos at, String keys) {
        exiger(TerminalPayloadHandlers.input(player,
                new TerminalInputPayload(at, keys.getBytes(StandardCharsets.UTF_8))));
    }

    private static void commander(FakePlayer player, BlockPos at, Computer.Control control) {
        exiger(TerminalPayloadHandlers.control(player, new ComputerControlPayload(at, control)));
    }

    private static void exiger(boolean accepte) {
        if (!accepte) {
            throw new IllegalStateException("geste refusé par le terminal");
        }
    }

    // ---- Entrée --------------------------------------------------------------------------------------------

    /** Trois leviers de plus en plus loin : la poudre perd un niveau par bloc. */
    private static List<Etape> entree(ServerLevel level, BlockPos origine) {
        TerminalBlockEntity terminal = bloc(level, origine.offset(6, 2, 1));
        BlockPos lampe = origine.offset(7, 1, 1);
        List<Etape> etapes = new ArrayList<>();
        List<String> lignes = new ArrayList<>(List.of("00"));
        etapes.add(lecture(level, terminal, lampe, "au repos", RIEN, lignes, false));
        int[] leviers = {5, 3, 1};
        String[] niveaux = {"15", "13", "11"};
        for (int i = 0; i < leviers.length; i++) {
            BlockPos levier = origine.offset(leviers[i], 1, 2);
            lignes.add(niveaux[i]);
            etapes.add(lecture(level, terminal, lampe, "levier " + (i + 1) + " levé, " + niveaux[i],
                    () -> cliquer(level, levier), lignes, true));
            lignes.add("00");
            etapes.add(lecture(level, terminal, lampe, "levier " + (i + 1) + " baissé, 00",
                    () -> cliquer(level, levier), lignes, false));
        }
        return etapes;
    }

    private static Etape lecture(ServerLevel level, TerminalBlockEntity terminal, BlockPos lampe, String nom,
                                 Runnable geste, List<String> lignes, boolean lit) {
        String attendu = String.join("\n", lignes);
        return new Etape(nom, geste, 20, () -> ecran(terminal).equals(attendu)
                && level.getBlockState(lampe).getValue(RedstoneLampBlock.LIT) == lit);
    }
}
