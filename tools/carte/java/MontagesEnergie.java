package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonObject;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.block.ContactorBlock;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.block.display.SevenSegmentBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Énergie et commande : dynamo, lampe, contacteur, ponts avec le FE, pertes dans les câbles. */
final class MontagesEnergie implements FamilleDeMontages {

    /** Demi-période du clignotant : 10 ticks, soit une lampe allumée puis éteinte chaque seconde. */
    private static final long BLINK_HALF_PERIOD_PS = 500_000_000_000L;
    /** Demi-période du serpent : 5 ticks, soit un segment de plus tous les demi-secondes. */
    private static final long SNAKE_HALF_PERIOD_PS = 250_000_000_000L;
    /** « rISC » : un chiffre par octet, le plus à gauche dans les conducteurs 24 à 31. */
    private static final int WORD = 0x50306D39;
    /** Valeurs différentes du serpent : un compteur de Johnson à 6 bascules en a 12. */
    private static final int SNAKE_VALUES = 12;

    private static final GateModel NOT = new GateModel(new UUID(0, 1), "NOT", GateType.NOT, 1,
            GateSpecs.combinational(3_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 1, "pmos", 1)));
    private static final GateModel AND = new GateModel(new UUID(0, 3), "AND", GateType.AND, 2,
            GateSpecs.combinational(6_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 3, "pmos", 3)));
    private static final GateModel FLIP_FLOP = new GateModel(new UUID(0, 2), "DFF", GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5_000, 10_000, 1.0e-9, 1.0e-8, 50), new Bom(Map.of("nmos", 10, "pmos", 10)));

    /** Ce que la vérification a vu d'un montage. */
    private static final class Suivi {
        private boolean reussi;
        /** Ticks passés depuis que tout le montage est simulé. */
        private int age;
        private String mesure = "";
        private int debut = -1;
        private int etape;
        private int bascules;
        private int premiere = -1;
        private boolean ferme;
        private double entreeJ;
        private double sortieJ;
        private double reserveFe;
        private final Set<Long> valeurs = new HashSet<>();
    }

    private final Map<String, Suivi> suivis = new HashMap<>();

    @Override
    public String nom() {
        return "energie";
    }

    @Override
    public String titre() {
        return "énergie, protection, bus";
    }

    @Override
    public Optional<BoardDesign> carte(String nom) {
        return switch (nom) {
            case "energie_clignotant" -> Optional.of(clignotant());
            case "energie_serpent" -> Optional.of(serpent());
            case "energie_mot" -> Optional.of(BoardTestKit.constant(32, WORD));
            default -> Optional.empty();
        };
    }

    /** Y = RUN ET horloge. RUN à gauche, Y à droite. */
    private static BoardDesign clignotant() {
        List<LogicPart> parts = new ArrayList<>();
        place(parts, new LogicElement.Input(1), "RUN", "run");
        place(parts, new LogicElement.Clock(BLINK_HALF_PERIOD_PS, true), "Y1", "clk");
        place(parts, new LogicElement.Gate(AND.id()), "U1", "run", "clk", "y");
        place(parts, new LogicElement.Output(1), "Y", "y");
        return logique("CLIGNOTANT", parts);
    }

    /**
     * Compteur de Johnson sur six bascules, une par segment a à f : ils s'allument un à un, puis s'éteignent dans le
     * même ordre. RUN à 0 le remplit de zéros.
     */
    private static BoardDesign serpent() {
        List<LogicPart> parts = new ArrayList<>();
        place(parts, new LogicElement.Input(1), "RUN", "run");
        place(parts, new LogicElement.Clock(SNAKE_HALF_PERIOD_PS, true), "Y1", "clk");
        place(parts, new LogicElement.Gate(NOT.id()), "U1", "q5", "nq5");
        place(parts, new LogicElement.Gate(AND.id()), "U2", "nq5", "run", "d0");
        String previous = "d0";
        for (int i = 0; i < 6; i++) {
            place(parts, new LogicElement.Gate(FLIP_FLOP.id()), "U" + (3 + i), previous, "clk", "q" + i);
            previous = "q" + i;
        }
        place(parts, new LogicElement.Constant(1, 0), "K1", "zero");
        place(parts, new LogicElement.Output(8), "D", "bus");
        place(parts, new LogicElement.Splitter(8), "S1", "bus", "q0", "q1", "q2", "q3", "q4", "q5", "zero", "zero");
        return logique("SERPENT", parts);
    }

    /** Ajoute un élément dont chaque broche porte l'étiquette d'un net. */
    private static void place(List<LogicPart> sheet, LogicElement element, String ref, String... nets) {
        LogicPart placed = new LogicPart(element, 0, 24 * sheet.size(), Orientation.R0, ref);
        LogicDesign gates = new LogicDesign(new LogicSheet("", List.of(), List.of()), List.of(),
                List.of(NOT, AND, FLIP_FLOP), Map.of());
        List<LogicPin> pins = LogicSymbols.pins(element, gates);
        sheet.add(placed);
        for (int i = 0; i < nets.length; i++) {
            GridPoint at = placed.positionOf(pins.get(i));
            sheet.add(new LogicPart(new LogicElement.Label(nets[i], pins.get(i).width()), at.x(), at.y(),
                    Orientation.R0, "L" + sheet.size()));
        }
    }

    private static BoardDesign logique(String name, List<LogicPart> parts) {
        LogicDesign design = new LogicDesign(new LogicSheet(name, parts, List.of()), List.of(),
                List.of(NOT, AND, FLIP_FLOP), Map.of());
        return new BoardDesign.Logic(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }

    /** La clé {@code conducteur} d'un afficheur : autant de clics qu'en ferait le joueur. */
    @Override
    public void regler(ServerLevel level, BlockPos at, JsonObject block) {
        if (block.has("conducteur")) {
            SevenSegmentBlockEntity digit = (SevenSegmentBlockEntity) level.getBlockEntity(at);
            for (int i = 0; i < 4 && digit.offset() != block.get("conducteur").getAsInt(); i++) {
                clic(level, at);
            }
        }
    }

    @Override
    public void jouer(ServerLevel level, String plan, BlockPos origine, int tick) {
        if (!plan.startsWith("energie-")) {
            return;
        }
        Suivi s = suivis.computeIfAbsent(plan, key -> new Suivi());
        // Le serveur accéléré compte des ticks avant que les chunks éloignés soient simulés : les gestes, et les
        // durées mesurées, partent du moment où le montage tourne vraiment.
        if (s.reussi || !simule(level, origine)) {
            return;
        }
        tick = ++s.age + 80;
        switch (plan) {
            case "energie-manivelle" -> manivelle(level, origine, tick, s);
            case "energie-pertes" -> pertes(level, origine, tick, s);
            case "energie-protection" -> protection(level, origine, tick, s);
            case "energie-contacteur" -> contacteur(level, origine, tick, s);
            case "energie-pont" -> pont(level, origine, tick, s);
            case "energie-bus" -> bus(level, origine, tick, s);
            default -> throw new IllegalStateException(plan);
        }
    }

    @Override
    public boolean reussi(ServerLevel level, String plan, BlockPos origine, int tick) {
        return !plan.startsWith("energie-") || suivis.containsKey(plan) && suivis.get(plan).reussi;
    }

    @Override
    public String etat(ServerLevel level, String plan, BlockPos origine) {
        Suivi s = suivis.get(plan);
        return s == null ? "" : s.mesure;
    }

    /** Vrai quand les blocs et les entités de tout le montage sont simulés (24 × 15 blocs au plus). */
    private static boolean simule(ServerLevel level, BlockPos origine) {
        for (int x = -1; x <= 24; x += 5) {
            for (int z = -8; z <= 15; z += 5) {
                BlockPos at = origine.offset(x, 1, z);
                if (!level.shouldTickBlocksAt(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- Les gestes du joueur, et ce qu'il doit voir ----------------------------------------------------

    /** Un tour de manivelle : la lampe s'allume, puis s'éteint quand la dynamo s'arrête. */
    private void manivelle(ServerLevel level, BlockPos o, int tick, Suivi s) {
        BlockPos dynamo = o.offset(0, 1, 3);
        BlockPos lamp = o.offset(3, 1, 1);
        if (s.debut < 0) {
            if (!allumee(level, lamp)) {
                clic(level, dynamo);
                s.debut = tick;
            }
        } else if (s.etape == 0 && allumee(level, lamp) && volts(level, lamp) > 11.0) {
            s.mesure = f("lampe %.2f V %.2f A", volts(level, lamp), amperes(level, lamp));
            s.etape = 1;
        } else if (s.etape == 1 && !allumee(level, lamp)) {
            s.mesure += f(", éteinte %.1f s après le clic", (tick - s.debut) / 20.0);
            s.reussi = true;
        }
    }

    /** Au bout du fil fin, la rampe reste éteinte ; au bout du câble de puissance, elle éclaire. */
    private void pertes(ServerLevel level, BlockPos o, int tick, Suivi s) {
        if (tick < 140) {
            return;
        }
        BlockPos fine = o.offset(8, 1, 2);
        BlockPos thick = o.offset(21, 1, 2);
        double uFine = volts(level, fine);
        double uThick = volts(level, thick);
        int lit = 0;
        int dark = 0;
        for (int z = 2; z <= 8; z++) {
            for (int x : new int[] {8, 10}) {
                dark += allumee(level, o.offset(x, 1, z)) ? 0 : 1;
                lit += allumee(level, o.offset(13 + x, 1, z)) ? 1 : 0;
            }
        }
        s.mesure = f("départ %.2f V ; bout du fil fin %.2f V (%d/14 éteintes), %.2f A ; bout du câble de puissance "
                + "%.2f V (%d/14 allumées), %.2f A", volts(level, o.offset(6, 1, 11)), uFine, dark,
                amperes(level, o.offset(0, 1, 10)), uThick, lit, amperes(level, o.offset(13, 1, 10)));
        s.reussi = dark == 14 && lit == 14 && uFine > 6.0 && uFine < 8.5 && uThick > 10.0;
    }

    /** Levier : la rampe s'ajoute, le disjoncteur saute, aucun câble n'est perdu, puis on réarme. */
    private void protection(ServerLevel level, BlockPos o, int tick, Suivi s) {
        BlockPos breaker = o.offset(0, 1, 3);
        BlockPos lever = o.offset(1, 1, 1);
        CircuitBreakerBlockEntity be = (CircuitBreakerBlockEntity) level.getBlockEntity(breaker);
        BlockPos veilleuse = o.offset(-1, 1, 1);
        BlockPos rampe = o.offset(9, 1, -1);
        if (s.etape == 0 && tick >= 120 && allumee(level, veilleuse) && !allumee(level, rampe) && !be.isTripped()) {
            s.mesure = f("veilleuses seules %.2f A", amperes(level, breaker));
            clic(level, lever);
            s.debut = tick;
            s.etape = 1;
        } else if (s.etape == 1 && tick == s.debut + 40) {
            s.mesure += f(", avec la rampe %.2f A", amperes(level, breaker));
            s.etape = allumee(level, rampe) ? 2 : -1;
        } else if (s.etape == 2 && be.isTripped()) {
            s.mesure += f(", disjoncté en %.1f s", (tick - s.debut) / 20.0);
            s.debut = tick;
            s.etape = 3;
        } else if (s.etape == 3 && tick == s.debut + 10) {
            double chaleur = 0;
            int cables = 0;
            for (BlockPos at : BlockPos.betweenClosed(o.offset(0, 1, -1), o.offset(9, 1, 4))) {
                if (level.getBlockEntity(at) instanceof CableBlockEntity cable) {
                    cables++;
                    chaleur = Math.max(chaleur, cable.heatFraction());
                }
            }
            boolean dark = !allumee(level, veilleuse) && !allumee(level, rampe);
            s.mesure += f(", %d/12 câbles intacts, chaleur %.3f", cables, chaleur);
            s.etape = dark && cables == 12 && chaleur < 0.01 ? 4 : -1;
            clic(level, lever); // levier baissé avant de réarmer
        } else if (s.etape == 4 && tick > s.debut + 10 && (tick - s.debut) % 20 == 0) {
            clic(level, breaker); // le même clic que le joueur : refusé tant que le bilame est chaud
            if (level.getBlockState(breaker).getValue(CircuitBreakerBlock.CLOSED)) {
                s.mesure += f(", réarmé après %.0f s", (tick - s.debut) / 20.0);
                s.debut = tick;
                s.etape = 5;
            }
        } else if (s.etape == 5 && tick > s.debut + 20) {
            s.reussi = allumee(level, veilleuse) && !allumee(level, rampe) && !be.isTripped();
        }
    }

    /** Levier : la carte fait battre le contacteur, les lampes clignotent ; levier baissé, tout s'arrête. */
    private void contacteur(ServerLevel level, BlockPos o, int tick, Suivi s) {
        BlockPos contactor = o.offset(0, 1, -1);
        BlockPos lever = o.offset(2, 1, -1);
        BlockPos lamp = o.offset(1, 1, -6);
        boolean closed = level.getBlockState(contactor).getValue(ContactorBlock.CLOSED);
        if (s.etape == 0 && tick >= 160 && !closed && !allumee(level, lamp)) {
            clic(level, lever);
            s.debut = tick;
            s.etape = 1;
        } else if (s.etape == 1) {
            if (closed != s.ferme) {
                s.ferme = closed;
                s.bascules++;
            }
            if (closed && allumee(level, lamp)) {
                s.valeurs.add(1L);
                s.mesure = f("fermé : %.2f A à travers le contacteur", amperes(level, contactor));
            } else if (!closed && !allumee(level, lamp)) {
                s.valeurs.add(0L);
            }
            if (s.bascules == 1 && s.premiere < 0) {
                s.premiere = tick;
            }
            if (s.bascules == 11) {
                double secondes = (tick - s.premiere) / 20.0;
                s.mesure += f(", 10 manœuvres en %.1f s, lampes vues %d états", secondes, s.valeurs.size());
                s.etape = secondes >= 4.0 && secondes <= 6.0 && s.valeurs.size() == 2 ? 2 : -1;
                clic(level, lever);
                s.debut = tick;
            }
        } else if (s.etape == 2 && tick > s.debut + 40) {
            if (closed || allumee(level, lamp)) {
                s.etape = -1;
            } else if (tick > s.debut + 100) {
                s.mesure += ", levier baissé : reste éteint";
                s.reussi = true;
            }
        }
    }

    /** Les lampes s'allument à travers le FE ; le bilan d'énergie donne le rendement des deux conversions. */
    private void pont(ServerLevel level, BlockPos o, int tick, Suivi s) {
        BlockPos in = o.offset(4, 1, 1);
        BlockPos out = o.offset(5, 1, 1);
        int lit = 0;
        for (int x = 7; x <= 11; x++) {
            lit += allumee(level, o.offset(x, 1, 0)) ? 1 : 0;
            lit += allumee(level, o.offset(x, 1, 2)) ? 1 : 0;
        }
        if (s.etape == 0 && lit == 10) {
            s.mesure = f("10 lampes allumées au tick %d du montage", s.age);
            s.debut = tick + 100;
            s.etape = 1;
        } else if (s.etape == 1 && tick == s.debut) {
            s.reserveFe = -(fe(level, in) + fe(level, out));
            s.etape = 2;
        } else if (s.etape == 2) {
            s.entreeJ += Math.abs(volts(level, in) * amperes(level, in)) * 0.05;
            s.sortieJ += Math.abs(volts(level, out) * amperes(level, out)) * 0.05;
            if (tick == s.debut + 600) {
                s.reserveFe += fe(level, in) + fe(level, out);
                // Ce qui reste dans les tampons ressortira au rendement de la seconde conversion.
                double eta = (s.sortieJ + 0.95 * s.reserveFe) / s.entreeJ;
                s.mesure += f(", pris %.1f W à %.2f V, rendu %.1f W à %.2f V, rendement %.1f %%", s.entreeJ / 30.0,
                        volts(level, in), s.sortieJ / 30.0, volts(level, out), 100 * eta);
                s.reussi = lit == 10 && eta > 0.89 && eta < 0.915;
                s.etape = 3;
            }
        }
    }

    /** Le serpent tourne sur le bus 8 dès que le levier est levé ; le bus 32 écrit un mot sur quatre chiffres. */
    private void bus(ServerLevel level, BlockPos o, int tick, Suivi s) {
        BlockPos lever = o.offset(7, 1, -4);
        // Le joueur attend 5 s. Le serveur accéléré prépare la carte en plus de ticks : on attend donc aussi que
        // les bascules soient sorties de l'état inconnu, sans quoi un X tournerait sans fin dans l'anneau.
        if (s.etape == 0 && tick >= 140 && level.getBlockEntity(o.offset(7, 1, -3)) instanceof PcbBlockEntity pcb
                && pcb.busOut(BoardFace.RIGHT).unknown() == 0 && pcb.busOut(BoardFace.RIGHT).low() != 0) {
            clic(level, lever);
            s.debut = tick;
            s.etape = 1;
        } else if (s.etape == 1) {
            if (!(level.getBlockEntity(o.offset(7, 1, 0)) instanceof SevenSegmentBlockEntity snake)) {
                return;
            }
            s.valeurs.add(snake.shown());
            long word = 0;
            for (int x = 0; x < 4; x++) {
                word = word << 8 | ((SevenSegmentBlockEntity) level.getBlockEntity(o.offset(x, 1, 0))).shown();
            }
            s.mesure = f("bus 32 : %08X ; bus 8 : %d valeurs %s", word, s.valeurs.size(),
                    s.valeurs.stream().sorted().map(Long::toHexString).toList());
            if (s.valeurs.size() >= SNAKE_VALUES && s.valeurs.contains(0x3FL) && word == WORD) {
                s.mesure += f(", tour complet %.1f s après le levier", (tick - s.debut) / 20.0);
                s.reussi = s.valeurs.size() == SNAKE_VALUES;
            }
        }
    }

    // ---- Lectures du monde ------------------------------------------------------------------------------

    private static String f(String format, Object... values) {
        return String.format(Locale.ROOT, format, values);
    }

    private static boolean allumee(ServerLevel level, BlockPos at) {
        var state = level.getBlockState(at);
        return state.getBlock() instanceof LampBlock && state.getValue(BlockStateProperties.LIT);
    }

    private static double volts(ServerLevel level, BlockPos at) {
        return ((GridBlockEntity) level.getBlockEntity(at)).voltageV();
    }

    private static double amperes(ServerLevel level, BlockPos at) {
        return Math.abs(((GridBlockEntity) level.getBlockEntity(at)).currentA());
    }

    private static int fe(ServerLevel level, BlockPos at) {
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, at, null).getEnergyStored();
    }

    /** Clic main vide, comme un joueur. */
    private static void clic(ServerLevel level, BlockPos at) {
        var player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        level.getBlockState(at).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }
}
