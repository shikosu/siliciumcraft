package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Paramètres d'un transistor à effet de champ à jonction (JFET), modèle de Shichman-Hodges, écrits pour un
 * canal N. Le canal P suit les mêmes équations, tous signes inversés.
 *
 * <pre>
 *   bloqué    V_GS ≤ −V_P               I_D = 0
 *   linéaire  V_DS &lt; V_GS + V_P         I_D = β · V_DS · (2·(V_GS + V_P) − V_DS) · (1 + λ·V_DS)
 *   saturé    V_DS ≥ V_GS + V_P         I_D = β · (V_GS + V_P)² · (1 + λ·V_DS)
 * </pre>
 *
 * <p>C'est la loi du MOSFET avec un seuil négatif : à V_GS = 0, le JFET conduit déjà.
 *
 * @param channel                     type de canal
 * @param pinchOffV                   V_P, tension de pincement V_GS(off) en <b>valeur absolue</b>, en volts
 * @param betaAPerV2                  β, en A/V²
 * @param channelLengthModulationPerV λ, en V⁻¹
 */
public record JfetModel(MosfetModel.Channel channel, double pinchOffV, double betaAPerV2,
                        double channelLengthModulationPerV) {

    /** V_DS à laquelle les fiches mesurent I_DSS, |Yfs| et |Yos|, en volts. */
    private static final double SHEET_V = 15.0;

    /**
     * 2N5457, canal N (onsemi 2N5457/D, rév. 6, p. 2, « Electrical characteristics », colonne « Typ ») :
     * I_DSS = 3 mA, |Yfs| = 3 mS, |Yos| = 10 µS. La fiche ne donne pas de V_GS(off) typique, seulement −0,5 à
     * −6 V : −2 V est la valeur qui accorde les deux premières, puisque |Yfs| = 2·I_DSS / V_P. La fiche annonce
     * aussi −2,5 V pour 100 µA ; la loi quadratique donne −1,6 V.
     */
    public static final JfetModel N_2N5457 = ofSheet(MosfetModel.Channel.N, 2.0, 3.0e-3, 10.0e-6);

    /**
     * 2N5460, canal P (onsemi 2N5460/D, rév. 5) : exemplaire de la figure 1 (p. 3), V_GS(off) = 2 V et
     * I_DSS = 2,2 mA à 25 °C, dans les bornes du tableau p. 2. |Yos| = 10 µS est un choix de jeu : la fiche ne
     * donne qu'un maximum, 75 µS.
     */
    public static final JfetModel P_2N5460 = ofSheet(MosfetModel.Channel.P, 2.0, 2.2e-3, 10.0e-6);

    public JfetModel {
        Objects.requireNonNull(channel, "channel");
        if (!(pinchOffV > 0.0 && betaAPerV2 > 0.0 && channelLengthModulationPerV >= 0.0)
                || !Double.isFinite(pinchOffV + betaAPerV2 + channelLengthModulationPerV)) {
            throw new IllegalArgumentException("JFET invalide : V_P = " + pinchOffV + " V, β = " + betaAPerV2
                    + " A/V², λ = " + channelLengthModulationPerV + " 1/V");
        }
    }

    /**
     * Modèle tiré d'une fiche technique, qui mesure tout à V_DS = 15 V et V_GS = 0 :
     * <pre>
     *   |Yos| = β·V_P²·λ        I_DSS = β·V_P²·(1 + 15·λ)
     * </pre>
     *
     * @param dssA    courant I_DSS, en ampères
     * @param outputS admittance de sortie |Yos|, en siemens
     */
    static JfetModel ofSheet(MosfetModel.Channel channel, double pinchOffV, double dssA, double outputS) {
        double unmodulatedA = dssA - SHEET_V * outputS;
        return new JfetModel(channel, pinchOffV, unmodulatedA / (pinchOffV * pinchOffV), outputS / unmodulatedA);
    }

    /**
     * Courant du canal et ses pentes, pour un canal N.
     *
     * @param gateSourceV  V_GS, en volts
     * @param drainSourceV V_DS, en volts (≥ 0)
     */
    MosfetModel.Tangent tangentAt(double gateSourceV, double drainSourceV) {
        return MosfetModel.squareLaw(gateSourceV + pinchOffV, drainSourceV, 2.0 * betaAPerV2,
                channelLengthModulationPerV);
    }
}
