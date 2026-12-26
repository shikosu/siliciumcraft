package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Valeurs de fiche technique d'un {@link OpAmp}. Toutes les marges sont comptées depuis l'alimentation la plus
 * proche.
 *
 * @param gainBandwidthHz produit gain-bande, en hertz
 * @param slewVPerS       vitesse de balayage, en volts par seconde
 * @param openLoopGain    gain continu en boucle ouverte, sans unité
 * @param inputTopV       l'étage d'entrée s'éteint à cette distance de V+, en volts
 * @param inputBottomV    et à cette distance de V−, en volts ; −∞ s'il fonctionne jusqu'à V−
 * @param differentialS   conductance entre les deux entrées, en siemens
 * @param pinLeakS        conductance de chaque broche d'entrée vers V−, en siemens
 * @param biasA           courant qui sort de chaque entrée, en ampères
 * @param outputTopV      distance minimale entre la sortie à vide et V+, en volts
 * @param outputBottomV   distance minimale entre la sortie à vide et V−, en volts
 * @param outputOhm       résistance de sortie en boucle ouverte, en ohms
 * @param sourceA         courant maximal fourni, en ampères
 * @param nearSinkA       courant absorbé même très près de V−, en ampères
 * @param nearSinkV       tension de sortie qui l'établit, en volts
 * @param sinkA           courant absorbé en plus dès 0,7 V, en ampères
 * @param quiescentA      consommation propre, en ampères
 */
public record OpAmpModel(double gainBandwidthHz, double slewVPerS, double openLoopGain, double inputTopV,
                         double inputBottomV, double differentialS, double pinLeakS, double biasA,
                         double outputTopV, double outputBottomV, double outputOhm, double sourceA,
                         double nearSinkA, double nearSinkV, double sinkA, double quiescentA) {

    /**
     * LM358B (TI SLOS068AB, §5.5). Ses entrées et sa sortie descendent jusqu'à V− : il est fait pour une
     * alimentation simple. Près de V−, il n'absorbe que 100 µA.
     */
    public static final OpAmpModel LM358 = new OpAmpModel(1.2e6, 0.5e6, 1.4e5, 1.2, Double.NEGATIVE_INFINITY,
            1.0e-7, Junction.GMIN_S, 10.0e-9, 1.34, 0.0, 30.0, 30.0e-3, 100.0e-6, 0.17, 20.0e-3, 300.0e-6);

    /**
     * TL072CP, un des deux amplificateurs (TI SLOS080W, §5.8 et §5.9) : entrées à JFET, 20 V/µs, 5,25 MHz. Il est
     * fait pour une alimentation symétrique : il faut garder les entrées à 3 V au moins de V− (mode commun de
     * −12 à +15 V sous ±15 V). La sortie s'arrête à 1,33 V de chaque alimentation à vide, donc à 1,5 V avec
     * 10 kΩ. Résistance de sortie de 125 Ω et court-circuit de 26 mA : §5.7, version TL07xH.
     */
    public static final OpAmpModel TL072 = new OpAmpModel(5.25e6, 20.0e6, 2.0e5, -0.5, 3.0,
            1.0e-12, 1.0e-12, 65.0e-12, 1.33, 1.33, 125.0, 26.0e-3, 26.0e-3, 0.2, 0.0, 1.4e-3);

    public OpAmpModel {
        if (!(gainBandwidthHz > 0.0 && slewVPerS > 0.0 && openLoopGain > 0.0 && outputOhm > 0.0
                && nearSinkV > 0.0)) {
            throw new IllegalArgumentException("Modèle d'AOP invalide");
        }
    }

    /** @return courant de saturation du premier étage, en ampères : pente × condensateur */
    double inputA() {
        return slewVPerS * OpAmp.COMPENSATION_F;
    }

    /** @return transconductance du premier étage, en siemens : 2π · produit gain-bande · condensateur */
    double inputS() {
        return 2.0 * Math.PI * gainBandwidthHz * OpAmp.COMPENSATION_F;
    }
}
