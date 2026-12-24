package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import net.minecraft.core.BlockPos;

/**
 * Ce qu'un client lit d'un rack posé : la façade, le rendu et le son passent par ici, jamais par la
 * {@code BlockEntity} elle-même. Toutes les méthodes s'appellent depuis le fil du jeu.
 */
public interface AudioRackView {

    /** @return modules et réglages ; un nouvel objet à chaque changement, donc comparable avec {@code ==} */
    RackState state();

    /** @return vrai si le rack joue : tension suffisante, et modules sous la limite des rails */
    boolean isPlaying();

    /** @return les haut-parleurs reliés à ce rack, du premier branché au dernier */
    List<BlockPos> speakers();

    /** @return ce que le rack reçoit en ce moment : le mot de son bus et la touche de son clavier */
    RackSignals signals();

    /** Remplace ce que le rack reçoit. Le son, lui, suit par {@code RackSoundscape}, à la date de chaque note. */
    void receive(RackSignals signals);

    /** @return le bloc clavier relié à ce rack */
    Optional<BlockPos> keyboard();

    /** Applique un geste tout de suite, sans attendre la réponse du serveur. Un geste impossible est ignoré. */
    void apply(RackEdit edit);
}
