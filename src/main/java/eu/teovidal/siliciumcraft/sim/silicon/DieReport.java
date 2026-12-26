package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Ce qu'il faut savoir d'un plan logique pour en faire une puce.
 *
 * @param fingerprint empreinte silicium
 * @param transistors nombre de transistors
 * @param pins        broches du boîtier, alimentation comprise
 * @param density     transistors par unité de surface, rapportés à la logique dessinée par le joueur : 1
 *                    pour un circuit logique, plus pour une matrice mémoire ({@link MacroSpec})
 */
public record DieReport(String fingerprint, int transistors, int pins, int density) {

    /** Circuit logique. */
    public DieReport(String fingerprint, int transistors, int pins) {
        this(fingerprint, transistors, pins, 1);
    }

    /** VCC et masse. */
    private static final int SUPPLY_PINS = 2;
    /** Au-delà, un boîtier DIP ne suffit plus. */
    public static final int MAX_DIP_PINS = 40;
    /** Plus gros boîtier : QFP de 208 broches. */
    public static final int MAX_PINS = 208;
    /** Surface d'un plot de connexion : 200 µm × 200 µm. Elle ne dépend pas du tier. */
    private static final double PAD_CM2 = 4.0e-4;

    /** Surface utile d'un wafer de 100 mm, bord exclu, en cm². */
    private static final double WAFER_CM2 = 70.0;
    /** Une pile d'items : au-delà, le reste du wafer porte des motifs de test. */
    public static final int MAX_DIES = 64;

    private static final Set<String> CMOS_PARTS = Set.of("nmos", "pmos");

    /**
     * @throws ErcException si le plan n'est pas intégrable : sans nom ({@code BAD_NAME}, on ne pourrait pas
     *                      importer sa puce), porte non CMOS ({@code NOT_CMOS}), porte sans
     *                      nomenclature, aucun transistor, ou trop de broches ou de surface
     *                      ({@code DIE_TOO_LARGE})
     */
    public static DieReport of(LogicDesign plan) {
        if (plan.sheet().name().isBlank()) {
            throw refused(ErcIssue.Code.BAD_NAME, "");
        }
        // Une puce posée sur ce plan est gravée à nouveau, avec le reste. Refuse une porte sans nomenclature.
        Map<String, Integer> counts = PartsList.of(plan.withoutSilicon()).discrete().counts();
        Stream.concat(Stream.of(plan.sheet()), plan.chipsInside(plan.sheet()).stream()
                        .flatMap(name -> plan.chip(name).stream()))
                .flatMap(sheet -> sheet.parts().stream()).map(LogicPart::element)
                .filter(LogicElement.Gate.class::isInstance).map(LogicElement.Gate.class::cast)
                .map(LogicElement.Gate::modelId).distinct().flatMap(id -> plan.gateModel(id).stream())
                .filter(model -> !isCmos(model)).findFirst()
                .ifPresent(model -> {
                    throw refused(ErcIssue.Code.NOT_CMOS, model.name());
                });
        // Un quartz reste hors de la puce : son horloge devient une broche.
        int transistors = CMOS_PARTS.stream().mapToInt(kind -> counts.getOrDefault(kind, 0)).sum();
        if (transistors == 0) {
            throw refused(ErcIssue.Code.NOT_CMOS, "");
        }
        int pins = pins(plan);
        if (pins > MAX_PINS) {
            throw refused(ErcIssue.Code.DIE_TOO_LARGE, pins + " > " + MAX_PINS);
        }
        try {
            return new DieReport(Fingerprint.silicon(plan), transistors, pins);
        } catch (IllegalArgumentException brokenHierarchy) {
            throw refused(ErcIssue.Code.BAD_CIRCUIT, "");
        }
    }

    /** @return broches de la puce que serait ce plan : ses ports, bus compris, et l'alimentation */
    public static int pins(LogicDesign plan) {
        return SUPPLY_PINS + BoardPort.of(plan.withSheet(plan.sheet().withClocksAsInputs())).stream()
                .mapToInt(BoardPort::width).sum();
    }

    /**
     * Une porte CMOS a les deux types de transistors, et rien d'autre : une résistance intégrée prendrait
     * la place de dizaines de transistors.
     */
    static boolean isCmos(GateModel model) {
        return model.bom().counts().keySet().equals(CMOS_PARTS);
    }

    private static ErcException refused(ErcIssue.Code code, String detail) {
        return new ErcException(new ErcIssue(code, new GridPoint(0, 0), detail));
    }

    /** @return la surface d'une puce, en cm² */
    public double areaCm2(Lithography tier) {
        return transistors * tier.transistorCm2() / density + pins * PAD_CM2;
    }

    /** @return puces par wafer, de 0 (elle ne tient pas) à {@link #MAX_DIES} */
    public int diesPerWafer(Lithography tier) {
        return (int) Math.min(MAX_DIES, WAFER_CM2 / areaCm2(tier));
    }

    /** @return vrai si un boîtier DIP suffit ; sinon il faut un QFP */
    public boolean fitsDip() {
        return pins <= MAX_DIP_PINS;
    }
}
