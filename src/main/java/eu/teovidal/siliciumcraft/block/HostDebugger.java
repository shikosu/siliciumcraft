package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.cpu.DebugView;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;

/**
 * Débogueur d'un ordinateur, vu par le terminal. Comme l'écran du terminal, ce qu'on y regarde est commun à
 * tous les joueurs. Comme le reste, ce qu'on demande attend le prochain calcul.
 */
public interface HostDebugger {

    /**
     * @param view   dernière lecture de l'ordinateur
     * @param labels étiquettes des instructions montrées, de leurs cibles et des points d'arrêt
     */
    record Snapshot(DebugView view, List<SymbolTable.Entry> labels, boolean followsPc) {
    }

    /**
     * Pose ou retire un point d'arrêt.
     *
     * @return {@code false} s'il y en a déjà {@code Computer.MAX_BREAKPOINTS} ailleurs
     */
    boolean toggleBreakpoint(int address);

    /** @param address première instruction à montrer ; vide pour suivre {@code pc} */
    void showCode(OptionalInt address);

    void showMemory(int address);

    /** @return l'adresse d'une étiquette du programme, ou d'un nombre hexadécimal */
    OptionalInt resolve(String target);

    /**
     * Demande une lecture au prochain calcul.
     *
     * @return la dernière faite ; vide avant la première, ou si l'ordinateur ne peut pas fonctionner
     */
    Optional<Snapshot> read();
}
