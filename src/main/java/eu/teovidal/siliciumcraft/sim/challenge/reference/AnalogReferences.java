package eu.teovidal.siliciumcraft.sim.challenge.reference;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/**
 * Circuits de référence des défis analogiques : les montages de cours, avec des valeurs calculées à la main. Leurs
 * mesures servent d'adversaire au joueur seul ; leur dessin ne lui est jamais montré.
 */
public final class AnalogReferences {

    private AnalogReferences() {
    }

    /** 750 Ω et 820 Ω : 2,61 V à vide, 392 Ω de résistance interne, donc 2,42 V sous 0,5 mA. */
    public static SchematicDesign loadedDivider() {
        return new AnalogPen(Technology.CMOS)
                .resistor("R1", 750.0, "VCC", "OUT")
                .resistor("R2", 820.0, "OUT", "GND")
                .design();
    }

    /** f = 1 / (2π·R·C) = 995 Hz. */
    public static SchematicDesign lowPass() {
        return new AnalogPen(Technology.AUDIO)
                .resistor("R1", 1.6e3, "IN", "OUT")
                .capacitor("C1", 1.0e-7, "OUT", "GND")
                .design();
    }

    /**
     * Zener de 6,2 V, au coude raide, puis un pont qui ramène à 3,3 V et un AOP suiveur : la charge ne change rien ni à
     * la Zener ni au pont.
     */
    public static SchematicDesign voltageReference() {
        return new AnalogPen(Technology.AUDIO)
                .resistor("R1", 1.0e3, "VCC", "Z")
                .zener("DZ1", 6.2, "GND", "Z")
                .resistor("R2", 8.8e3, "Z", "REF")
                .resistor("R3", 1.0e4, "REF", "GND")
                .opAmp("op_amp_audio", "U1", "REF", "OUT", "OUT")
                .design();
    }

    /** AOP non inverseur : 1 + 9 kΩ / 1 kΩ. */
    public static SchematicDesign amplifier() {
        return new AnalogPen(Technology.AUDIO)
                .opAmp("op_amp_audio", "U1", "IN", "FB", "OUT")
                .resistor("R1", 9.0e3, "OUT", "FB")
                .resistor("R2", 1.0e3, "FB", "GND")
                .design();
    }

    /**
     * AOP en comparateur, réaction positive par R3. La sortie va de 0 à VCC − 1,5 V = 3,5 V : la part de R3 dans
     * le pont, 1 V / 3,5 V, donne l'écart des seuils.
     */
    public static SchematicDesign schmittTrigger() {
        return new AnalogPen(Technology.CMOS)
                .opAmp("op_amp", "U1", "REF", "IN", "OUT")
                .resistor("R1", 2.5e4, "VCC", "REF")
                .resistor("R2", 3.18e4, "REF", "GND")
                .resistor("R3", 3.5e4, "OUT", "REF")
                .design();
    }

    /** Multivibrateur astable à deux NPN : f ≈ 1 / (2·ln 2·R·C). */
    public static SchematicDesign oscillator() {
        return new AnalogPen(Technology.CMOS)
                .resistor("R1", 2.2e3, "VCC", "C1")
                .resistor("R2", 3.15e4, "VCC", "B1")
                .resistor("R3", 3.15e4, "VCC", "B2")
                .resistor("R4", 2.2e3, "VCC", "OUT")
                .capacitor("CA", 2.2e-8, "C1", "B2")
                .capacitor("CB", 2.2e-8, "OUT", "B1")
                .npn("Q1", "C1", "B1", "GND")
                .npn("Q2", "OUT", "B2", "GND")
                .design();
    }

    /** Structure de Rauch : C = 10 nF, R2 = Q / (π·f·C), R1 = R2 / 2, R3 règle la fréquence. */
    public static SchematicDesign bandPass() {
        return new AnalogPen(Technology.AUDIO)
                .resistor("R1", 1.592e5, "IN", "A")
                .resistor("R3", 799.8, "A", "GND")
                .capacitor("C1", 1.0e-8, "A", "OUT")
                .capacitor("C2", 1.0e-8, "A", "NEG")
                .resistor("R2", 3.183e5, "OUT", "NEG")
                .opAmp("op_amp_audio", "U1", "GND", "NEG", "OUT")
                .design();
    }
}
