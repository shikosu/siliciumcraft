package eu.teovidal.siliciumcraft.sim.silicon;

import static eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack.Layer.N;
import static eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack.Layer.NONE;
import static eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack.Layer.OXIDE;
import static eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack.Layer.P;
import static eu.teovidal.siliciumcraft.sim.silicon.DiffusionStack.Layer.PHOSPHOR;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class DiffusionStackTest {

    @Test
    void eachKnownStackGivesItsPart() {
        assertEquals(Optional.of("npn"), DiffusionStack.product(N, P, N));
        assertEquals(Optional.of("pnp"), DiffusionStack.product(P, N, P));
        assertEquals(Optional.of("nmos"), DiffusionStack.product(N, OXIDE, N));
        assertEquals(Optional.of("pmos"), DiffusionStack.product(P, OXIDE, P));
        assertEquals(Optional.of("diode"), DiffusionStack.product(P, N, NONE));
        assertEquals(Optional.of("zener"), DiffusionStack.product(P, N, N));
        assertEquals(Optional.of("led"), DiffusionStack.product(P, N, PHOSPHOR));
        assertEquals(Optional.of("jfet_n"), DiffusionStack.product(N, N, P));
        assertEquals(Optional.of("jfet_p"), DiffusionStack.product(P, P, N));
    }

    @Test
    void everyOtherStackGivesNothing() {
        long products = Arrays.stream(DiffusionStack.Layer.values()).flatMap(top ->
                Arrays.stream(DiffusionStack.Layer.values()).flatMap(middle ->
                        Arrays.stream(DiffusionStack.Layer.values()).map(bottom ->
                                DiffusionStack.product(top, middle, bottom))))
                .filter(Optional::isPresent).count();
        assertEquals(9, products);
    }
}
