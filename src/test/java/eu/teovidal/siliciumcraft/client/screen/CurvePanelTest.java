package eu.teovidal.siliciumcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.client.GameFont;
import eu.teovidal.siliciumcraft.client.screen.CurvePanel.Piece;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult;
import net.minecraft.network.chat.Component;

/** Bode et courbes sur le plus petit écran que garantit le jeu, 320 × 240, dans les deux langues. */
class CurvePanelTest {

    /** Écran de 320 pixels, moins la palette (46) et les propriétés (112). */
    private static final int PANEL_WIDTH = 162;
    /** 36 % de 240 pixels. */
    private static final int PANEL_HEIGHT = 86;
    /** Largeur du bandeau de lecture et des messages. */
    private static final int TEXT_WIDTH = PANEL_WIDTH - 8;
    private static final int BUTTON_PADDING = 4;
    private static final int LINE_HEIGHT = 9;
    private static final String PREFIX = "screen.siliciumcraft.curve.";

    private static String text(Locale language, String key, Object... arguments) {
        return GameFont.translate(language, PREFIX + key, arguments);
    }

    private static void fits(String text, int width) {
        assertTrue(GameFont.width(text) <= width, "« " + text + " » : " + GameFont.width(text) + " px pour " + width);
    }

    @Test
    @DisplayName("Chaque libellé tient dans son bouton")
    void buttonLabels() {
        for (Locale language : GameFont.LANGUAGES) {
            for (String name : List.of("V12", "VCC", "J2", "IN")) {
                fits(text(language, "input", name), BodePanel.INPUT_WIDTH - BUTTON_PADDING);
            }
            fits(text(language, "loop", "A12"), BodePanel.INPUT_WIDTH - BUTTON_PADDING);
            fits(text(language, "output", "CH4"), BodePanel.PROBE_WIDTH - BUTTON_PADDING);
            for (SweepPanel.Tab tab : SweepPanel.Tab.values()) {
                fits(text(language, "tab." + tab.name().toLowerCase(Locale.ROOT)),
                        SweepPanel.TAB_WIDTH - BUTTON_PADDING);
            }
            fits(text(language, "no_family"), SweepPanel.NAME_WIDTH - BUTTON_PADDING);
            fits("RV12", SweepPanel.NAME_WIDTH - BUTTON_PADDING);
            fits("×8", SweepPanel.COUNT_WIDTH - BUTTON_PADDING);
            fits(text(language, "axis_y", "I(RV12)"), SweepPanel.Y_WIDTH - BUTTON_PADDING);
            fits(text(language, "axis_x", "RV12"), SweepPanel.X_WIDTH - BUTTON_PADDING);
            fits("⇄", SweepPanel.TRIP_WIDTH - BUTTON_PADDING);
        }
        fits("Ω", SweepPanel.UNIT_WIDTH - 3);
        fits("→", CurvePanel.ARROW_WIDTH - 1);
    }

    @Test
    @DisplayName("Chaque ligne de réglages tient dans le panneau")
    void rowsFit() {
        int room = PANEL_WIDTH - 4;
        assertTrue(BodePanel.INPUT_WIDTH + 1 + BodePanel.PROBE_WIDTH + BodePanel.HELP_WIDTH + CurvePanel.RIGHT_BUTTONS
                <= room + 2);
        assertTrue(2 * BodePanel.FIELD_WIDTH + CurvePanel.ARROW_WIDTH + 3 + GameFont.width("Hz") <= room);
        assertTrue(3 * (SweepPanel.TAB_WIDTH + 1) + CurvePanel.RIGHT_BUTTONS <= room + 2);
        assertTrue(SweepPanel.NAME_WIDTH + 1 + 2 * SweepPanel.FIELD_WIDTH + CurvePanel.ARROW_WIDTH
                + SweepPanel.UNIT_WIDTH <= room);
        assertTrue(SweepPanel.NAME_WIDTH + 1 + 2 * SweepPanel.FAMILY_FIELD_WIDTH + CurvePanel.ARROW_WIDTH
                + SweepPanel.UNIT_WIDTH + SweepPanel.COUNT_WIDTH <= room);
        assertTrue(SweepPanel.Y_WIDTH + SweepPanel.X_WIDTH + SweepPanel.TRIP_WIDTH + 2 <= room);
        for (Locale language : GameFont.LANGUAGES) {
            int tabs = 0;
            for (String name : List.of("scope", "bode", "sweep")) {
                tabs += GameFont.width(text(language, "instrument." + name)) + 9;
            }
            assertTrue(tabs <= room, language + " : " + tabs);
        }
    }

    @Test
    @DisplayName("Chaque message tient à la place de la courbe")
    void messagesFit() {
        int lines = (PANEL_HEIGHT - ScopePanel.HEADER - 4) / LINE_HEIGHT;
        for (Locale language : GameFont.LANGUAGES) {
            Stream<String> missing = Stream.of(CurveRequest.Missing.values())
                    .map(each -> text(language, "missing." + each.name().toLowerCase(Locale.ROOT)));
            Stream<String> refused = Stream.of(CurveResult.Reason.values())
                    .filter(each -> each != CurveResult.Reason.DEFECT)
                    .map(each -> text(language, "refused." + each.name().toLowerCase(Locale.ROOT)));
            Stream<String> defects = Stream.of("floating_node", "source_loop", "not_converged", "numerical")
                    .map(code -> text(language, "refused.defect",
                            GameFont.translate(language, "erc.siliciumcraft." + code) + " (RV12)"));
            Stream<String> others = Stream.of(text(language, "refused.oscillates_at", "8,88 MHz"),
                    text(language, "abandoned"), text(language, "drawing_error"), text(language, "computing", 100));
            Stream.of(missing, refused, defects, others).flatMap(each -> each).forEach(message -> {
                int needed = GameFont.lines(message, TEXT_WIDTH);
                assertTrue(needed <= lines, needed + " lignes pour " + lines + " : " + message);
            });
            fits(text(language, "bad_range", "-1,00 kV", "1,00 kV"), 320 - 8);
        }
    }

    private static int readingWidth(String... pieces) {
        return Stream.of(pieces).mapToInt(GameFont::width).sum() + CurvePanel.PIECE_GAP * (pieces.length - 1);
    }

    @Test
    @DisplayName("Une seule ligne suffit au curseur et aux mesures principales")
    void readingsFit() {
        for (Locale language : GameFont.LANGUAGES) {
            assertTrue(readingWidth("888 MHz", "-108,8 dBΩ", "-1080°") <= TEXT_WIDTH);
            assertTrue(readingWidth(text(language, "cutoff", "888 kHz"), text(language, "maximum", "-88,8 dB"))
                    <= TEXT_WIDTH);
            assertTrue(readingWidth(text(language, "margin", "88°"), text(language, "maximum", "108,8 dB"))
                    <= TEXT_WIDTH);
            assertTrue(readingWidth("888 MHz", text(language, "no_output")) <= TEXT_WIDTH);
            assertTrue(readingWidth(text(language, "no_plateau"), "…") <= TEXT_WIDTH);
            assertTrue(readingWidth("RV12 0,88", "I(RV12) -888 mA") <= TEXT_WIDTH);
            assertTrue(readingWidth(text(language, "extremes", "I(V12)", "-888 mA", "888 mA")) <= TEXT_WIDTH);
            assertTrue(readingWidth(text(language, "computing", 100)) <= TEXT_WIDTH);
        }
    }

    @Test
    @DisplayName("Bandeau : aucun morceau coupé, des points de suspension s'il en manque")
    void packing() {
        List<Piece> pieces = Stream.of("aaaa", "bbbb", "cccc", "dddd").map(each -> new Piece(Component.literal(each), 0))
                .toList();
        // Dix pixels par lettre ; « … » en fait dix aussi.
        assertEquals(List.of("aaaa bbbb cccc dddd"), packed(pieces, 200, 1));
        assertEquals(List.of("aaaa bbbb …"), packed(pieces, 110, 1));
        assertEquals(List.of("aaaa bbbb", "cccc dddd"), packed(pieces, 90, 2));
        assertEquals(List.of("aaaa", "bbbb …"), packed(pieces, 60, 2));
        assertEquals(List.of(""), packed(List.of(), 90, 1));
        // Un morceau trop large pour la ligne est montré quand même : mieux qu'un bandeau vide.
        assertEquals(List.of("aaaa …"), packed(pieces, 30, 1));
    }

    private static List<String> packed(List<Piece> pieces, int width, int lines) {
        return CurvePanel.pack(pieces, width, lines, piece -> 10 * piece.text().getString().length()).stream()
                .map(line -> String.join(" ", line.stream().map(piece -> piece.text().getString()).toList())).toList();
    }

    @Test
    @DisplayName("Chaque clé écrite dans les panneaux est traduite")
    void everyKeyIsTranslated() throws IOException {
        Pattern call = Pattern.compile("text\\((?:[a-zA-Z.()]+ \\? )?\"([a-z_.]+)\"(?: : \"([a-z_.]+)\")?");
        Set<String> known = JsonParser.parseString(Files.readString(
                Path.of("src/generated/resources/assets/siliciumcraft/lang/fr_fr.json"))).getAsJsonObject().keySet();
        Set<String> missing = new TreeSet<>();
        int found = 0;
        for (String file : List.of("CurvePanel", "BodePanel", "SweepPanel")) {
            Matcher matcher = call.matcher(Files.readString(
                    Path.of("src/main/java/eu/teovidal/siliciumcraft/client/screen", file + ".java")));
            while (matcher.find()) {
                for (int group = 1; group <= 2; group++) {
                    String key = matcher.group(group);
                    if (key != null) {
                        found++;
                        if (key.endsWith(".") ? known.stream().noneMatch(each -> each.startsWith(PREFIX + key))
                                : !known.contains(PREFIX + key)) {
                            missing.add(key);
                        }
                    }
                }
            }
        }
        assertTrue(found > 40, found + " clés seulement : le motif ne correspond plus au code");
        assertEquals(Set.of(), missing);
    }
}
