package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.block.MachineStatus;

/** Four à diffusion et chaîne du silicium ({@code docs/07-FABRICATION.md}). */
public final class SiliconProcesses {

    private SiliconProcesses() {
        // Classe utilitaire : pas d'instance.
    }

    public static Attempt diffuse(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt melt(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt pull(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt saw(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt expose(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt process(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }

    public static Attempt test(MachineView machine) {
        return Attempt.stopped(MachineStatus.IDLE);
    }
}
