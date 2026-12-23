package eu.teovidal.siliciumcraft.sim.silicon;

/**
 * Identité d'une puce : deux puces de même clé sont interchangeables.
 *
 * @param fingerprint empreinte silicium du plan ({@code Fingerprint.silicon})
 * @param tier        finesse de gravure
 */
public record ChipKey(String fingerprint, Lithography tier) {
}
