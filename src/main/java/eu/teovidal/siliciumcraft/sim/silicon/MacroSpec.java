package eu.teovidal.siliciumcraft.sim.silicon;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTiming;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;

/**
 * Description d'une puce à structure régulière : sa capacité, sa vitesse et son encombrement pour chaque
 * finesse de gravure. Une mémoire ne dépend que du tier ; le processeur garde en plus les performances des
 * portes du joueur qui en a tiré le plan.
 *
 * <pre>
 *                 T1          T2          T3
 *   RAM        1 Kio       8 Kio      64 Kio      200 / 70 / 10 ns       6 transistors par bit
 *   ROM        4 Kio      32 Kio     256 Kio      450 / 150 / 45 ns      1 transistor par bit
 *   CPU             30 000 transistors, 4 cycles par instruction
 * </pre>
 *
 * Les temps d'accès sont ceux de composants réels (SRAM 2114 et 6116, EPROM 2732 et 27C256). Les 30 000
 * transistors sont l'ordre de grandeur du premier ARM (25 000), un processeur 32 bits réel : avec 60 000,
 * une puce T1 occuperait 6 cm² et presque aucune ne serait bonne.
 *
 * @param kind         sorte de puce
 * @param gateDelayPs  t_pd de la porte NAND du joueur, en picosecondes ; 0 si la puce n'est pas un processeur
 * @param registerPs   t_clk→q + t_setup de sa bascule D, en picosecondes ; 0 sinon
 * @param gateEnergyAj énergie d'une commutation de sa porte NAND, en attojoules (10⁻¹⁸ J) ; 0 sinon.
 *                     Des entiers : deux puces du même plan doivent être égales pour s'empiler
 */
public record MacroSpec(MacroKind kind, long gateDelayPs, long registerPs, long gateEnergyAj) {

    /** Plus grand temps accepté, en picosecondes (1 s) : les calculs de période tiennent dans un long. */
    private static final long MAX_TIME_PS = 1_000_000_000_000L;
    /** Plus grande énergie acceptée, en attojoules (1 µJ). */
    private static final long MAX_ENERGY_AJ = 1_000_000_000_000L;

    /** Capacité d'une puce, en octets, par tier. */
    private static final int[] RAM_BYTES = {1 << 10, 8 << 10, 64 << 10};
    private static final int[] ROM_BYTES = {4 << 10, 32 << 10, 256 << 10};
    /** Temps d'accès, en picosecondes, par tier. */
    private static final long[] RAM_ACCESS_PS = {200_000, 70_000, 10_000};
    private static final long[] ROM_ACCESS_PS = {450_000, 150_000, 45_000};
    /** Case SRAM à six transistors ; une case d'EPROM n'en a qu'un. */
    private static final int RAM_TRANSISTORS_PER_BIT = 6;
    private static final int ROM_TRANSISTORS_PER_BIT = 1;
    /** Une matrice mémoire est dessinée une fois et répétée : 4 fois plus dense que la logique. */
    private static final int MEMORY_DENSITY = 4;
    public static final int CPU_TRANSISTORS = 30_000;
    /** Cycles par instruction du processeur de référence, multicycle. */
    public static final int CPU_CYCLES_PER_INSTRUCTION = 4;

    /** Ordre de grandeur des schémas équivalents des fiches µA7805 et LM321. */
    private static final int REGULATOR_TRANSISTORS = 20;
    private static final int OP_AMP_TRANSISTORS = 25;
    /** Ordre de grandeur d'un TL071, paire d'entrée à JFET comprise, et d'une moitié de LM13700. */
    private static final int AUDIO_OP_AMP_TRANSISTORS = 17;
    private static final int OTA_TRANSISTORS = 15;
    /** Entrée, commun, sortie. */
    private static final int REGULATOR_PINS = 3;
    /** Deux entrées, une sortie, deux alimentations. */
    private static final int OP_AMP_PINS = 5;
    /** Deux entrées, courant de commande, sortie, deux alimentations. */
    private static final int OTA_PINS = 6;

    private static final int DATA_PINS = 8;
    /** VCC et masse. */
    private static final int SUPPLY_PINS = 2;
    /** CS, OE et WE pour une RAM ; CS et OE pour une ROM. */
    private static final int RAM_CONTROL_PINS = 3;
    private static final int ROM_CONTROL_PINS = 2;
    /** Deux bus d'adresses et trois de données de 32 bits, WE, 4 validations d'octet, CLK et RESET. */
    private static final int CPU_PINS = 5 * 32 + 1 + 4 + 2 + SUPPLY_PINS;

    /** Portes traversées en série entre deux bascules dans le processeur : un additionneur à retenue rapide. */
    private static final int CPU_PATH_GATES = 40;
    /** Portes entre une bascule et une mémoire, aller et retour. */
    private static final int MEMORY_PATH_GATES = 8;
    /** Transistors d'une porte NAND CMOS à deux entrées. */
    private static final int TRANSISTORS_PER_GATE = 4;
    /** Part des portes qui commutent à chaque cycle : taux d'activité usuel d'une logique synchrone. */
    private static final double ACTIVITY = 0.1;
    /** Consommation d'un processeur et de sa carte horloge arrêtée, en watts (valeur de jeu). */
    private static final double CPU_STATIC_W = 0.25;
    private static final double JOULES_PER_AJ = 1.0e-18;

    public MacroSpec {
        Objects.requireNonNull(kind, "kind");
        boolean cpu = kind == MacroKind.CPU;
        if (cpu ? gateDelayPs < 1 || gateDelayPs > MAX_TIME_PS || registerPs < 0 || registerPs > MAX_TIME_PS
                || gateEnergyAj < 0 || gateEnergyAj > MAX_ENERGY_AJ
                : gateDelayPs != 0 || registerPs != 0 || gateEnergyAj != 0) {
            throw new IllegalArgumentException("Puce impossible : " + kind);
        }
    }

    /** @return le plan d'une puce dont tout est fixé d'avance : mémoire ou circuit analogique, pas le processeur */
    public static MacroSpec fixed(MacroKind kind) {
        return new MacroSpec(kind, 0, 0, 0);
    }

    /** @return le plan d'une mémoire ({@link MacroKind#RAM} ou {@link MacroKind#ROM}) */
    public static MacroSpec memory(MacroKind kind) {
        return fixed(kind);
    }

    public static MacroSpec cpu(long gateDelayPs, long registerPs, long gateEnergyAj) {
        return new MacroSpec(MacroKind.CPU, gateDelayPs, registerPs, gateEnergyAj);
    }

    /** @return la capacité d'une puce mémoire, en octets ; 0 pour une autre puce */
    public int bytes(Lithography tier) {
        return switch (kind) {
            case RAM -> RAM_BYTES[tier.ordinal()];
            case ROM -> ROM_BYTES[tier.ordinal()];
            case CPU, REGULATOR, OP_AMP, OP_AMP_AUDIO, OTA -> 0;
        };
    }

    /** @return le temps d'accès d'une puce mémoire, en picosecondes ; 0 pour une autre puce */
    public long accessPs(Lithography tier) {
        return switch (kind) {
            case RAM -> RAM_ACCESS_PS[tier.ordinal()];
            case ROM -> ROM_ACCESS_PS[tier.ordinal()];
            case CPU, REGULATOR, OP_AMP, OP_AMP_AUDIO, OTA -> 0;
        };
    }

    public int transistors(Lithography tier) {
        return switch (kind) {
            case RAM -> bytes(tier) * Byte.SIZE * RAM_TRANSISTORS_PER_BIT;
            case ROM -> bytes(tier) * Byte.SIZE * ROM_TRANSISTORS_PER_BIT;
            case CPU -> CPU_TRANSISTORS;
            case REGULATOR -> REGULATOR_TRANSISTORS;
            case OP_AMP -> OP_AMP_TRANSISTORS;
            case OP_AMP_AUDIO -> AUDIO_OP_AMP_TRANSISTORS;
            case OTA -> OTA_TRANSISTORS;
        };
    }

    /** @return les broches du boîtier, alimentation comprise */
    public int pins(Lithography tier) {
        int addressPins = Integer.numberOfTrailingZeros(bytes(tier)); // ne sert qu'aux mémoires
        return switch (kind) {
            case RAM -> addressPins + DATA_PINS + RAM_CONTROL_PINS + SUPPLY_PINS;
            case ROM -> addressPins + DATA_PINS + ROM_CONTROL_PINS + SUPPLY_PINS;
            case CPU -> CPU_PINS;
            case REGULATOR -> REGULATOR_PINS;
            case OP_AMP, OP_AMP_AUDIO -> OP_AMP_PINS;
            case OTA -> OTA_PINS;
        };
    }

    /** @return ce qu'il faut savoir pour graver cette puce à ce tier */
    public DieReport die(Lithography tier) {
        return new DieReport(fingerprint(), transistors(tier), pins(tier),
                kind == MacroKind.RAM || kind == MacroKind.ROM ? MEMORY_DENSITY : 1);
    }

    /**
     * Performances du processeur gravé. Les chemins sont ceux d'une machine à plusieurs cycles : l'instruction
     * et la donnée ne sont pas lues pendant le même cycle.
     *
     * @throws IllegalStateException si cette puce n'est pas un processeur
     */
    public CpuSpec cpu(Lithography tier) {
        if (kind != MacroKind.CPU) {
            throw new IllegalStateException(kind + " n'est pas un processeur");
        }
        double faster = tier.scale().delay();
        long core = scaled(registerPs + CPU_PATH_GATES * gateDelayPs, faster);
        long viaMemory = scaled(registerPs + MEMORY_PATH_GATES * gateDelayPs, faster);
        double switching = (double) CPU_TRANSISTORS / TRANSISTORS_PER_GATE * ACTIVITY;
        double energyJ = Math.min(0.5, switching * gateEnergyAj * JOULES_PER_AJ * tier.scale().energy());
        return new CpuSpec("RV32I " + tier.name(), new CpuTiming(core, viaMemory, viaMemory, CpuTiming.NONE),
                CycleCosts.uniform(CPU_CYCLES_PER_INSTRUCTION), energyJ, CPU_STATIC_W);
    }

    private static long scaled(long ps, double factor) {
        return Math.max(1, Math.round(ps * factor));
    }

    /**
     * @return l'empreinte du plan, qui identifie les puces comme celle d'un circuit logique
     *         ({@link ChipKey}) ; le préfixe la distingue de tout circuit
     */
    public String fingerprint() {
        String text = "macro " + kind.name() + " " + gateDelayPs + " " + registerPs + " " + gateEnergyAj;
        return RomImage.sha256(text.getBytes(StandardCharsets.UTF_8));
    }
}
