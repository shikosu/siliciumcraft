package eu.teovidal.siliciumcraft.sim.challenge.reference;

import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeBench;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeVerdict;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Le circuit de référence de chaque défi. */
public final class References {

    private References() {
    }

    /** @throws IllegalArgumentException si ce n'est pas un défi logique */
    public static LogicDesign logic(Challenge challenge) {
        return switch (challenge.id()) {
            case "full_adder" -> LogicReferences.fullAdder();
            case "comparator" -> LogicReferences.comparator();
            case "seven_segments" -> LogicReferences.sevenSegments();
            case "decade_counter" -> LogicReferences.decadeCounter();
            case "adder" -> LogicReferences.adder();
            case "crc8" -> LogicReferences.crc8();
            case "multiplier" -> LogicReferences.multiplier();
            case "serial_receiver" -> LogicReferences.serialReceiver();
            case "alu" -> LogicReferences.alu();
            default -> throw new IllegalArgumentException("Pas de circuit logique : " + challenge.id());
        };
    }

    /** @throws IllegalArgumentException si ce n'est pas un défi analogique */
    public static SchematicDesign analog(Challenge challenge) {
        return switch (challenge.id()) {
            case "loaded_divider" -> AnalogReferences.loadedDivider();
            case "low_pass" -> AnalogReferences.lowPass();
            case "schmitt_trigger" -> AnalogReferences.schmittTrigger();
            case "voltage_reference" -> AnalogReferences.voltageReference();
            case "amplifier" -> AnalogReferences.amplifier();
            case "oscillator" -> AnalogReferences.oscillator();
            case "band_pass" -> AnalogReferences.bandPass();
            default -> throw new IllegalArgumentException("Pas de schéma : " + challenge.id());
        };
    }

    /** Passe la référence au banc. */
    public static ChallengeVerdict run(Challenge challenge, long seed) {
        return challenge.isLogic() ? ChallengeBench.run(challenge, logic(challenge), seed)
                : ChallengeBench.run(challenge, analog(challenge));
    }
}
