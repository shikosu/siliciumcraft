package eu.teovidal.siliciumcraft.client.canvas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Conversion écran ↔ grille et saisie des valeurs, sans Minecraft. */
class ViewportTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    @DisplayName("Écran → grille → écran retombe sur le même pixel")
    void conversionIsReversible() {
        Viewport view = new Viewport();
        view.pan(123, -45);
        assertEquals(400, view.screenX(view.gridX(400)), EPSILON);
        assertEquals(300, view.screenY(view.gridY(300)), EPSILON);
    }

    @Test
    @DisplayName("Le zoom garde le point sous la souris et reste entre 6 et 48 pixels par pas")
    void zoomKeepsThePointUnderTheMouse() {
        Viewport view = new Viewport();
        view.pan(100, 100);
        double gridX = view.gridX(260);
        view.zoom(1, 260, 180);
        assertEquals(24, view.step());
        assertEquals(gridX, view.gridX(260), 1.0 / view.step());
        for (int i = 0; i < 10; i++) {
            view.zoom(1, 0, 0);
        }
        assertEquals(48, view.step());
        for (int i = 0; i < 10; i++) {
            view.zoom(-1, 0, 0);
        }
        assertEquals(6, view.step());
    }

    @Test
    @DisplayName("Le cadrage centre le dessin et le fait tenir")
    void fitCentresTheDrawing() {
        Viewport view = new Viewport();
        view.fit(0, 0, 40, 10, 0, 0, 600, 400, 48);
        assertEquals(12, view.step());
        assertEquals(300, view.screenX(20), 1);
        assertEquals(200, view.screenY(5), 1);
    }

    @Test
    @DisplayName("Valeurs avec préfixe SI, virgule ou point")
    void parsesPrefixedValues() {
        assertEquals(4700.0, SiValue.parse("4.7k", "Ω").orElseThrow(), EPSILON);
        assertEquals(4700.0, SiValue.parse("4,7 kΩ", "Ω").orElseThrow(), EPSILON);
        assertEquals(1.0e-8, SiValue.parse("10n", "F").orElseThrow());
        assertEquals(1.0e-6, SiValue.parse("1u", "F").orElseThrow());
        assertEquals(1.0e-6, SiValue.parse("1 µF", "F").orElseThrow());
        assertEquals(0.002, SiValue.parse("2m", "s").orElseThrow());
        assertEquals(2.0e6, SiValue.parse("2M", "Hz").orElseThrow());
        assertEquals(2.0e6, SiValue.parse("2meg", "Hz").orElseThrow());
        assertEquals(50.0, SiValue.parse("50 Hz", "Hz").orElseThrow());
        assertEquals(-3.3, SiValue.parse("-3,3V", "V").orElseThrow());
        assertTrue(SiValue.parse("abc", "V").isEmpty());
        assertTrue(SiValue.parse("", "V").isEmpty());
        assertTrue(SiValue.parse("4k7", "Ω").isEmpty());
    }

    @Test
    @DisplayName("L'affichage choisit le préfixe et se relit à l'identique")
    void formatsAndReadsBack() {
        assertEquals("4.7k", SiValue.format(4700));
        assertEquals("1k", SiValue.format(1000));
        assertEquals("10n", SiValue.format(1.0e-8));
        assertEquals("500µ", SiValue.format(5.0e-4));
        assertEquals("-12", SiValue.format(-12));
        assertEquals("0", SiValue.format(0));
        for (double value : new double[] {1.0e-12, 2.2e-9, 0.47, 33, 1.5e6, 1.0e9}) {
            assertEquals(value, SiValue.parse(SiValue.format(value), "").orElseThrow(), value * 1e-9);
        }
    }
}
