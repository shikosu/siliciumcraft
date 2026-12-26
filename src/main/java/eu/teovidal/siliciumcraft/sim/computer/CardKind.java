package eu.teovidal.siliciumcraft.sim.computer;

/** Cartes d'un châssis ({@code docs/08-MONDE.md}), et le nombre de puces que chacune porte. */
public enum CardKind {
    POWER(0),
    CPU(1),
    /** Quatre puces de 8 bits côte à côte : une par octet du bus de 32 bits. */
    RAM(4),
    ROM(4),
    IO(0);

    private final int chips;

    CardKind(int chips) {
        this.chips = chips;
    }

    /** @return puces à monter sur la carte vierge ; 0 pour une carte qui n'en demande pas */
    public int chips() {
        return chips;
    }
}
