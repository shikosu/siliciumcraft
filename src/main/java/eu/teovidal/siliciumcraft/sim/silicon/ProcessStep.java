package eu.teovidal.siliciumcraft.sim.silicon;

/**
 * Une couche d'un procédé CMOS sur wafer P : un masque, une insolation, puis un passage dans la station
 * de procédé.
 */
public enum ProcessStep {
    /** Oxyde épais entre les transistors. */
    ISOLATION(Material.GAS),
    /** Caisson N, où se logeront les PMOS. */
    WELL(Material.N_DOPANT),
    /** Oxyde mince et silicium polycristallin des grilles. */
    GATE(Material.GAS),
    /** Sources et drains des NMOS. */
    N_IMPLANT(Material.N_DOPANT),
    /** Sources et drains des PMOS. */
    P_IMPLANT(Material.P_DOPANT),
    /** Trous vers le silicium, à travers l'isolant. */
    CONTACT(Material.GAS),
    /** Pistes de métal. */
    METAL(Material.METAL),
    /** Trous entre deux niveaux de métal. */
    VIA(Material.GAS);

    /** Ce que consomme la station de procédé pour cette couche. */
    public enum Material {
        GAS, N_DOPANT, P_DOPANT, METAL
    }

    private final Material material;

    ProcessStep(Material material) {
        this.material = material;
    }

    public Material material() {
        return material;
    }
}
