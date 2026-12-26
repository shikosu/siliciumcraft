package eu.teovidal.siliciumcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.client.GameFont;
import eu.teovidal.siliciumcraft.client.screen.ToolbarLayout.Place;
import eu.teovidal.siliciumcraft.client.screen.ToolbarLayout.Slot;

/** La barre du haut des deux éditeurs, de l'écran le plus étroit que garantit le jeu aux plus larges. */
class ToolbarLayoutTest {

    private static final int NARROWEST = 320;
    private static final int WIDE = 640;
    /** Blanc que le jeu laisse de chaque côté du texte d'un bouton ; au-delà, le texte défile. */
    private static final int BUTTON_PADDING = 2;
    /** De même pour l'invite d'un champ de saisie, que le jeu ne coupe pas. */
    private static final int FIELD_PADDING = 4;
    /** Un nom d'une dizaine de lettres doit rester lisible. */
    private static final int MIN_NAME_WIDTH = 60;

    private static List<ToolbarLayout> layouts(int width) {
        return List.of(ToolbarLayout.electronic(width), ToolbarLayout.logic(width));
    }

    @Test
    @DisplayName("Rien ne se recouvre et rien ne sort de l'écran, à partir de 320 pixels")
    void nothingOverlaps() {
        for (int width = NARROWEST; width <= WIDE; width++) {
            for (ToolbarLayout layout : layouts(width)) {
                int free = 1;
                for (Map.Entry<Slot, Place> entry : layout.places().entrySet()) {
                    Place place = entry.getValue();
                    assertTrue(place.left() >= free, entry.getKey() + " à " + width + " px : " + layout.places());
                    free = place.right() + 1;
                }
                assertTrue(free <= width, width + " px : " + layout.places());
                assertTrue(layout.at(Slot.NAME).width() >= MIN_NAME_WIDTH, width + " px");
            }
        }
    }

    @Test
    @DisplayName("Assez large, la barre garde ses places d'origine")
    void wideLayoutIsUnchanged() {
        ToolbarLayout electronic = ToolbarLayout.electronic(427);
        assertFalse(electronic.isCompact());
        assertEquals(new Place(4, 84), electronic.at(Slot.NAME));
        assertEquals(new Place(92, 36), electronic.at(Slot.FAMILY));
        assertEquals(new Place(132, 30), electronic.at(Slot.SELECT));
        assertEquals(new Place(194, 38), electronic.at(Slot.PROBE));
        assertEquals(new Place(236, 16), electronic.at(Slot.UNDO));
        assertEquals(new Place(274, 48), electronic.at(Slot.PINOUT));
        assertEquals(new Place(427 - 76, 72), electronic.at(Slot.SAVE));
        ToolbarLayout logic = ToolbarLayout.logic(427);
        assertEquals(new Place(154, 16), logic.at(Slot.UNDO));
        assertEquals(new Place(192, 16), logic.at(Slot.UP));
        assertEquals(new Place(212, 48), logic.at(Slot.PINOUT));
        assertTrue(ToolbarLayout.electronic(NARROWEST).isCompact());
        assertFalse(logic.isCompact());
    }

    @Test
    @DisplayName("Chaque libellé tient dans son bouton, dans les deux langues")
    void labelsFit() {
        for (Locale language : GameFont.LANGUAGES) {
            for (int width : new int[] {NARROWEST, 427}) {
                for (ToolbarLayout layout : layouts(width)) {
                    String suffix = layout.isCompact() ? "_short" : "";
                    fits(language, layout, Slot.NAME, "editor.name" + suffix);
                    fits(language, layout, Slot.SAVE, "editor.save" + suffix);
                    fits(language, layout, Slot.PINOUT, "pinout.button" + suffix);
                    fits(language, layout, Slot.SELECT, "editor.select");
                    fits(language, layout, Slot.WIRE, "editor.wire");
                }
            }
            ToolbarLayout electronic = ToolbarLayout.electronic(NARROWEST);
            fits(language, electronic, Slot.PROBE, "editor.probe");
            for (String technology : List.of("relay", "tube", "audio")) {
                fits(language, electronic, Slot.FAMILY, "editor.technology." + technology);
            }
        }
    }

    private static void fits(Locale language, ToolbarLayout layout, Slot slot, String key) {
        String label = GameFont.translate(language, "screen.siliciumcraft." + key);
        int room = layout.at(slot).width() - 2 * (slot == Slot.NAME ? FIELD_PADDING : BUTTON_PADDING);
        assertTrue(GameFont.width(label) <= room, label + " : " + GameFont.width(label) + " px pour " + room);
    }
}
