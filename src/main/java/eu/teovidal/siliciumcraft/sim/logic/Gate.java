package eu.teovidal.siliciumcraft.sim.logic;

import java.util.List;
import java.util.Objects;

/**
 * Porte placée dans un circuit : une fiche d'invention (type et caractéristiques)
 * reliée à des fils.
 *
 * @param name   nom de l'instance, unique dans son circuit (par ex. {@code nand1})
 * @param type   fonction de la porte
 * @param specs  caractéristiques mesurées de <b>cette</b> porte
 * @param output fil piloté par la sortie
 * @param inputs fils d'entrée, dans l'ordre fixé par {@link GateType}
 */
public record Gate(String name, GateType type, GateSpecs specs, Wire output, List<Wire> inputs) {

    public Gate {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(specs, "specs");
        Objects.requireNonNull(output, "output");
        inputs = List.copyOf(inputs); // copie immuable
        if (inputs.size() < type.minInputs() || inputs.size() > type.maxInputs()) {
            throw new IllegalArgumentException("La porte « " + name + " » (" + type + ") a "
                    + inputs.size() + " entrée(s), il en faut de " + type.minInputs()
                    + " à " + type.maxInputs());
        }
        // Sans retard, une boucle pourrait tourner sans que le temps simulé avance.
        if (!isValidDelay(type, specs)) {
            throw new IllegalArgumentException("La porte « " + name + " » (" + type
                    + ") doit avoir un retard d'au moins 1 ps");
        }
    }

    /** Écriture courte : {@code new Gate("n1", GateType.NAND, specs, y, a, b)}. */
    public Gate(String name, GateType type, GateSpecs specs, Wire output, Wire... inputs) {
        this(name, type, specs, output, List.of(inputs));
    }

    /**
     * Retard entre l'entrée qui déclenche le changement et la sortie.
     *
     * @return t_clk→q pour un verrou D ou une bascule D, t_pd pour les autres, en picosecondes
     */
    public long delayPs() {
        return delayPs(type, specs);
    }

    /** @return {@code true} si une porte de ce type peut avoir ces caractéristiques */
    public static boolean isValidDelay(GateType type, GateSpecs specs) {
        return delayPs(type, specs) >= 1;
    }

    private static long delayPs(GateType type, GateSpecs specs) {
        return switch (type) {
            case D_LATCH, D_FLIP_FLOP -> specs.clockToOutputPs();
            case BUFFER, NOT, NAND, NOR, AND, OR, XOR, XNOR, TRI_STATE, SR_LATCH ->
                    specs.propagationDelayPs();
        };
    }
}
