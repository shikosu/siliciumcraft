package eu.teovidal.siliciumcraft.sim.curves;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/** Un tracé demandé par le joueur. Les composants y sont nommés par leur repère. */
public sealed interface CurveRequest {

    /**
     * Diagramme de Bode.
     *
     * @param input nom du {@link Stimulus} d'entrée ; un ampèremètre demande le gain de la boucle qu'il coupe
     * @param probe sonde de sortie ; vide pour une boucle, mesurée des deux côtés de l'ampèremètre
     * @param grid  fréquences
     */
    record Bode(String input, Optional<GridPoint> probe, FrequencyGrid grid) implements CurveRequest {
    }

    /**
     * Balayage en régime continu.
     *
     * @param variable  nom du {@link Stimulus} qui varie
     * @param range     ses valeurs extrêmes
     * @param family    deuxième grandeur, une valeur par courbe ; vide pour une seule courbe
     * @param x         abscisse : la grandeur balayée ou une sonde
     * @param y         ordonnée : une sonde ou le courant d'un composant
     * @param roundTrip vrai pour revenir au départ, ce qui montre une hystérésis
     */
    record Sweep(String variable, Range range, Optional<Family> family, Reading x, Reading y, boolean roundTrip)
            implements CurveRequest {
    }

    /**
     * @param variable nom du {@link Stimulus}
     * @param range    ses valeurs extrêmes
     * @param count    nombre de courbes, au moins 2
     */
    record Family(String variable, Range range, int count) {
    }

    /** Ce qui manque au schéma pour qu'on puisse demander un tracé. */
    enum Missing {
        /** Aucune source à exciter. */
        INPUT,
        /** Rien à faire varier. */
        VARIABLE,
        /** Rien à mesurer. */
        PROBE
    }
}
