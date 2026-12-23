package eu.teovidal.siliciumcraft.fabrication;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.world.item.ItemStack;

/** Réponse d'un {@link MachineProcess} : la machine est arrêtée, ou elle travaille. */
public sealed interface Attempt {

    /** @return le travail auquel se rapporte l'avancement : s'il change, la machine repart de zéro */
    String job();

    /**
     * La machine ne peut pas travailler.
     *
     * @param status  ce qu'affiche l'écran
     * @param job     travail dont l'avancement est gardé ; vide pour l'abandonner
     * @param refusal défaut du plan, avec l'état {@link MachineStatus#REFUSED}
     */
    record Stopped(MachineStatus status, String job, @Nullable ErcIssue.Code refusal) implements Attempt {
    }

    /**
     * La machine peut travailler.
     *
     * @param job     empreinte du plan ou description de l'opération ; vide si une seule est possible
     * @param ticks   durée à puissance nominale, en ticks
     * @param largest place à prévoir dans chaque emplacement de sortie, dans l'ordre
     * @param outcome ce qui est consommé et ce qui sort ; demandé une seule fois, à la fin
     */
    record Run(String job, double ticks, List<ItemStack> largest, Supplier<Outcome> outcome) implements Attempt {
    }

    /**
     * Fin d'une opération.
     *
     * @param uses    unités consommées, par emplacement
     * @param results ce qui sort, dans l'ordre des emplacements de sortie
     */
    record Outcome(Map<Integer, Integer> uses, List<ItemStack> results) {
    }

    /** Arrêt qui abandonne le travail en cours. */
    static Stopped stopped(MachineStatus status) {
        return new Stopped(status, "", null);
    }

    /** Arrêt provisoire : l'avancement est gardé. */
    static Stopped waiting(MachineStatus status, String job) {
        return new Stopped(status, job, null);
    }

    static Stopped refused(String job, ErcIssue.Code refusal) {
        return new Stopped(MachineStatus.REFUSED, job, refusal);
    }

    /** Opération au résultat et à la consommation connus d'avance. */
    static Run run(String job, double ticks, Map<Integer, Integer> uses, ItemStack result) {
        return new Run(job, ticks, List.of(result), () -> new Outcome(uses, List.of(result)));
    }
}
