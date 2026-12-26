package eu.teovidal.siliciumcraft.sim.grid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Description électrique d'un réseau d'énergie : des nœuds, des tronçons de câble
 * entre deux nœuds, des sources et des charges. Comme {@code Circuit}, cette classe
 * ne fait que décrire la topologie ; le calcul est fait par {@link GridSolver}.
 *
 * <p>Schéma retenu (voir {@code docs/03-ENERGIE.md}) : le retour de courant est la
 * <b>masse commune</b>. Sources et charges sont donc branchées entre un nœud et la
 * masse, et un câble n'a qu'un seul conducteur :
 * <pre>
 *        R_int   nœud a    R câble    nœud b
 *   E ──/\/\/\────●────────/\/\/\───────●────┐
 *   │                                       R_eq
 *  GND                                      GND
 * </pre>
 *
 * <p>Les nœuds sont numérotés 0, 1, 2… La masse n'en fait pas partie (contrairement
 * à {@code Circuit}, où elle est le nœud 0), parce qu'aucun câble ne s'y raccorde.
 */
public final class GridNetlist {

    /**
     * Tronçon de câble entre deux nœuds.
     *
     * @param nodeA première extrémité (le courant est compté positif de A vers B)
     * @param nodeB seconde extrémité
     * @param ohms  résistance du tronçon en ohms
     */
    public record Link(int nodeA, int nodeB, double ohms) {
    }

    /**
     * Source de Thévenin entre la masse et un nœud.
     *
     * @param node        nœud alimenté
     * @param emfV        force électromotrice E en volts
     * @param internalOhm résistance interne en ohms (jamais nulle : une source réelle
     *                    en court-circuit débite E / R_int, pas un courant infini)
     */
    public record Source(int node, double emfV, double internalOhm) {
    }

    /**
     * Charge résistive entre un nœud et la masse.
     *
     * @param node nœud qui l'alimente
     * @param ohms résistance équivalente R_eq = U_nom² / P_nom, en ohms
     */
    public record Load(int node, double ohms) {
    }

    private final List<Link> links = new ArrayList<>();
    private final List<Source> sources = new ArrayList<>();
    private final List<Load> loads = new ArrayList<>();
    private int nodeCount;

    /** @return l'indice du nœud créé */
    public int addNode() {
        return nodeCount++;
    }

    /** @return l'indice du tronçon ajouté (voir {@link GridSolution#linkCurrentA}) */
    public int addLink(int nodeA, int nodeB, double ohms) {
        checkNode(nodeA);
        checkNode(nodeB);
        checkOhms(ohms);
        if (nodeA == nodeB) {
            throw new IllegalArgumentException("Tronçon bouclé sur le nœud " + nodeA);
        }
        links.add(new Link(nodeA, nodeB, ohms));
        return links.size() - 1;
    }

    /** @return l'indice de la source ajoutée (voir {@link GridSolution#sourceCurrentA}) */
    public int addSource(int node, double emfV, double internalOhm) {
        checkNode(node);
        checkOhms(internalOhm);
        if (!Double.isFinite(emfV)) {
            throw new IllegalArgumentException("F.é.m. invalide (finie requise) : " + emfV + " V");
        }
        sources.add(new Source(node, emfV, internalOhm));
        return sources.size() - 1;
    }

    /** @return l'indice de la charge ajoutée (voir {@link GridSolution#loadCurrentA}) */
    public int addLoad(int node, double ohms) {
        checkNode(node);
        checkOhms(ohms);
        loads.add(new Load(node, ohms));
        return loads.size() - 1;
    }

    /** @return nombre de nœuds (la masse n'est pas comptée) */
    public int nodeCount() {
        return nodeCount;
    }

    /** @return les tronçons, dans l'ordre d'ajout (vue non modifiable) */
    public List<Link> links() {
        return Collections.unmodifiableList(links);
    }

    /** @return les sources, dans l'ordre d'ajout (vue non modifiable) */
    public List<Source> sources() {
        return Collections.unmodifiableList(sources);
    }

    /** @return les charges, dans l'ordre d'ajout (vue non modifiable) */
    public List<Load> loads() {
        return Collections.unmodifiableList(loads);
    }

    private void checkNode(int node) {
        if (node < 0 || node >= nodeCount) {
            throw new IllegalArgumentException("Nœud " + node + " inconnu : le réseau en a " + nodeCount);
        }
    }

    private static void checkOhms(double ohms) {
        // « !(x > 0) » rejette aussi NaN, que « x <= 0 » laisserait passer.
        if (!(ohms > 0.0) || Double.isInfinite(ohms)) {
            throw new IllegalArgumentException(
                    "Résistance invalide (finie et > 0 requis) : " + ohms + " Ω");
        }
    }
}
