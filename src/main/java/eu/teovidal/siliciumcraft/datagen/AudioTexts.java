package eu.teovidal.siliciumcraft.datagen;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.block.AudioKeyboardBlock;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.item.AudioSummary;
import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Textes du banc audio : la clé entière, l'anglais, le français. Les {@code switch} sont sans défaut. */
final class AudioTexts {

    private AudioTexts() {
    }

    static void addAll(Consumer<ScreenTexts.Text> add) {
        for (AudioReport.Reason reason : AudioReport.Reason.values()) {
            add.accept(reason(reason));
        }
        for (ModuleType type : ModuleType.values()) {
            add.accept(module(type));
        }
        for (Filter.Kind kind : Filter.Kind.values()) {
            add.accept(kind(kind));
        }
        for (ControlledAmplifier.Law law : ControlledAmplifier.Law.values()) {
            add.accept(law(law));
        }
        for (JackSignal signal : JackSignal.values()) {
            add.accept(signal(signal));
        }
        OTHERS.forEach(add);
    }

    private static ScreenTexts.Text reason(AudioReport.Reason reason) {
        String key = "audio_bench.siliciumcraft." + reason.name().toLowerCase(Locale.ROOT);
        return switch (reason) {
            case NOT_AUDIO -> new ScreenTexts.Text(key,
                    "Choose the \"Audio\" technology in the schematic editor",
                    "Choisissez la technologie « Audio » dans l'éditeur électronique");
            case NO_GROUND -> new ScreenTexts.Text(key, "Add a ground symbol and wire it to the circuit",
                    "Ajoutez un symbole de masse et reliez-le au circuit");
            case SHORT_CIRCUIT -> new ScreenTexts.Text(key,
                    "Short circuit: separate VCC, VEE and ground, and check that no source is shorted",
                    "Court-circuit : séparez VCC, VEE et la masse, et vérifiez qu'aucune source n'est court-circuitée");
            case TOO_LARGE -> new ScreenTexts.Text(key, "The circuit is too large for one board (%1$s): simplify it",
                    "Le circuit est trop grand pour une carte (%1$s) : simplifiez-le");
            case TUBE -> new ScreenTexts.Text(key, "%1$s: an audio board cannot heat a tube. Remove it",
                    "%1$s : une carte audio ne chauffe pas les tubes. Retirez ce composant");
            case SENSOR -> new ScreenTexts.Text(key, "%1$s: a rack module cannot measure anything. Remove the sensor",
                    "%1$s : un module de rack ne mesure rien. Retirez le capteur");
            case NO_OUTPUT -> new ScreenTexts.Text(key, "No output jack: add one and choose its signal",
                    "Aucun jack de sortie : ajoutez-en un et choisissez son signal");
            case SEVERAL_OUTPUTS -> new ScreenTexts.Text(key,
                    "A module has only one output: keep one of the jacks %1$s",
                    "Un module n'a qu'une sortie : ne gardez qu'un des jacks %1$s");
            case DUPLICATE_INPUT -> new ScreenTexts.Text(key,
                    "Two inputs for the same signal (%1$s): change or remove one of the jacks %2$s",
                    "Deux entrées pour le même signal (%1$s) : changez ou retirez un des jacks %2$s");
            case BUS_WIDTH -> new ScreenTexts.Text(key,
                    "A converter needs 8 or 16 logic inputs, this schematic has %1$s",
                    "Un convertisseur demande 8 ou 16 entrées logiques, ce schéma en a %1$s");
            case UNKNOWN_JACKS -> new ScreenTexts.Text(key,
                    "No module has these jacks (inputs: %1$s; output: %2$s). Change the signal of a jack",
                    "Aucun module n'a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d'un jack");
            case FLOATING_PART -> new ScreenTexts.Text(key,
                    "Part of the circuit is not connected to anything: look for a floating pin",
                    "Une partie du circuit n'est reliée à rien : cherchez une broche en l'air");
            case BAD_SCALE -> new ScreenTexts.Text(key,
                    "The values are too far apart to be computed: avoid tiny resistors next to huge ones",
                    "Les valeurs sont trop éloignées pour être calculées : évitez de très petites résistances à côté"
                            + " de très grandes");
            case NOT_CONVERGED -> new ScreenTexts.Text(key,
                    "The simulation does not converge: add a resistor in series with diodes and transistors",
                    "La simulation ne converge pas : ajoutez une résistance en série avec les diodes et les"
                            + " transistors");
            case TRIAL_TOO_LONG -> new ScreenTexts.Text(key,
                    "The trial takes too long: simplify the circuit, or avoid very different time constants",
                    "L'essai est trop long : simplifiez le circuit, ou évitez des constantes de temps très"
                            + " différentes");
            case COMPONENT_BURNT -> new ScreenTexts.Text(key,
                    "%3$s burns: %1$s, for %2$s at most. Limit its voltage or current",
                    "%3$s grille : %1$s, pour %2$s au plus. Limitez sa tension ou son courant");
            case OSCILLATES -> new ScreenTexts.Text(key,
                    "The module oscillates on its own although it should stay quiet: reduce its feedback",
                    "Le module oscille tout seul alors qu'il devrait se taire : réduisez sa réaction");
            case NO_OSCILLATION -> new ScreenTexts.Text(key,
                    "No oscillation: the output stays at %1$s. Increase the loop gain or check the feedback",
                    "Pas d'oscillation : la sortie reste à %1$s. Augmentez le gain de boucle ou vérifiez la"
                            + " réaction");
            case TOO_QUIET -> new ScreenTexts.Text(key,
                    "It oscillates, but only %1$s peak: at least %2$s is needed. Amplify the output",
                    "Il oscille, mais à %1$s crête seulement : il en faut %2$s. Amplifiez la sortie");
            case TOO_SLOW -> new ScreenTexts.Text(key,
                    "No steady sound after %1$s: speed up the oscillator (smaller R or C) or raise its gain",
                    "Pas de son régulier après %1$s : accélérez l'oscillateur (R ou C plus petits) ou augmentez son"
                            + " gain");
            case PITCH_RANGE -> new ScreenTexts.Text(key,
                    "The pitch only rises by %1$s octave(s): at least %2$s is needed from the pitch input",
                    "La note ne monte que de %1$s octave(s) : l'entrée de hauteur doit en couvrir %2$s au moins");
            case PITCH_FALLS -> new ScreenTexts.Text(key,
                    "The pitch falls by %1$s octave(s) when the voltage rises: invert the control",
                    "La note descend de %1$s octave(s) quand la tension monte : inversez la commande");
            case SILENT -> new ScreenTexts.Text(key,
                    "Nothing comes out (%1$s dB at most): check the path from the audio input to the output",
                    "Rien ne sort (%1$s dB au plus) : vérifiez le chemin de l'entrée audio à la sortie");
            case NOT_A_FILTER -> new ScreenTexts.Text(key,
                    "Only %1$s dB of attenuation between 20 Hz and 20 kHz: a filter needs %2$s dB. Check R and C",
                    "Seulement %1$s dB d'atténuation de 20 Hz à 20 kHz : un filtre en demande %2$s. Revoyez R et C");
            case COMMAND_WITHOUT_EFFECT -> new ScreenTexts.Text(key,
                    "The command changes nothing (%1$s dB, %2$s octave): check that it drives a component",
                    "La commande ne change rien (%1$s dB, %2$s octave) : vérifiez qu'elle agit sur un composant");
            case COMMAND_TOO_WEAK -> new ScreenTexts.Text(key,
                    "Command too weak: %1$s dB of gain (amplifier: %2$s) or %3$s octave of cutoff (filter: %4$s)",
                    "Commande trop faible : %1$s dB de gain (ampli : %2$s) ou %3$s octave de coupure (filtre :"
                            + " %4$s)");
            case NO_RISE -> new ScreenTexts.Text(key,
                    "The output only rises by %1$s when the gate opens: at least %2$s is needed",
                    "La sortie ne monte que de %1$s quand la porte s'ouvre : il faut au moins %2$s");
            case NEVER_RETURNS -> new ScreenTexts.Text(key,
                    "After the gate closes the output stays at %1$s instead of %2$s: add a discharge path",
                    "Porte fermée, la sortie reste à %1$s au lieu de %2$s : ajoutez un chemin de décharge");
            case HIT_TOO_QUIET -> new ScreenTexts.Text(key,
                    "The loudest hit only peaks at %1$s: at least %2$s is needed. Amplify the output",
                    "Le coup le plus fort n'atteint que %1$s crête : il en faut %2$s. Amplifiez la sortie");
            case NEVER_FADES -> new ScreenTexts.Text(key,
                    "The sound does not fade while the gate is open: %1$s remain out of %2$s. Trigger it through a"
                            + " capacitor, or damp the resonance",
                    "Le son ne s'éteint pas tant que la porte est ouverte : il en reste %1$s sur %2$s. Déclenchez-le à"
                            + " travers un condensateur, ou amortissez la résonance");
            case BIT_WITHOUT_EFFECT -> new ScreenTexts.Text(key,
                    "Bit %1$s does not raise the output (it adds %2$s): check its wiring",
                    "Le bit %1$s ne fait pas monter la sortie (il ajoute %2$s) : vérifiez son câblage");
            case BIT_ORDER -> new ScreenTexts.Text(key,
                    "Bit %1$s weighs %2$s, not more than %3$s (%4$s): swap them or fix their resistors",
                    "Le bit %1$s pèse %2$s, pas plus que %3$s (%4$s) : échangez-les ou corrigez leurs résistances");
            case BIT_FALLS -> new ScreenTexts.Text(key,
                    "Bit %1$s lowers the output (it adds %2$s): invert the output, for example with an op-amp",
                    "Le bit %1$s fait descendre la sortie (il ajoute %2$s) : inversez-la, par exemple avec un AOP");
        };
    }

    private static ScreenTexts.Text module(ModuleType type) {
        String key = AudioSummary.moduleKey(type);
        return switch (type) {
            case OSCILLATOR -> new ScreenTexts.Text(key, "oscillator", "oscillateur");
            case FILTER -> new ScreenTexts.Text(key, "filter", "filtre");
            case CONTROLLED_AMPLIFIER ->
                    new ScreenTexts.Text(key, "voltage-controlled amplifier", "ampli commandé");
            case ENVELOPE -> new ScreenTexts.Text(key, "envelope generator", "générateur d'enveloppe");
            case CONVERTER -> new ScreenTexts.Text(key, "digital-to-analog converter", "convertisseur N/A");
            case PERCUSSION -> new ScreenTexts.Text(key, "percussion", "percussion");
        };
    }

    private static ScreenTexts.Text kind(Filter.Kind kind) {
        String key = AudioSummary.kindKey(kind);
        return switch (kind) {
            case LOW_PASS -> new ScreenTexts.Text(key, "low-pass", "passe-bas");
            case HIGH_PASS -> new ScreenTexts.Text(key, "high-pass", "passe-haut");
            case BAND_PASS -> new ScreenTexts.Text(key, "band-pass", "passe-bande");
            case BAND_STOP -> new ScreenTexts.Text(key, "band-stop", "coupe-bande");
        };
    }

    private static ScreenTexts.Text law(ControlledAmplifier.Law law) {
        String key = AudioSummary.lawKey(law);
        return switch (law) {
            case LINEAR -> new ScreenTexts.Text(key, "linear", "linéaire");
            case EXPONENTIAL -> new ScreenTexts.Text(key, "exponential", "exponentielle");
        };
    }

    private static ScreenTexts.Text signal(JackSignal signal) {
        String key = AudioSummary.signalKey(signal);
        return switch (signal) {
            case AUDIO -> new ScreenTexts.Text(key, "audio", "audio");
            case PITCH -> new ScreenTexts.Text(key, "pitch", "hauteur");
            case CONTROL -> new ScreenTexts.Text(key, "control", "commande");
            case GATE -> new ScreenTexts.Text(key, "gate", "porte");
        };
    }

    private static ScreenTexts.Text screen(String key, String english, String french) {
        return new ScreenTexts.Text(AudioSummary.PREFIX + key, english, french);
    }

    private static final List<ScreenTexts.Text> OTHERS = List.of(
            new ScreenTexts.Text("block.siliciumcraft.audio_rack", "Synth Rack", "Rack de synthé"),
            new ScreenTexts.Text("block.siliciumcraft.audio_speaker", "Speaker", "Haut-parleur"),
            new ScreenTexts.Text("block.siliciumcraft.audio_keyboard", "Keyboard", "Clavier"),
            new ScreenTexts.Text(AudioKeyboardBlock.BUSY_KEY, "This keyboard is in use", "Ce clavier est occupé"),
            new ScreenTexts.Text(AudioCableItem.KEYBOARD_LINKED_KEY, "Keyboard connected to the rack",
                    "Clavier relié au rack"),
            new ScreenTexts.Text(AudioCableItem.KEYBOARD_UNLINKED_KEY, "Keyboard disconnected", "Clavier détaché"),
            new ScreenTexts.Text(AudioCableItem.KEYBOARD_FULL_KEY, "This rack already has a keyboard",
                    "Ce rack a déjà un clavier"),
            new ScreenTexts.Text(AudioCableItem.KEYBOARD_TAKEN_KEY,
                    "This keyboard is already connected to another rack",
                    "Ce clavier est déjà relié à un autre rack"),
            new ScreenTexts.Text(AudioCableItem.NEEDS_RACK_KEY,
                    "The cable links a rack to a speaker or a keyboard",
                    "Le câble relie un rack à un haut-parleur ou à un clavier"),
            new ScreenTexts.Text("item.siliciumcraft.rack_module", "Rack Module", "Module de rack"),
            new ScreenTexts.Text("item.siliciumcraft.audio_cable", "Audio Cable", "Câble audio"),
            new ScreenTexts.Text(AudioCableItem.FIRST_KEY, "First end: %s. Now click the other block",
                    "Premier bout : %s. Cliquez maintenant sur l'autre bloc"),
            new ScreenTexts.Text(AudioCableItem.LINKED_KEY, "Speaker connected to the rack",
                    "Haut-parleur relié au rack"),
            new ScreenTexts.Text(AudioCableItem.UNLINKED_KEY, "Speaker disconnected", "Haut-parleur détaché"),
            new ScreenTexts.Text(AudioCableItem.TOO_FAR_KEY, "Too far: the cable is 16 blocks long at most",
                    "Trop loin : le câble porte à 16 blocs au plus"),
            new ScreenTexts.Text(AudioCableItem.FULL_KEY, "This rack already has 4 speakers",
                    "Ce rack a déjà 4 haut-parleurs"),
            new ScreenTexts.Text(AudioCableItem.TAKEN_KEY, "This speaker is already connected to another rack",
                    "Ce haut-parleur est déjà relié à un autre rack"),
            new ScreenTexts.Text(AudioCableItem.LOST_KEY, "The first end is gone or too far: start again",
                    "Le premier bout a disparu ou est trop loin : recommencez"),
            new ScreenTexts.Text(AudioCableItem.PENDING_KEY, "First end at %s", "Premier bout en %s"),
            new ScreenTexts.Text("jack_signal.siliciumcraft.bus", "bus", "bus"),
            new ScreenTexts.Text(AudioSummary.MODULE_KEY, "Audio module: %s", "Module audio : %s"),
            new ScreenTexts.Text(AudioSummary.LINE_KEY, "%s: %s", "%s : %s"),
            screen("accepted", "Accepted: %s", "Module accepté : %s"),
            screen("rejected", "Module rejected", "Module refusé"),
            screen("cent_help", "1 cent = one hundredth of a semitone",
                    "1 cent = un centième de demi-ton"),
            screen("value.fixed", "fixed", "fixe"),
            screen("value.none", "none", "aucune"),
            screen("note_zero", "Note at 0 V", "Note à 0 V"),
            screen("note", "Note", "Note"),
            screen("range", "Range", "Plage"),
            screen("tuning", "Tuning", "Justesse"),
            screen("amplitude", "Amplitude", "Amplitude"),
            screen("mean", "DC offset", "Composante cont."),
            screen("kind", "Type", "Genre"),
            screen("cutoff", "Cutoff", "Coupure"),
            screen("center", "Center", "Centre"),
            screen("slope", "Slope", "Pente"),
            screen("quality", "Q factor", "Facteur Q"),
            screen("resonance", "Resonance", "Résonance"),
            screen("distortion", "Distortion", "Distorsion"),
            screen("gain", "Pass gain", "Gain passant"),
            screen("command", "Control", "Réglage"),
            screen("law", "Law", "Loi"),
            screen("gain_max", "Max gain", "Gain max."),
            screen("leak", "Leak", "Fuite"),
            screen("thump", "Rest shift", "Saut de repos"),
            screen("attack", "Attack", "Attaque"),
            screen("decay", "Decay", "Déclin"),
            screen("sustain", "Sustain", "Maintien"),
            screen("release", "Release", "Relâchement"),
            screen("rest", "At rest", "Repos"),
            screen("peak", "Peak", "Sommet"),
            screen("start", "Starting note", "Note de départ"),
            screen("length", "Length", "Durée"),
            screen("accent", "Accent", "Accent"),
            screen("pitch_effect", "Pitch input", "Entrée hauteur"),
            screen("bits", "Bits", "Bits"),
            screen("step", "Step", "Pas"),
            screen("inl", "INL error", "Erreur INL"),
            screen("dnl", "DNL error", "Erreur DNL"),
            screen("settling", "Settling", "Établissement"),
            screen("zero", "Code 0", "Code 0"),
            screen("full", "Full scale", "Pleine échelle"),
            screen("output", "Output", "Sortie"),
            screen("power", "Power", "Puissance"),
            screen("plot.wave", "One period (V)", "Une période (V)"),
            screen("plot.tuning", "Error (cents)", "Écart (cents)"),
            screen("plot.response", "Gain (dB) / Hz", "Gain (dB) / Hz"),
            screen("plot.gain", "Gain (dB) / control", "Gain (dB) / commande"),
            screen("plot.opened", "Gate open (V)", "Porte ouverte (V)"),
            screen("plot.closed", "Gate closed (V)", "Porte fermée (V)"),
            screen("plot.hit", "Start of the hit (V)", "Début du coup (V)"),
            screen("plot.fall", "Note (Hz)", "Note (Hz)"),
            screen("plot.bits", "Bit weight: error vs ideal (%)", "Poids des bits : écart à l'idéal (%)"));
}
