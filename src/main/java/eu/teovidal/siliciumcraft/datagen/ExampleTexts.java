package eu.teovidal.siliciumcraft.datagen;

import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;

/** Noms et explications des montages d'exemple. Les nombres sont les mesures de {@code docs/16-MODULES-AUDIO.md}. */
final class ExampleTexts {

    private static final String PREFIX = "example.siliciumcraft.";

    private ExampleTexts() {
    }

    static void addAll(Consumer<ScreenTexts.Text> add) {
        for (ModuleExample example : ModuleExample.values()) {
            add.accept(name(example));
            add.accept(explanation(example));
        }
    }

    private static ScreenTexts.Text name(ModuleExample example) {
        String key = PREFIX + example.id();
        return switch (example) {
            case RELAXATION -> new ScreenTexts.Text(key, "Simple oscillator", "Oscillateur simple");
            case VCO -> new ScreenTexts.Text(key, "VCO, 1 V/octave", "VCO, 1 V/octave");
            case VCF -> new ScreenTexts.Text(key, "Low-pass VCF", "VCF passe-bas");
            case VCF_RESONANT -> new ScreenTexts.Text(key, "Resonant VCF", "VCF résonant");
            case VCF_JFET -> new ScreenTexts.Text(key, "JFET VCF", "VCF à JFET");
            case VCA -> new ScreenTexts.Text(key, "VCA", "VCA");
            case ATTACK_RELEASE -> new ScreenTexts.Text(key, "AR envelope", "Enveloppe AR");
            case ADSR -> new ScreenTexts.Text(key, "ADSR envelope", "Enveloppe ADSR");
            case CONVERTER -> new ScreenTexts.Text(key, "8-bit converter", "Convertisseur 8 bits");
        };
    }

    private static ScreenTexts.Text explanation(ModuleExample example) {
        String key = PREFIX + example.id() + ".text";
        return switch (example) {
            case RELAXATION -> new ScreenTexts.Text(key,
                    "U1 charges C1 through R3 and flips at each threshold: a square wave near 450 Hz, that is "
                            + "1 / (2.2 · R3 · C1). A single chip: a good first module. Change R3 to change the note.",
                    "U1 charge C1 à travers R3 et bascule à chaque seuil : des créneaux d'environ 450 Hz, soit "
                            + "1 / (2,2 · R3 · C1). Une seule puce : un bon premier module. Changez R3 pour changer la "
                            + "note.");
            case VCO -> new ScreenTexts.Text(key,
                    "U1 charges C1 with a current that doubles with each volt of pitch, and U3 reverses it at ±5 V: a "
                            + "triangle, in tune within 5 cents over 7 octaves. 0 V gives middle C. Change C1 to "
                            + "change the range.",
                    "U1 charge C1 avec un courant qui double à chaque volt de hauteur, et U3 l'inverse à ±5 V : un "
                            + "triangle, juste à 5 cents près sur 7 octaves. 0 V donne le do du milieu. Changez C1 "
                            + "pour changer de registre.");
            case VCF -> new ScreenTexts.Text(key,
                    "Two cells of 6 dB per octave: each OTA charges 470 pF until its output equals its input. The "
                            + "cutoff is 339 Hz at 0 V, and doubles with each volt.",
                    "Deux cellules de 6 dB par octave : chaque OTA charge 470 pF jusqu'à ce que sa sortie égale son "
                            + "entrée. La coupure est à 339 Hz pour 0 V, et double à chaque volt.");
            case VCF_RESONANT -> new ScreenTexts.Text(key,
                    "R12 brings the output back to the first cell: sounds near 520 Hz, at 0 V, come out 4.5 times "
                            + "louder than the lower ones. This peak rises by one octave per volt. R20 sets it: the larger, "
                            + "the stronger.",
                    "R12 ramène la sortie dans la première cellule : les sons proches de 520 Hz, pour 0 V, sortent 4,5 "
                            + "fois plus fort que les graves. Ce pic monte d'une octave par volt. R20 le règle : plus "
                            + "elle est grande, plus il est fort.");
            case VCF_JFET -> new ScreenTexts.Text(key,
                    "The same low-pass filter, with two JFET followers instead of two op-amps. The cutoff is 318 Hz "
                            + "at 0 V, with slightly more distortion (0.12 %).",
                    "Le même filtre passe-bas, où deux JFET suiveurs remplacent deux AOP. La coupure est à 318 Hz pour "
                            + "0 V, avec un peu plus de distorsion (0,12 %).");
            case VCA -> new ScreenTexts.Text(key,
                    "A volume set by a voltage. U1 and Q1 turn the control into a current, Q2 and Q3 copy it to the "
                            + "OTA. At 5 V, 95 % of the sound goes through; at 0 V, it is cut (-75 dB).",
                    "Un volume réglé par une tension. U1 et Q1 changent la commande en courant, Q2 et Q3 le recopient "
                            + "vers l'OTA. À 5 V, 95 % du son passe ; à 0 V, il est coupé (-75 dB).");
            case ATTACK_RELEASE -> new ScreenTexts.Text(key,
                    "Gate at 5 V: C1 charges through R1, the attack lasts 29 ms. Gate at 0 V: it empties through R2, "
                            + "the release lasts 1.4 s. Change R1 and R2 to set these times.",
                    "Porte à 5 V : C1 se charge par R1, l'attaque dure 29 ms. Porte à 0 V : il se vide par R2, le "
                            + "relâchement dure 1,4 s. Changez R1 et R2 pour régler ces durées.");
            case ADSR -> new ScreenTexts.Text(key,
                    "The output jumps to 4.3 V, falls to 2.5 V while C2 charges and stays there, then dies away in "
                            + "0.3 s when the key is released. R3 changes the sustain and the release.",
                    "La sortie monte vite à 4,3 V, redescend à 2,5 V pendant que C2 se charge et y reste, puis "
                            + "s'éteint en 0,3 s quand on lâche la touche. R3 change le maintien et le relâchement.");
            case CONVERTER -> new ScreenTexts.Text(key,
                    "An R-2R ladder turns the bits D0 to D7 into a voltage, and U1 multiplies it by 16/15: one step is "
                            + "1/48 V, and a semitone is 4 steps. It plays the notes of a counter.",
                    "Une échelle R-2R change les bits D0 à D7 en tension, et U1 la multiplie par 16/15 : un pas vaut "
                            + "1/48 V, et un demi-ton 4 pas. Il joue les notes d'un compteur.");
        };
    }
}
