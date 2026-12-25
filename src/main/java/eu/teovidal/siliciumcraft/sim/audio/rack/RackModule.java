package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Module posé dans un rack : ce que le banc a mesuré, et le circuit mesuré (voir {@code docs/15-AUDIO.md} §8).
 *
 * @param module mesures, potentiomètres à leur position dessinée
 * @param design schéma, pour remesurer le module quand on tourne un de ses potentiomètres
 */
public record RackModule(AudioModule module, SchematicDesign design) {

    /** Boutons de circuit sur une façade, au plus : les potentiomètres suivants restent à leur position dessinée. */
    public static final int MAX_POTS = 4;

    private static final String POTENTIOMETER = "potentiometer";
    /** « P2 » avant « P10 » : d'abord les repères les plus courts. */
    private static final Comparator<Part> BY_REF =
            Comparator.comparingInt((Part part) -> part.ref().length()).thenComparing(Part::ref);

    /** @return les signaux de ses entrées ; il n'en a qu'une par signal. Le bus d'un convertisseur n'y est pas */
    public List<JackSignal> inputs() {
        return switch (module) {
            case AudioModule.Oscillator oscillator -> oscillator.notes().size() > 1
                    ? List.of(JackSignal.PITCH) : List.of();
            case AudioModule.Filter filter -> filter.command().map(command -> List.of(JackSignal.AUDIO, command))
                    .orElse(List.of(JackSignal.AUDIO));
            case AudioModule.ControlledAmplifier amplifier -> List.of(JackSignal.AUDIO, JackSignal.CONTROL);
            case AudioModule.Envelope envelope -> List.of(JackSignal.GATE);
            case AudioModule.Percussion percussion -> Stream.concat(Stream.of(JackSignal.GATE),
                    percussion.commands().stream()).toList();
            case AudioModule.Converter converter -> List.of();
        };
    }

    /** @return le signal de son unique sortie */
    public JackSignal output() {
        return switch (module) {
            case AudioModule.Oscillator oscillator -> JackSignal.AUDIO;
            case AudioModule.Filter filter -> JackSignal.AUDIO;
            case AudioModule.ControlledAmplifier amplifier -> JackSignal.AUDIO;
            case AudioModule.Envelope envelope -> JackSignal.CONTROL;
            case AudioModule.Percussion percussion -> JackSignal.AUDIO;
            case AudioModule.Converter converter -> converter.output();
        };
    }

    /** @return les potentiomètres du circuit qui ont un bouton en façade, dans l'ordre de leurs repères */
    public List<Part> pots() {
        return design.parts().stream().filter(part -> part.kind().equals(POTENTIOMETER)).sorted(BY_REF)
                .limit(MAX_POTS).toList();
    }

    /** @return la position dessinée d'un bouton de circuit, de 0 à 1 */
    public double drawnPosition(int pot) {
        return pots().get(pot).value(ComponentCatalog.POSITION);
    }

    /**
     * @param positions une position de 0 à 1 par bouton de {@link #pots}
     * @return le circuit, ses potentiomètres tournés : à redonner au banc
     */
    public SchematicDesign turned(List<Double> positions) {
        List<Part> pots = pots();
        if (positions.size() != pots.size()) {
            throw new IllegalArgumentException(positions.size() + " positions pour " + pots.size() + " boutons");
        }
        return design.withParts(design.parts().stream().map(part -> {
            int pot = pots.indexOf(part);
            return pot < 0 ? part : part.withValue(ComponentCatalog.POSITION, positions.get(pot));
        }).toList());
    }
}
