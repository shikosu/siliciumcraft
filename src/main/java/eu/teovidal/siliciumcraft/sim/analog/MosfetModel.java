package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Paramètres d'un MOSFET à enrichissement, niveau 1 (Shichman-Hodges).
 *
 * <p>Les équations sont écrites pour un canal N. Le canal P suit les mêmes, avec
 * toutes les tensions et tous les courants changés de signe.
 *
 * @param channel                   type de canal
 * @param thresholdV                tension de seuil V_th en <b>valeur absolue</b>, en
 *                                  volts (&gt; 0 ; un PMOS « Vto = −1 V » se note 1)
 * @param transconductanceAPerV2    coefficient K = Kp·W/L, en A/V² (&gt; 0)
 * @param channelLengthModulationPerV λ en V⁻¹ (≥ 0) : pente résiduelle en saturation
 */
public record MosfetModel(Channel channel, double thresholdV, double transconductanceAPerV2,
                          double channelLengthModulationPerV) {

    /** Type de canal, avec le signe qui ramène ses tensions au cas du canal N. */
    public enum Channel {
        N(1.0), P(-1.0);

        private final double sign;

        Channel(double sign) {
            this.sign = sign;
        }

        double sign() {
            return sign;
        }
    }

    /**
     * Courant de drain et ses deux dérivées partielles en un point.
     *
     * @param drainCurrentA     I_D, en ampères
     * @param transconductanceS g_m = ∂I_D/∂V_GS, en siemens
     * @param outputConductanceS g_ds = ∂I_D/∂V_DS, en siemens
     */
    record Tangent(double drainCurrentA, double transconductanceS, double outputConductanceS) {
    }

    public MosfetModel {
        Objects.requireNonNull(channel, "channel");
        if (!(thresholdV > 0.0) || Double.isInfinite(thresholdV)) {
            throw new IllegalArgumentException(
                    "Tension de seuil invalide (valeur absolue, finie et > 0) : " + thresholdV + " V");
        }
        if (!(transconductanceAPerV2 > 0.0) || Double.isInfinite(transconductanceAPerV2)) {
            throw new IllegalArgumentException(
                    "Coefficient K invalide (fini et > 0) : " + transconductanceAPerV2 + " A/V²");
        }
        if (!(channelLengthModulationPerV >= 0.0) || Double.isInfinite(channelLengthModulationPerV)) {
            throw new IllegalArgumentException(
                    "Lambda invalide (fini et ≥ 0) : " + channelLengthModulationPerV + " 1/V");
        }
    }

    /**
     * Évalue les trois régimes pour un canal N avec V_DS ≥ 0.
     *
     * <p>Le facteur (1 + λ·V_DS) multiplie aussi le régime linéaire, comme dans SPICE :
     * sans cela, I_D ferait un saut à la limite des deux régimes et Newton pourrait
     * osciller sans fin entre les deux.
     *
     * @param gateSourceV  V_GS, en volts
     * @param drainSourceV V_DS, en volts (≥ 0)
     */
    Tangent tangentAt(double gateSourceV, double drainSourceV) {
        return squareLaw(gateSourceV - thresholdV, drainSourceV, transconductanceAPerV2,
                channelLengthModulationPerV);
    }

    /**
     * Loi quadratique de Shichman-Hodges, commune au MOSFET et au {@link JfetModel JFET}.
     *
     * @param overdriveV   tension de commande au-delà du seuil, en volts
     * @param drainSourceV V_DS, en volts (≥ 0)
     * @param k            coefficient K, en A/V²
     * @param lambda       λ, en V⁻¹
     */
    static Tangent squareLaw(double overdriveV, double drainSourceV, double k, double lambda) {
        if (overdriveV <= 0.0) {
            return new Tangent(0.0, 0.0, 0.0); // bloqué
        }
        double modulation = 1.0 + lambda * drainSourceV;

        if (drainSourceV < overdriveV) { // linéaire (ohmique)
            double shape = overdriveV * drainSourceV - drainSourceV * drainSourceV / 2.0;
            return new Tangent(
                    k * shape * modulation,
                    k * drainSourceV * modulation,
                    k * (overdriveV - drainSourceV) * modulation + k * shape * lambda);
        }
        double saturationA = k / 2.0 * overdriveV * overdriveV; // saturé
        return new Tangent(
                saturationA * modulation,
                k * overdriveV * modulation,
                saturationA * lambda);
    }
}
