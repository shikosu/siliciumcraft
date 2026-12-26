package eu.teovidal.siliciumcraft.sim.silicon;

/** Boîtier d'une puce. Il ne change pas son circuit, seulement la façon de la monter sur une carte. */
public enum ChipPackage {
    /** Deux rangées de pattes traversantes : à la main, ou à la vague. */
    DIP(DieReport.MAX_DIP_PINS),
    /** Boîtier plat, broches sur les quatre côtés : monté en surface par une placeuse. */
    QFP(DieReport.MAX_PINS);

    private final int maxPins;

    ChipPackage(int maxPins) {
        this.maxPins = maxPins;
    }

    public boolean fits(int pins) {
        return pins <= maxPins;
    }

    public boolean isThroughHole() {
        return this == DIP;
    }

    /** @return le plus simple des boîtiers qui conviennent */
    public static ChipPackage simplest(int pins) {
        return DIP.fits(pins) ? DIP : QFP;
    }
}
