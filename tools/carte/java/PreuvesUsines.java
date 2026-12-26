package eu.teovidal.siliciumcraft.gametest;

import com.mojang.authlib.GameProfile;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.network.KeyboardKeyPayload;
import eu.teovidal.siliciumcraft.network.KeyboardPayloadHandlers;
import eu.teovidal.siliciumcraft.network.TerminalInputPayload;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.audio.rack.ModuleWorkshop;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * Preuves des montages d'origine pour lesquels « c'est alimenté » ne suffit pas : le son des synthés, ce que font les
 * programmes à l'écran, et l'établi à la main du montage de silicium. Appelée par {@link CarteUsines} toutes les dix
 * ticks jusqu'à ce que la preuve soit faite.
 */
final class PreuvesUsines {

    private static final Set<String> CONCERNES =
            Set.of("premier-son", "boite-a-rythmes", "voix", "sequenceur", "echecs", "cube", "silicium");
    private static final GameProfile OPERATEUR = new GameProfile(new UUID(0, 4), "Preuves");

    /** Résultat des synthés, calculés une seule fois. */
    private final Map<String, Boolean> sons = new HashMap<>();
    /** Ce que la preuve a vu en dernier, pour le journal. */
    private final Map<String, String> constats = new HashMap<>();
    private final Map<String, Integer> etapes = new HashMap<>();
    private final Map<String, Integer> reprises = new HashMap<>();
    private final Map<String, String> images = new HashMap<>();

    boolean concerne(String plan) {
        return CONCERNES.contains(plan);
    }

    String etat(String plan) {
        return constats.containsKey(plan) ? "{preuve : " + constats.get(plan) + "} " : "";
    }

    /**
     * @param coin coin sud-ouest du montage, au niveau du sol : les tonneaux de recharge sont juste à l'ouest
     * @param mots mots reçus par le rack du séquenceur
     */
    boolean prouve(ServerLevel level, String plan, BlockPos origine, BlockPos coin, Set<BusWord> mots, int tick) {
        return switch (plan) {
            case "premier-son", "boite-a-rythmes", "voix", "sequenceur" ->
                    sons.computeIfAbsent(plan, id -> son(level, id, origine, mots));
            case "echecs" -> echecs(level, origine);
            case "cube" -> cube(level, origine, tick);
            case "silicium" -> silicium(level, origine, coin);
            default -> throw new IllegalArgumentException(plan);
        };
    }

    // ---- Gestes du joueur -------------------------------------------------------------------------------------

    private static FakePlayer joueur(ServerLevel level, BlockPos near) {
        FakePlayer player = FakePlayerFactory.get(level, OPERATEUR);
        player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return player;
    }

    // ---- Synthés ----------------------------------------------------------------------------------------------

    /** Des tranches de 50 ms, calculées par le moteur que le client du jeu utilise. */
    private static final class Ecoute {
        private static final int TRANCHE = ModuleVoice.RATE_HZ / 20 / RackPlayer.BLOCK * RackPlayer.BLOCK;
        /** Les voix se construisent sur un autre fil : on l'attend au plus ce temps-là. */
        private static final int ATTENTES = 500;
        private final short[] tampon = new short[TRANCHE];
        private final RackPlayer player;
        private int crete;
        private int montees;

        private Ecoute(RackPlayer player) {
            this.player = player;
        }

        private void tranche() {
            player.render(tampon, TRANCHE);
            crete = 0;
            montees = 0;
            for (int i = 0; i < TRANCHE; i++) {
                crete = Math.max(crete, Math.abs(tampon[i]));
                if (i > 0 && tampon[i - 1] < 0 && tampon[i] >= 0) {
                    montees++;
                }
            }
        }

        /** @return faux si rien ne sort après l'attente */
        private boolean attendre() {
            for (int i = 0; i < ATTENTES; i++) {
                tranche();
                if (crete > 500) {
                    return true;
                }
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
            return false;
        }

        /** Laisse passer {@code avant} tranches, puis mesure sur les {@code sur} suivantes. */
        private Mesure mesurer(int avant, int sur) {
            for (int i = 0; i < avant; i++) {
                tranche();
            }
            int max = 0;
            int total = 0;
            for (int i = 0; i < sur; i++) {
                tranche();
                max = Math.max(max, crete);
                total += montees;
            }
            return new Mesure(max, total * (double) ModuleVoice.RATE_HZ / ((long) sur * TRANCHE));
        }
    }

    private record Mesure(int crete, double hertz) {
    }

    private boolean son(ServerLevel level, String plan, BlockPos origine, Set<BusWord> mots) {
        AudioRackBlockEntity rack = (AudioRackBlockEntity) level.getBlockEntity(
                origine.offset(plan.equals("sequenceur") ? 5 : 3, 1, 0));
        try (ModuleWorkshop atelier = new ModuleWorkshop()) {
            RackPlayer player = new RackPlayer(atelier);
            player.update(rack.state(), true);
            player.begin(rack.signals());
            Ecoute ecoute = new Ecoute(player);
            return switch (plan) {
                case "premier-son" -> premierSon(ecoute);
                case "boite-a-rythmes" -> boite(ecoute);
                case "voix" -> voix(level, origine, rack, ecoute);
                default -> sequence(ecoute, mots);
            };
        }
    }

    private boolean constat(String plan, boolean ok, String texte) {
        constats.put(plan, texte);
        System.out.println("CARTE PREUVE " + plan + (ok ? " : " : " manquée : ") + texte);
        return ok;
    }

    private boolean premierSon(Ecoute ecoute) {
        if (!ecoute.attendre()) {
            return constat("premier-son", false, "silence");
        }
        Mesure m = ecoute.mesurer(20, 20);
        return constat("premier-son", m.crete() > 2000 && Math.abs(m.hertz() / 460.0 - 1) < 0.05,
                String.format("son continu, crête %d, %.0f Hz", m.crete(), m.hertz()));
    }

    /** Des coups séparés par du silence, et dont la force change : l'accent du troisième module. */
    private boolean boite(Ecoute ecoute) {
        if (!ecoute.attendre()) {
            return constat("boite-a-rythmes", false, "silence");
        }
        List<Integer> coups = new ArrayList<>();
        int calme = 0;
        for (int t = 0; t < 480; t++) { // 24 s
            ecoute.tranche();
            if (ecoute.crete > 1500 && calme >= 6) {
                coups.add(ecoute.crete);
            } else if (!coups.isEmpty() && calme == 0) {
                coups.set(coups.size() - 1, Math.max(coups.getLast(), ecoute.crete));
            }
            calme = ecoute.crete < 600 ? calme + 1 : 0;
        }
        boolean ok = coups.size() >= 2
                && coups.stream().mapToInt(c -> c).min().orElse(0)
                        < 0.75 * coups.stream().mapToInt(c -> c).max().orElse(0);
        return constat("boite-a-rythmes", ok, coups.size() + " coups séparés par du silence, forces " + coups);
    }

    /** La touche passe par le paquet du clavier, comme à l'écran ; le rack rend ce qu'il a reçu. */
    private boolean toucher(ServerLevel level, BlockPos origine, AudioRackBlockEntity rack, Ecoute ecoute, int note,
            boolean enfoncee) {
        BlockPos clavier = origine.offset(3, 1, 2);
        boolean recue = KeyboardPayloadHandlers.key(joueur(level, clavier),
                new KeyboardKeyPayload(clavier, 0, new RackSignals.Key(note, enfoncee)));
        if (recue) {
            ecoute.player.play(rack.signals().key());
        }
        return recue;
    }

    private boolean voix(ServerLevel level, BlockPos origine, AudioRackBlockEntity rack, Ecoute ecoute) {
        Mesure avant = ecoute.mesurer(0, 20);
        if (!toucher(level, origine, rack, ecoute, 0, true)) {
            return constat("voix", false, "la touche n'arrive pas au rack");
        }
        if (!ecoute.attendre()) {
            return constat("voix", false, "silence, touche enfoncée");
        }
        Mesure grave = ecoute.mesurer(20, 20);
        toucher(level, origine, rack, ecoute, 0, false);
        Mesure relache = ecoute.mesurer(40, 20);
        toucher(level, origine, rack, ecoute, 12, true);
        Mesure aigu = ecoute.mesurer(20, 20);
        toucher(level, origine, rack, ecoute, 12, false);
        boolean ok = avant.crete() < 100 && relache.crete() < 100
                && Math.abs(grave.hertz() / 261.6 - 1) < 0.05 && Math.abs(aigu.hertz() / grave.hertz() - 2) < 0.1;
        return constat("voix", ok, String.format("sans touche %d puis %d ; do %.0f Hz, do à l'octave %.0f Hz",
                avant.crete(), relache.crete(), grave.hertz(), aigu.hertz()));
    }

    /** Chaque mot reçu du séquenceur, tenu 1,5 s : il faut huit hauteurs qui s'entendent. */
    private boolean sequence(Ecoute ecoute, Set<BusWord> mots) {
        List<Double> notes = new ArrayList<>();
        boolean pret = false;
        int date = 0;
        // Rangés pour que deux passes écoutent les mots dans le même ordre.
        for (BusWord mot : mots.stream().sorted(java.util.Comparator.comparing(BusWord::toString)).toList()) {
            date += 1000;
            ecoute.player.bus(date, mot);
            if (!pret) {
                pret = ecoute.attendre();
            }
            Mesure m = ecoute.mesurer(20, 10);
            if (m.crete() > 500 && notes.stream().noneMatch(n -> Math.abs(n / m.hertz() - 1) < 0.025)) {
                notes.add(m.hertz());
            }
        }
        return constat("sequenceur", notes.size() >= 8, notes.size() + " hauteurs différentes : "
                + notes.stream().sorted().map(n -> String.valueOf(Math.round(n))).toList() + " Hz");
    }

    // ---- Ordinateurs -------------------------------------------------------------------------------------------

    private static TerminalBlockEntity terminal(ServerLevel level, BlockPos origine) {
        return (TerminalBlockEntity) level.getBlockEntity(origine.offset(4, 1, 0));
    }

    private static String ecran(TerminalBlockEntity terminal) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < TerminalBuffer.ROWS; row++) {
            text.append(terminal.screen().line(row).stripTrailing()).append('\n');
        }
        return text.toString();
    }

    private static void taper(ServerLevel level, TerminalBlockEntity terminal, String touches) {
        BlockPos at = terminal.getBlockPos();
        FakePlayer player = joueur(level, at);
        level.getBlockState(at).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        if (!TerminalPayloadHandlers.input(player,
                new TerminalInputPayload(at, touches.getBytes(StandardCharsets.UTF_8)))) {
            throw new IllegalStateException("touches refusées par le terminal");
        }
    }

    /** @return la ligne de l'échiquier de ce rang, sans les espaces ; vide si elle n'est pas à l'écran */
    private static String rang(String ecran, char rang) {
        return ecran.lines().map(l -> l.replace(" ", "")).filter(l -> l.length() >= 9 && l.charAt(0) == rang)
                .findFirst().orElse("");
    }

    private boolean echecs(ServerLevel level, BlockPos origine) {
        TerminalBlockEntity terminal = terminal(level, origine);
        String ecran = ecran(terminal);
        boolean plateau = ecran.contains("a b c d e f g h") && ecran.contains("Coup : e2e4");
        if (etapes.getOrDefault("echecs", 0) == 0) {
            if (plateau && rang(ecran, '2').startsWith("2PPPPPPPP") && rang(ecran, '4').startsWith("4........")) {
                taper(level, terminal, "e2e4\n");
                etapes.put("echecs", 1);
            }
            constats.put("echecs", "plateau de départ attendu");
            return false;
        }
        boolean joue = plateau && ecran.contains("PB") && rang(ecran, '2').startsWith("2PPPP.PPP")
                && rang(ecran, '4').startsWith("4....P...");
        constats.put("echecs", joue ? "e2e4 joué : pion de e2 en e4, réponse PB" : "e2e4 tapé, coup non vu");
        return joue;
    }

    private boolean cube(ServerLevel level, BlockPos origine, int tick) {
        TerminalBlockEntity terminal = terminal(level, origine);
        String ecran = ecran(terminal);
        boolean dessin = ecran.contains("tourner X/Y") && ecran.chars().filter(c -> c == '#').count() > 40;
        int etape = etapes.getOrDefault("cube", 0);
        if (!dessin || tick < reprises.getOrDefault("cube", 0)) {
            constats.putIfAbsent("cube", "cube et aide attendus à l'écran");
            return false;
        }
        switch (etape) {
            case 0 -> taper(level, terminal, " "); // Espace : arrêt
            case 1 -> images.put("cube", ecran);
            case 2 -> {
                if (!ecran.equals(images.get("cube"))) {
                    constats.put("cube", "Espace n'arrête pas le cube");
                    return false;
                }
                taper(level, terminal, "\u001B[A\u001B[A\u001B[A"); // trois fois la flèche du haut
            }
            default -> {
                boolean tourne = !ecran.equals(images.get("cube"));
                constats.put("cube", tourne ? "arrêté par Espace, puis relancé par la flèche du haut"
                        : "la flèche ne fait pas tourner le cube");
                return tourne;
            }
        }
        etapes.put("cube", etape + 1);
        reprises.put("cube", tick + 60);
        return false;
    }

    // ---- Silicium : les trois machines du sud, à la main -----------------------------------------------------------

    /** @return un objet pris dans un tonneau du montage ; vide s'il n'y en a pas */
    private static ItemStack duTonneau(ServerLevel level, BlockPos coin, Item item, int n) {
        for (BlockPos at : BlockPos.betweenClosed(coin.offset(-8, 0, -3), coin.offset(-1, 1, 1))) {
            if (level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.BARREL)
                    && level.getBlockEntity(at) instanceof Container tonneau) {
                for (int i = 0; i < tonneau.getContainerSize(); i++) {
                    if (tonneau.getItem(i).is(item) && tonneau.getItem(i).getCount() >= n) {
                        return tonneau.removeItem(i, n);
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Le plan de puce du tonneau : celui qui porte un dessin. */
    private static ItemStack plan(ServerLevel level, BlockPos coin) {
        return duTonneau(level, coin, SiliconGameTests.plan(SiliconGameTests.design(10_000)).getItem(), 1);
    }

    private boolean silicium(ServerLevel level, BlockPos origine, BlockPos coin) {
        MachineBlockEntity aligneur = (MachineBlockEntity) level.getBlockEntity(origine.offset(0, 1, 8));
        MachineBlockEntity procede = (MachineBlockEntity) level.getBlockEntity(origine.offset(2, 1, 8));
        MachineBlockEntity testeur = (MachineBlockEntity) level.getBlockEntity(origine.offset(4, 1, 8));
        Container wafers = (Container) level.getBlockEntity(origine.offset(1, 1, 4));
        // Dans l'ordre du panneau.
        Item[] matieres = {ModItems.PROCESS_GAS.get(), net.minecraft.world.item.Items.BONE_MEAL,
                ModItems.PROCESS_GAS.get(), net.minecraft.world.item.Items.BONE_MEAL,
                net.minecraft.world.item.Items.CLAY_BALL, ModItems.PROCESS_GAS.get(), ModItems.COPPER_WIRE.get()};
        int etape = etapes.getOrDefault("silicium", 0);
        if (etape == 0) {
            int polis = 0;
            for (int i = 0; i < wafers.getContainerSize(); i++) {
                polis += wafers.getItem(i).is(ModItems.WAFER.get()) ? wafers.getItem(i).getCount() : 0;
            }
            if (polis < 16) {
                constats.put("silicium", polis + " wafers polis sur 16");
                return false;
            }
            if (!poser(aligneur, 0, duTonneau(level, coin, ModItems.MASK_BLANK.get(), 7))
                    || !poser(aligneur, 1, plan(level, coin))) {
                constats.put("silicium", "masques vierges ou plan absents du tonneau");
                return false;
            }
            etapes.put("silicium", 1);
        } else if (etape == 1) {
            if (!aligneur.items().getStackInSlot(3).isEmpty()) {
                poser(aligneur, 1, aligneur.items().extractItem(3, 1, false));
                poser(aligneur, 0, wafers.removeItem(0, 1));
                poser(aligneur, 2, duTonneau(level, coin, ModItems.PHOTORESIST.get(), 1));
                etapes.put("silicium", 2);
            }
            constats.put("silicium", "jeu de masques : " + aligneur.status());
        } else if (etape <= 15) {
            int couche = (etape - 2) / 2;
            if (etape % 2 == 0) {
                constats.put("silicium", "couche " + (couche + 1) + ", aligneur : " + aligneur.status());
                if (!aligneur.items().getStackInSlot(3).isEmpty()) {
                    poser(procede, 0, aligneur.items().extractItem(3, 1, false));
                    poser(procede, 1, duTonneau(level, coin, matieres[couche], 1));
                    etapes.put("silicium", etape + 1);
                }
            } else {
                constats.put("silicium", "couche " + (couche + 1) + ", procédé : " + procede.status());
                if (!procede.items().getStackInSlot(10).isEmpty()) {
                    ItemStack wafer = procede.items().extractItem(10, 1, false);
                    if (couche < 6) {
                        poser(aligneur, 0, wafer);
                        poser(aligneur, 2, duTonneau(level, coin, ModItems.PHOTORESIST.get(), 1));
                    } else {
                        poser(testeur, 0, wafer);
                        poser(testeur, 1, plan(level, coin));
                        poser(testeur, 2, duTonneau(level, coin, ModItems.DIP_PACKAGE.get(), 64));
                    }
                    etapes.put("silicium", etape + 1);
                }
            }
        } else {
            ItemStack puces = testeur.items().getStackInSlot(3);
            boolean ok = puces.is(ModItems.CHIP.get()) && puces.getCount() > 0;
            constats.put("silicium", ok ? "masques, 7 couches et test : " + puces.getCount() + " puces bonnes"
                    : "testeur : " + testeur.status());
            return ok;
        }
        return false;
    }

    private static boolean poser(MachineBlockEntity machine, int slot, ItemStack stack) {
        machine.items().setStackInSlot(slot, stack);
        return !stack.isEmpty();
    }
}
