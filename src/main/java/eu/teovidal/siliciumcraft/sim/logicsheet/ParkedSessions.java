package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Simulations des feuilles que le joueur a quittées pour regarder l'intérieur d'une puce : en remontant, il
 * retrouve l'état de ses bascules. Le temps y est arrêté.
 *
 * <p>Seules les feuilles <b>parentes</b> de celle qu'il regarde sont gardées : la mémoire occupée est bornée
 * par la profondeur du plan. Toute modification du plan les jette.
 */
public final class ParkedSessions {

    /** Un circuit compilé et sa simulation ; l'un ne sert pas sans l'autre. */
    public record Parked(CompiledLogic logic, LogicSession session) {
    }

    private final Map<List<String>, Parked> byPath = new HashMap<>();
    private LogicDesign design;

    /**
     * Le joueur change de feuille.
     *
     * @param design  plan auquel appartient cette simulation
     * @param path    feuille quittée : sous-circuits ouverts, du premier au plus profond
     * @param shown   feuille où il va
     * @param session simulation de la feuille quittée
     */
    public void park(LogicDesign design, List<String> path, List<String> shown, Parked session) {
        if (!design.equals(this.design)) {
            byPath.clear();
            this.design = design;
        }
        byPath.put(path, session);
        byPath.keySet().removeIf(parent -> parent.size() > shown.size()
                || !shown.subList(0, parent.size()).equals(parent));
    }

    /** @return la simulation laissée sur cette feuille, si le plan n'a pas changé depuis ; elle n'est plus gardée */
    public Optional<Parked> resume(LogicDesign design, List<String> path) {
        return design.equals(this.design) ? Optional.ofNullable(byPath.remove(path)) : Optional.empty();
    }
}
