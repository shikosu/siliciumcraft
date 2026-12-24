package eu.teovidal.siliciumcraft.sim.audio.rack;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;

/**
 * Rend leur rythme aux notes venues du réseau. Un paquet arrive avec un retard qui change sans cesse : jouée à
 * l'arrivée, une suite régulière boiterait. Chaque note porte donc sa date, comptée par celui qui l'envoie, et se joue à
 *
 * <pre>
 *   échantillon = date + décalage        décalage : fixé au premier événement, avec 100 ms d'avance
 * </pre>
 *
 * <ul>
 *   <li>En retard malgré l'avance : jouée tout de suite, et le décalage augmente d'autant. Un serveur qui ralentit fait
 *       ralentir la musique, sans la couper.</li>
 *   <li>Trop en avance pendant 2 s, après un retard passager : le décalage diminue d'un vingtième du temps écoulé, donc
 *       la musique presse de 5 %. Repris d'un coup, il collerait les notes en attente les unes aux autres.</li>
 *   <li>À plus de 1 s : l'envoyeur a changé, ou sa date est fausse ; on repart de cet événement.</li>
 * </ul>
 *
 * Tout est en échantillons à {@link ModuleVoice#RATE_HZ}, dates comprises.
 */
final class EventClock {

    /** Avance prise au départ : 100 ms, plus que la gigue d'une bonne liaison augmentée d'un tick. */
    static final int MARGIN_SAMPLES = ModuleVoice.RATE_HZ / 10;
    /** Avance au-delà de laquelle l'écoute est inutilement en retard : 250 ms. */
    static final int LONG_SAMPLES = ModuleVoice.RATE_HZ / 4;
    /** Temps pendant lequel tous les événements doivent être trop en avance avant de corriger : 2 s. */
    static final int PATIENCE_SAMPLES = 2 * ModuleVoice.RATE_HZ;
    /** Au-delà de 1 s d'avance ou de retard, la date ne veut plus rien dire. */
    static final int LOST_SAMPLES = ModuleVoice.RATE_HZ;
    /** Part du temps écoulé qu'on peut rattraper : 1/20, soit 1 s de retard résorbée en 20 s. */
    static final int CATCH_UP_DIVISOR = 20;

    private boolean started;
    private long offset;
    /** Avance de trop, encore à résorber, et date du dernier événement. */
    private long surplus;
    private long lastDate;
    /** Début de la période observée, et la plus petite avance vue depuis. */
    private long watchedFrom;
    private long leastLead;

    /**
     * @param date date de l'événement, par l'horloge de l'envoyeur
     * @param now  prochain échantillon à calculer
     * @return l'échantillon où le jouer, au plus tôt {@code now} ; il ne recule que si on est reparti de cet événement,
     *         ou si sa date recule
     */
    long due(long date, long now) {
        if (surplus > 0 && date > lastDate) {
            long caughtUp = Math.min(surplus, (date - lastDate) / CATCH_UP_DIVISOR);
            offset -= caughtUp;
            surplus -= caughtUp;
        }
        lastDate = date;
        long lead = date + offset - now;
        if (!started || lead > LOST_SAMPLES || lead < -LOST_SAMPLES) {
            started = true;
            offset = now + MARGIN_SAMPLES - date;
            lead = MARGIN_SAMPLES;
            surplus = 0;
            watch(now);
        } else if (lead < 0) {
            offset -= lead;
            lead = 0;
            surplus = 0;
            watch(now);
        }
        leastLead = Math.min(leastLead, lead);
        if (now - watchedFrom >= PATIENCE_SAMPLES) {
            if (leastLead > LONG_SAMPLES) {
                surplus = leastLead - MARGIN_SAMPLES;
            }
            watch(now);
        }
        return date + offset;
    }

    private void watch(long now) {
        watchedFrom = now;
        leastLead = Long.MAX_VALUE;
    }
}
