package eu.teovidal.siliciumcraft.datagen;

import java.util.List;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Textes de la façade du rack : la clé entière, l'anglais, le français. Les {@code switch} sont sans défaut. */
final class RackTexts {

    private static final String PREFIX = "screen.siliciumcraft.rack.";

    private RackTexts() {
    }

    static void addAll(Consumer<ScreenTexts.Text> add) {
        for (ModuleType type : ModuleType.values()) {
            add.accept(kind(type));
        }
        for (JackSignal signal : JackSignal.values()) {
            add.accept(jack(signal));
        }
        String[] english = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
        String[] french = {"Do", "Do#", "Ré", "Ré#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"};
        for (int degree = 0; degree < english.length; degree++) {
            add.accept(text("note." + degree, english[degree], french[degree]));
        }
        OTHERS.forEach(add);
    }

    /** Abréviations des modulaires : elles tiennent dans une façade étroite. */
    private static ScreenTexts.Text kind(ModuleType type) {
        String key = "kind." + type.id();
        return switch (type) {
            case OSCILLATOR -> text(key, "VCO", "VCO");
            case FILTER -> text(key, "VCF", "VCF");
            case CONTROLLED_AMPLIFIER -> text(key, "VCA", "VCA");
            case ENVELOPE -> text(key, "ADSR", "ADSR");
            case CONVERTER -> text(key, "DAC", "CNA");
        };
    }

    private static ScreenTexts.Text jack(JackSignal signal) {
        return switch (signal) {
            case AUDIO -> text("jack.audio", "audio", "audio");
            case PITCH -> text("jack.pitch", "pitch", "haut.");
            case CONTROL -> text("jack.control", "cv", "cde");
            case GATE -> text("jack.gate", "gate", "porte");
        };
    }

    private static ScreenTexts.Text text(String key, String english, String french) {
        return new ScreenTexts.Text(PREFIX + key, english, french);
    }

    private static final List<ScreenTexts.Text> OTHERS = List.of(
            text("title", "Synth rack", "Rack de synthé"),
            text("power", "%s / %s", "%s / %s"),
            text("empty", "empty", "libre"),
            text("out", "OUT", "SORTIE"),
            text("volume", "Volume", "Volume"),
            text("volume_short", "vol.", "vol."),
            // Octave du do du milieu : C4 en anglais, Do3 en solfège.
            text("note.middle_octave", "4", "3"),
            text("pitch_value", "%s · %s", "%s · %s"),
            text("bubble", "%s: %s", "%s : %s"),
            text("module_label", "%s %s (slot %s)", "%s %s (emplacement %s)"),
            text("input", "%s input", "entrée %s"),
            text("output", "%s output", "sortie %s"),
            text("from", "%s from %s", "%s ← %s"),
            text("speaker_jack", "rack output", "sortie du rack"),
            text("plugged", "patched from %s", "reliée à %s"),
            text("unplugged", "nothing patched", "libre"),
            text("gate_open", "open", "ouverte"),
            text("gate_closed", "closed", "fermée"),
            text("gate_hint", "hold to open the gate", "maintenir pour ouvrir la porte"),
            text("narrate.name", "%s, show its measurements", "%s, voir sa fiche"),
            text("narrate.output", "%s, %s output", "%s, sortie %s"),
            text("narrate.input", "%s, %s input, %s", "%s, entrée %s, %s"),
            text("narrate.speaker", "Rack output, %s", "Sortie du rack, %s"),
            text("narrate.gate", "%s, gate push button, %s", "%s, poussoir de porte, %s"),
            text("narrate.level", "%s, %s knob: %s", "%s, bouton %s : %s"),
            text("narrate.pot", "%s, potentiometer %s: %s", "%s, potentiomètre %s : %s"),
            text("narrate.volume", "Volume: %s", "Volume : %s"),
            text("badge.measuring", "measuring…", "mesure…"),
            text("badge.refused", "refused", "refusé"),
            text("badge.unreadable", "unreadable", "illisible"),
            text("unreadable", "%s: damaged sheet, put the module together again", "%s : fiche abîmée, module à refaire"),
            text("measuring", "Measuring again…", "Remesure en cours…"),
            text("refused_detail", "%s rejected by the bench: %s", "%s refusé par le banc : %s"),
            text("overload", "Rails overloaded: %s asked, %s at most", "Rails en surcharge : %s demandés, %s au plus"),
            text("no_power", "No power", "Pas de courant"),
            text("no_speaker", "No speaker linked", "Aucun haut-parleur relié"),
            text("no_output", "Nothing patched to the output", "Rien n'est branché à la sortie"),
            text("help", "Drag from jack to jack · right click: unplug", "Tirez d'une prise à l'autre · clic droit : retirer"),
            text("name_hint", "Click the name for the full report", "Clic sur le nom : fiche complète"));
}
