package eu.teovidal.siliciumcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.client.GameFont;
import eu.teovidal.siliciumcraft.client.screen.ToolbarLayout.Place;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;

/** La barre de simulation de l'éditeur logique, de l'écran le plus étroit que garantit le jeu aux plus larges. */
class SimBarLayoutTest {

    /** Écran de 320 pixels, moins la palette (94) et les propriétés (112). */
    private static final int NARROWEST_SHEET = 114;
    private static final int WIDE_SHEET = 440;
    /** Blanc que le jeu laisse de chaque côté du texte d'un bouton ; au-delà, le texte défile. */
    private static final int BUTTON_PADDING = 2;

    @Test
    @DisplayName("Rien ne se recouvre et rien ne sort de la feuille")
    void nothingOverlaps() {
        for (int width = NARROWEST_SHEET; width <= WIDE_SHEET; width++) {
            SimBarLayout bar = SimBarLayout.of(width);
            inOrder(width, List.of(bar.play(), bar.step(), bar.slower(), bar.speed(), bar.faster(), bar.clock()));
            inOrder(width, List.of(bar.path(), bar.limit()));
        }
    }

    private static void inOrder(int width, List<Place> places) {
        int free = 1;
        for (Place place : places) {
            assertTrue(place.left() >= free, width + " px : " + places);
            free = place.right();
        }
        assertTrue(free <= width, width + " px : " + places);
    }

    @Test
    @DisplayName("Assez large, la barre garde ses places d'origine")
    void wideLayoutIsUnchanged() {
        SimBarLayout bar = SimBarLayout.of(427 - 206);
        assertFalse(bar.compact());
        assertEquals(new Place(45, 12), bar.slower());
        assertEquals(new Place(115, 12), bar.faster());
        assertEquals(new Place(3, 70), bar.path());
        assertEquals(78, bar.limit().left());
        assertTrue(SimBarLayout.of(NARROWEST_SHEET).compact());
    }

    @Test
    @DisplayName("Chaque texte tient à sa place, dans les deux langues")
    void textsFit() {
        for (Locale language : GameFont.LANGUAGES) {
            for (int width = NARROWEST_SHEET; width <= WIDE_SHEET; width++) {
                SimBarLayout bar = SimBarLayout.of(width);
                fits("▶|", bar.step().width() - 2 * BUTTON_PADDING);
                for (double speed = 1.0e-9; speed < 2.0; speed *= 10) {
                    fits(text(language, "speed", EngineeringFormat.format(speed, "s", language)), bar.speed().width());
                }
                int limit = bar.compact() ? bar.path().width() - 2 * BUTTON_PADDING : bar.limit().width();
                fits(text(language, "fmax", EngineeringFormat.format(888.8e6, "Hz", language)), limit);
                fits(text(language, "no_fmax"), limit);
                fits(text(language, "loop_short"), limit);
                if (!bar.compact()) {
                    fits(text(language, "path"), bar.path().width() - 2 * BUTTON_PADDING);
                }
            }
        }
    }

    private static String text(Locale language, String key, Object... arguments) {
        return GameFont.translate(language, "screen.siliciumcraft.logic." + key, arguments);
    }

    private static void fits(String text, int room) {
        assertTrue(GameFont.width(text) <= room, text + " : " + GameFont.width(text) + " px pour " + room);
    }
}
