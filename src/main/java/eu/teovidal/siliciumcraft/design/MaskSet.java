package eu.teovidal.siliciumcraft.design;

import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * Jeu de masques : un masque par couche, dessinés d'après un plan logique pour une finesse de gravure.
 *
 * @param design référence du plan ; son empreinte est l'empreinte silicium ({@code Fingerprint.silicon}),
 *               qui ignore le brochage de la carte
 * @param tier   finesse de gravure
 */
public record MaskSet(DesignRef design, Lithography tier) {
}
