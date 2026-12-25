package eu.teovidal.siliciumcraft.client.rack;

import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Couleurs du rack, communes à l'écran et au bloc (ARGB). */
public final class RackPalette {

    /** Façade d'aluminium et son encre. */
    public static final int ALUMINIUM = 0xFFC3C7CC;
    public static final int ALUMINIUM_EDGE = 0xFF80868F;
    public static final int INK = 0xFF101418;
    /** Emplacement libre. */
    public static final int HOLE = 0xFF14181E;
    public static final int KNOB = 0xFF2B3038;
    public static final int POINTER = 0xFFF2F4F7;

    private RackPalette() {
    }

    /** @return la couleur d'un cordon ou d'une prise, selon ce qu'ils transportent */
    public static int signal(JackSignal signal) {
        return switch (signal) {
            case AUDIO -> 0xFFE8791E;
            case PITCH -> 0xFF2F7DE1;
            case CONTROL -> 0xFF2FA84F;
            case GATE -> 0xFFD93B3B;
        };
    }

    /** @return la couleur du bandeau d'une sorte de module */
    public static int module(ModuleType type) {
        return switch (type) {
            case OSCILLATOR -> 0xFFB87333;
            case FILTER -> 0xFF2E8C8C;
            case CONTROLLED_AMPLIFIER -> 0xFF7C56B0;
            case ENVELOPE -> 0xFF4F8A3C;
            case CONVERTER -> 0xFF5A6B85;
            case PERCUSSION -> 0xFFA0485C;
        };
    }
}
