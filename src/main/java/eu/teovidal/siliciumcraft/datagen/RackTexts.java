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
            case PERCUSSION -> text(key, "DRUM", "PERC");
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
            text("name_hint", "Click the name for the full report", "Clic sur le nom : fiche complète"),
            // Panneau d'entrée : les titres et les noms tiennent dans 28 pixels.
            text("in", "IN", "ENTR."),
            text("keys", "KEYS", "CLAV."),
            text("bus", "BUS", "BUS"),
            text("gate_a", "A", "A"),
            text("gate_b", "B", "B"),
            text("source.keyboard_pitch", "keyboard pitch", "hauteur du clavier"),
            text("source.keyboard_gate", "keyboard gate", "porte du clavier"),
            text("source.gate_a", "gate A", "porte A"),
            text("source.gate_b", "gate B", "porte B"),
            text("bus_range", "%s–%s", "%s–%s"),
            text("no_keyboard",
                    "No keyboard linked (%s). Link a keyboard block to this rack with the audio cable. "
                            + "You can already patch this jack.",
                    "Aucun clavier relié (%s). Reliez un bloc clavier à ce rack avec le câble audio. "
                            + "La prise se branche déjà."),
            text("explain.pitch", "Keyboard pitch, 1 V per octave: %s (gate %s)",
                    "Hauteur du clavier, 1 V par octave : %s (porte %s)"),
            text("explain.key_gate", "Keyboard gate, 5 V while a key is down. Note %s, gate %s",
                    "Porte du clavier, 5 V touche enfoncée. Note %s, porte %s"),
            text("explain.bus_gate", "Output of %s: bus conductor %s, now %s",
                    "Sortie %s : conducteur %s du bus, à %s"),
            text("explain.gate_tap",
                    "%s: bus conductor %s, now %s. Z: nothing drives it. X: unknown or conflict. "
                            + "Z and X count as 0. Wheel, click or arrows to change.",
                    "%s : conducteur %s du bus, à %s. Z : rien ne le pilote. X : indéterminé ou conflit. "
                            + "Z et X valent 0. Molette, clic ou flèches pour changer."),
            text("explain.converter_tap",
                    "Bus conductors %s: %s. Z: nothing drives. X: unknown or conflict. Those bits count as 0. "
                            + "Wheel, click or arrows to change.",
                    "Conducteurs %s du bus : %s. Z : rien ne pilote. X : indéterminé ou conflit. Ces bits valent 0. "
                            + "Molette, clic ou flèches pour changer."),
            text("narrate.converter_tap", "%s, bus conductors %s, reads %s", "%s, conducteurs %s du bus, lit %s"),
            text("narrate.gate_tap", "Selector of %s: bus conductor %s, level %s",
                    "Sélecteur de %s : conducteur %s du bus, niveau %s"),
            // Écran du bloc clavier.
            text("keyboard.title", "Synth keyboard", "Clavier de synthé"),
            text("keyboard.linked", "Linked to a rack", "Relié à un rack"),
            text("keyboard.unlinked",
                    "No rack linked: this keyboard makes no sound. Link it to a synth rack with the audio cable.",
                    "Aucun rack relié : ce clavier reste muet. Reliez-le à un rack de synthé avec le câble audio."),
            text("keyboard.octave", "Octave %s", "Octave %s"),
            text("keyboard.lower", "Octave down", "Octave plus grave"),
            text("keyboard.higher", "Octave up", "Octave plus aiguë"),
            text("keyboard.help", "Mouse or computer keys · ← →: octave · Esc: close",
                    "Souris ou touches · ← → : octave · Échap : fermer"));
}
