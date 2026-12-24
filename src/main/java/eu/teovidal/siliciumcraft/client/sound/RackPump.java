package eu.teovidal.siliciumcraft.client.sound;

import java.util.concurrent.Executor;

import javax.annotation.Nullable;

/**
 * Regarnit un flux sans attendre le jeu, qui ne remplace les tampons finis qu'une fois par tick. Il lui faudrait plus de
 * 100 ms d'avance, qu'on sentirait sous les doigts ; et un affichage figé couperait le son.
 *
 * <p>Le fil de calcul demande, le fil du son du jeu agit : c'est le seul qui touche aux canaux d'OpenAL. Un canal déjà
 * fermé ignore la demande.
 */
final class RackPump {

    /** Temps entre deux demandes : 4 ms, le tiers d'un tampon court. */
    static final long PERIOD_NS = 4_000_000L;

    /**
     * @param soundThread fil du son du jeu
     * @param refill      remplace les tampons finis du canal
     */
    private record Target(Executor soundThread, Runnable refill) {
    }

    @Nullable
    private volatile Target target;
    /** Une demande attend son tour : inutile d'en empiler d'autres si le fil du son est occupé. */
    private volatile boolean asked;
    /** Dernière demande ; n'appartient qu'au fil de calcul. */
    private long lastNs;

    /** Le flux vient de s'ouvrir. Appelée par le fil du son. */
    void connect(Executor soundThread, Runnable refill) {
        target = new Target(soundThread, refill);
    }

    /** Appelée par le fil de calcul, aussi souvent qu'il veut. */
    void ask(long nowNs) {
        Target to = target;
        if (to == null || asked || nowNs - lastNs < PERIOD_NS) {
            return;
        }
        lastNs = nowNs;
        asked = true;
        to.soundThread().execute(() -> {
            asked = false;
            to.refill().run();
        });
    }
}
