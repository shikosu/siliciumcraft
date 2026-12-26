package eu.teovidal.siliciumcraft.design;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * Où en est un wafer.
 *
 * @param masks     jeu de masques de sa première insolation ; vide pour un wafer neuf
 * @param stepsDone couches terminées
 * @param exposed   vrai si la couche suivante est insolée, mais pas encore passée en station de procédé
 * @param defects   défauts accumulés, en centièmes de défaut par cm²
 */
public record WaferState(Optional<MaskSet> masks, int stepsDone, boolean exposed, int defects) {

    public WaferState {
        int steps = masks.map(set -> set.tier().steps().size()).orElse(0);
        if (stepsDone < 0 || stepsDone > steps || exposed && stepsDone == steps || defects < 0) {
            throw new IllegalArgumentException("Wafer impossible : " + stepsDone + " couches sur " + steps
                    + ", " + defects + " défauts");
        }
    }

    public static WaferState blank(int defects) {
        return new WaferState(Optional.empty(), 0, false, defects);
    }

    /** @return vrai si toutes les couches sont faites */
    public boolean isFinished() {
        return masks.isPresent() && stepsDone == masks.get().tier().steps().size();
    }

    /** @return le tier de gravure, une fois le wafer entamé */
    public Optional<Lithography> tier() {
        return masks.map(MaskSet::tier);
    }
}
