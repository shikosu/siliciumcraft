package eu.teovidal.siliciumcraft.design;

/**
 * Référence à un plan, portée par une plaque gravée ou percée ({@code docs/07-FABRICATION.md}).
 *
 * @param name        nom du plan, seulement affiché
 * @param fingerprint empreinte du plan et de son brochage : elle seule compte
 */
public record DesignRef(String name, String fingerprint) {
}
