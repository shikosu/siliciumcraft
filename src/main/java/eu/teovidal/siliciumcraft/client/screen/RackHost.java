package eu.teovidal.siliciumcraft.client.screen;

import java.util.Optional;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackStatus;

/** Ce que la façade attend de son entourage : le rack, son calcul, le serveur et la souris. */
public interface RackHost {

    /** @return le rack ; vide s'il a disparu */
    Optional<AudioRackView> view();

    /** @return l'état du calcul du son ; vide si ce joueur n'entend pas le rack */
    Optional<RackStatus> sound();

    /** Envoie au serveur un geste déjà appliqué ici. */
    void send(RackEdit edit);

    /** @return vrai si le joueur est encore assez près */
    boolean inReach();

    /** @return vrai si le bouton gauche de la souris est enfoncé */
    boolean mouseHeld();

    boolean windowActive();
}
