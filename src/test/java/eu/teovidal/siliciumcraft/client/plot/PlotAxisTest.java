package eu.teovidal.siliciumcraft.client.plot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlotAxisTest {

    @Test
    @DisplayName("Axe linéaire : places et graduations en 1-2-5")
    void linear() {
        PlotAxis axis = PlotAxis.linear(-3.0, 3.0);
        assertEquals(0.5, axis.fraction(0.0), 1.0e-12);
        assertEquals(1.5, axis.value(0.75), 1.0e-12);
        assertEquals(List.of(-2.0, 0.0, 2.0), axis.ticks(4));
    }

    @Test
    @DisplayName("Axe logarithmique : une décade prend toujours la même place")
    void logarithmic() {
        PlotAxis axis = PlotAxis.logarithmic(10.0, 1.0e5);
        assertEquals(0.25, axis.fraction(100.0), 1.0e-12);
        assertEquals(1.0e3, axis.value(0.5), 1.0e-9);
        assertEquals(List.of(10.0, 100.0, 1.0e3, 1.0e4, 1.0e5), axis.ticks(5));
        assertThrows(IllegalArgumentException.class, () -> PlotAxis.logarithmic(0.0, 1.0));
    }

    @Test
    @DisplayName("Axe logarithmique étroit : toujours au moins deux graduations")
    void narrowLogarithmic() {
        assertEquals(List.of(300.0, 350.0, 400.0, 450.0), PlotAxis.logarithmic(300.0, 450.0).ticks(4));
        // 1,1 : le plus petit rapport qu'accepte le diagramme de Bode.
        for (double min = 1.0; min < 10.0; min += 0.1) {
            PlotAxis axis = PlotAxis.logarithmic(min, min * 1.1);
            assertTrue(axis.ticks(3).size() >= 2, axis + " : " + axis.ticks(3));
        }
    }

    @Test
    @DisplayName("Axe à intervalles imposés : le gain et la phase d'un passe-bas partagent le graticule")
    void stepped() {
        double[] decibels = {5, 10, 20, 40, 80};
        double[] degrees = {15, 30, 45, 90, 180, 360};
        assertEquals(PlotAxis.linear(-80.0, 0.0), PlotAxis.stepped(-76.0, 0.0, 2, decibels));
        assertEquals(PlotAxis.linear(-80.0, 0.0), PlotAxis.stepped(-76.0, 0.0, 4, decibels));
        // −90,3° et +0,2° : à 2 % d'un pas près, l'axe reste de −90 à 0.
        assertEquals(PlotAxis.linear(-90.0, 0.0), PlotAxis.stepped(-90.3, 0.2, 2, degrees));
        assertEquals(List.of(-90.0, -45.0, 0.0), PlotAxis.linear(-90.0, 0.0).divisions(2));
        // Une phase dépliée qui fait plusieurs tours : le plus grand pas est doublé.
        PlotAxis turns = PlotAxis.stepped(-2000.0, 180.0, 2, degrees);
        assertTrue(turns.min() <= -2000.0 && turns.max() >= 180.0, turns.toString());
        // Une valeur constante a quand même une étendue.
        assertEquals(PlotAxis.linear(0.0, 10.0), PlotAxis.stepped(0.0, 0.0, 2, decibels));
    }

    @Test
    @DisplayName("Axe autour de valeurs : bornes rondes, et pas de zoom sur les arrondis de calcul")
    void around() {
        assertEquals(PlotAxis.linear(-10.0, 15.0), PlotAxis.around(-8.2, 11.4, 1.0e-3, 4));
        assertEquals(PlotAxis.linear(0.0, 5.0), PlotAxis.around(0.0, 5.0, 1.0e-3, 5));
        PlotAxis flat = PlotAxis.around(5.0, 5.0 + 1.0e-12, 1.0e-3, 4);
        assertEquals(5.0, (flat.min() + flat.max()) / 2, 2.0e-3);
        assertTrue(flat.max() - flat.min() >= 5.0e-3 * 0.999, flat.toString());
        PlotAxis zero = PlotAxis.around(0.0, 0.0, 1.0e-3, 4);
        assertTrue(zero.min() < 0.0 && zero.max() > 0.0);
    }

    @Test
    @DisplayName("Point le plus proche : un point manquant n'est jamais choisi")
    void nearest() {
        Plot plot = new Plot(0, 0, 101, 101, PlotAxis.linear(0, 10), PlotAxis.linear(0, 10));
        double[] xs = {0, 5, 5.1, 10};
        double[] ys = {0, 5, Double.NaN, 10};
        assertEquals(new Plot.Nearest(1, 1.0), plot.nearest(xs, ys, 51, 50));
        assertEquals(-1, plot.nearest(new double[] {1}, new double[] {Double.NaN}, 0, 0).index());
    }

    @Test
    @DisplayName("Une courbe qui sort par le bas s'arrête au bord : elle ne le longe pas")
    void croppedBelow() {
        double[] gain = {0.0, -60.0, -130.0, -140.0, -400.0, -130.0, -10.0};
        // Le premier point sous le bord reste : le trait descend jusqu'à lui.
        assertArrayEquals(new double[] {0.0, -60.0, -130.0, Double.NaN, Double.NaN, -130.0, -10.0},
                Plot.croppedBelow(gain, -120.0));
        assertArrayEquals(new double[] {-1.0}, Plot.croppedBelow(new double[] {-1.0}, -120.0));
    }
}
