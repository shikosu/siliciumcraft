package eu.teovidal.siliciumcraft.client.plot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
