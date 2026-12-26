package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;

/**
 * Type de composant proposé dans la palette. Ajouter un composant au jeu revient à ajouter un
 * {@code ComponentKind} dans {@link ComponentCatalog} : aucun écran n'est à modifier.
 *
 * @param id        identifiant enregistré dans les schémas : ne jamais le renommer
 * @param refPrefix début du repère automatique (« R » donne R1, R2…)
 * @param role      rôle dans la simulation
 * @param pins      broches, dans l'ordre attendu par {@code model}
 * @param params    paramètres réglables
 * @param symbol    dessin, qui peut dépendre des paramètres (interrupteur ouvert ou fermé)
 * @param model     modèle électrique
 * @param ratings   limites au-delà desquelles il grille ; {@link Ratings#NONE} s'il est indestructible
 */
public record ComponentKind(String id, String refPrefix, Role role, List<Pin> pins,
                            List<ParamSpec> params, Function<Part, List<Stroke>> symbol,
                            SimModel model, Ratings ratings) {

    public ComponentKind {
        pins = List.copyOf(pins);
        params = List.copyOf(params);
    }

    /** Rôle d'un type de composant. */
    public enum Role {
        /** Fait partie du circuit : présent dans l'aperçu et au banc. */
        CIRCUIT,
        /** Source réglée par le joueur : présente dans l'aperçu, retirée au banc. */
        GENERATOR,
        /** Ampèremètre : source de 0 V dans l'aperçu, simple fil au banc. */
        AMMETER,
        /** Référence des tensions, 0 V. */
        GROUND,
        /** Broche d'alimentation, à la tension de la famille logique. */
        SUPPLY,
        /** Rail négatif d'une carte audio : −VCC. */
        SUPPLY_NEGATIVE,
        /** Broche d'entrée de la porte à inventer. */
        INPUT,
        /** Broche de sortie de la porte à inventer. */
        OUTPUT;

        /** @return {@code true} si tous les exemplaires de même nom sont reliés sans fil */
        public boolean isLabel() {
            return this == INPUT || this == OUTPUT || isPower();
        }

        /** @return {@code true} pour la masse et les alimentations : tous les exemplaires ne font qu'un nœud */
        public boolean isPower() {
            return this == GROUND || this == SUPPLY || this == SUPPLY_NEGATIVE;
        }
    }

    /** Transforme un composant du schéma en composants du solveur. */
    @FunctionalInterface
    public interface SimModel {

        /** Pour les broches : c'est l'extracteur qui les alimente. */
        SimModel NONE = (part, pins) -> List.of();

        /** @return le nombre de nœuds propres au modèle, que l'extracteur ajoute après ceux des broches */
        default int internalNodes() {
            return 0;
        }

        /**
         * Limites d'un des composants construits. En général, ce sont celles du type, portées par le
         * premier ; un modèle à plusieurs éléments qui chauffent les répartit autrement.
         *
         * @param element    rang dans la liste rendue par {@link #build}
         * @param part       composant posé
         * @param kindLimits limites du type
         */
        default Ratings limitsOf(int element, Part part, Ratings kindLimits) {
            return element == 0 ? kindLimits : Ratings.NONE;
        }

        /**
         * @param part composant posé, avec ses valeurs
         * @param pins nœud de chaque broche, dans l'ordre de {@link ComponentKind#pins}, puis les nœuds
         *             {@link #internalNodes internes}
         * @throws IllegalArgumentException si les valeurs ne vont pas ensemble
         */
        List<Component> build(Part part, List<Node> pins);
    }

    /** @return un composant de ce type à l'origine, avec ses valeurs par défaut */
    public Part create(String ref) {
        return new Part(id, 0, 0, Orientation.R0, ref, Map.of());
    }
}
