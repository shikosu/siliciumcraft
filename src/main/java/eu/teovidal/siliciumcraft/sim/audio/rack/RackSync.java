package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.HashMap;
import java.util.Map;

/**
 * Met d'accord les joueurs qui tournent les boutons d'un même rack.
 *
 * <p>Un joueur applique ses gestes sans attendre le serveur. Ce qui arrive pendant qu'un geste est en route peut donc
 * l'effacer chez lui : le geste d'un autre sur le même bouton, ou tout le contenu du bloc. Le remède : peu après des
 * gestes, le serveur envoie à chacun les réglages qui font foi, avec le numéro du dernier geste reçu de lui.
 *
 * <pre>
 *   numéro reçu = dernier numéro envoyé   rien n'est en route : les réglages reçus sont les bons
 *   numéro reçu ≠ dernier numéro envoyé   un geste est en route : on ignore, un autre envoi le suivra
 * </pre>
 *
 * <p>Sans ces numéros, une porte ouverte pendant que l'envoi voyage se refermerait toute seule un instant.
 */
public final class RackSync {

    /** Temps entre un geste et l'envoi des réglages, en ticks : tous les gestes de cette demi-seconde y passent. */
    public static final int SETTLE_TICKS = 10;
    /** Aucun geste reçu de ce joueur depuis le dernier envoi. */
    private static final int NONE = 0;

    private RackSync() {
        // Deux moitiés, une par côté du réseau.
    }

    /** Chez un joueur, pour un rack. */
    public static final class Player {

        private int last;
        private boolean waiting;

        /** @return le numéro du geste qui part */
        public int next() {
            last = last == Integer.MAX_VALUE ? NONE + 1 : last + 1;
            waiting = true;
            return last;
        }

        /** @return vrai si un geste est en route : le serveur n'a pas encore confirmé ses réglages */
        public boolean isWaiting() {
            return waiting;
        }

        /**
         * Le serveur envoie ses réglages.
         *
         * @param heard numéro du dernier geste qu'il a reçu d'ici
         * @return vrai s'il faut les prendre
         */
        public boolean accepts(int heard) {
            if (waiting && heard != last) {
                return false;
            }
            waiting = false;
            return true;
        }
    }

    /**
     * Chez le serveur, pour un rack.
     *
     * @param <P> de quoi reconnaître un joueur
     */
    public static final class Server<P> {

        private final Map<P, Integer> heard = new HashMap<>();
        private boolean pending;
        private long dueTick;

        /** Un geste est arrivé, accepté ou non : un refus aussi doit être corrigé chez son auteur. */
        public void heard(P player, int number, long tick) {
            heard.put(player, number);
            changed(tick);
        }

        /** Le serveur a changé un réglage de lui-même. */
        public void changed(long tick) {
            if (!pending) {
                pending = true;
                dueTick = tick + SETTLE_TICKS;
            }
        }

        public boolean isDue(long tick) {
            return pending && tick >= dueTick;
        }

        /** @return le numéro à joindre aux réglages envoyés à ce joueur */
        public int lastHeard(P player) {
            return heard.getOrDefault(player, NONE);
        }

        /** Les réglages sont partis. */
        public void sent() {
            pending = false;
            heard.clear();
        }
    }
}
