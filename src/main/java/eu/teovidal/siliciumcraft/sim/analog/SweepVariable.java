package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;

/**
 * Grandeur qu'un {@link DcSweep} fait varier. Une grandeur peut toucher plusieurs composants : la position d'un
 * potentiomètre change ses deux résistances.
 */
@FunctionalInterface
public interface SweepVariable {

    /**
     * Donne une valeur à la grandeur, en remplaçant des composants de la liste.
     *
     * @param components composants du circuit, à leur place de départ. Seules les sources et les résistances peuvent
     *                   être remplacées
     */
    void set(List<Component> components, double value);

    /** @return la valeur d'une {@link VoltageSource}, en volts, ou d'une {@link CurrentSource}, en ampères */
    static SweepVariable source(int index) {
        return (components, value) -> components.set(index, switch (components.get(index)) {
            case VoltageSource source -> new VoltageSource(source.plus(), source.minus(), value);
            case CurrentSource source -> new CurrentSource(source.from(), source.to(), value);
            default -> throw new IllegalArgumentException("Pas de source à l'indice " + index);
        });
    }

    /** @return la valeur d'une {@link Resistor}, en ohms */
    static SweepVariable resistance(int index) {
        return (components, value) -> {
            if (!(components.get(index) instanceof Resistor resistor)) {
                throw new IllegalArgumentException("Pas de résistance à l'indice " + index);
            }
            components.set(index, new Resistor(resistor.a(), resistor.b(), value));
        };
    }
}
