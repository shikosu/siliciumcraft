package eu.teovidal.siliciumcraft.sim.computer;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.cpu.ComputerSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;

/** Ce que font ensemble les cartes d'un châssis. L'alimentation et le processeur sont le minimum. */
public final class ComputerAssembler {

    /** Pourquoi l'ordinateur ne peut pas démarrer. */
    public enum Issue {
        NO_POWER_CARD,
        NO_CPU_CARD,
        /** Deux cartes de la même sorte. */
        DUPLICATE_CARD,
        /** Carte processeur sans puce, ou avec une puce qui n'en est pas un. */
        EMPTY_CPU_CARD,
        /** Puce logique du joueur que le banc de certification n'a pas validée. */
        NOT_CERTIFIED,
        /** Il faut quatre puces RAM identiques. */
        BAD_RAM_CARD,
        BAD_ROM_CARD
    }

    /**
     * Résultat de l'assemblage.
     *
     * @param issues      défauts, dans l'ordre de {@link Issue} ; vide si l'ordinateur peut démarrer
     * @param cpu         processeur, s'il y en a un utilisable
     * @param romBytes    capacité de la mémoire morte, en octets
     * @param ramBytes    capacité de la mémoire vive, en octets
     * @param romAccessPs temps d'accès de la mémoire morte, en picosecondes
     * @param ramAccessPs temps d'accès de la mémoire vive, en picosecondes
     * @param io          vrai avec une carte d'entrées-sorties
     */
    public record Assembly(List<Issue> issues, Optional<CpuSpec> cpu, int romBytes, int ramBytes,
                           long romAccessPs, long ramAccessPs, boolean io) {

        public Assembly {
            issues = List.copyOf(issues);
        }

        public boolean ready() {
            return issues.isEmpty() && cpu.isPresent();
        }

        /** @return la fréquence d'horloge, en hertz ; 0 sans processeur */
        public double frequencyHz() {
            return cpu.map(spec -> 1.0e12 / spec.timing().periodPs(romAccessPs, ramAccessPs)).orElse(0.0);
        }

        /**
         * @param rom programme, pas plus gros que {@link #romBytes}
         * @throws java.util.NoSuchElementException sans processeur
         */
        public ComputerSpec spec(RomImage rom) {
            return new ComputerSpec(cpu.orElseThrow(), rom, romBytes, ramBytes, romAccessPs, ramAccessPs, io);
        }
    }

    private ComputerAssembler() {
        // Classe utilitaire : pas d'instance.
    }

    public static Assembly assemble(List<CardContent> cards, CertificateLookup certificates) {
        Set<Issue> issues = EnumSet.noneOf(Issue.class);
        Set<CardKind> present = EnumSet.noneOf(CardKind.class);
        Optional<CpuSpec> cpu = Optional.empty();
        int romBytes = 0;
        int ramBytes = 0;
        long romAccessPs = 0;
        long ramAccessPs = 0;
        for (CardContent card : cards) {
            if (!present.add(card.kind())) {
                issues.add(Issue.DUPLICATE_CARD);
                continue;
            }
            switch (card.kind()) {
                case POWER, IO -> { }
                case CPU -> {
                    Optional<CardChip> chip = card.chips().size() == 1
                            ? Optional.of(card.chips().getFirst()) : Optional.empty();
                    if (chip.isEmpty() || chip.get().macro().filter(macro -> macro.kind() != MacroKind.CPU).isPresent()) {
                        issues.add(Issue.EMPTY_CPU_CARD);
                    } else {
                        CardChip found = chip.get();
                        cpu = found.macro().map(macro -> macro.cpu(found.key().tier()))
                                .or(() -> certificates.find(found.key()));
                        if (cpu.isEmpty()) {
                            issues.add(Issue.NOT_CERTIFIED);
                        }
                    }
                }
                case RAM -> {
                    if (memoryBytes(card) == 0) {
                        issues.add(Issue.BAD_RAM_CARD);
                    } else {
                        ramBytes = memoryBytes(card);
                        ramAccessPs = accessPs(card);
                    }
                }
                case ROM -> {
                    if (memoryBytes(card) == 0) {
                        issues.add(Issue.BAD_ROM_CARD);
                    } else {
                        romBytes = memoryBytes(card);
                        romAccessPs = accessPs(card);
                    }
                }
            }
        }
        if (!present.contains(CardKind.POWER)) {
            issues.add(Issue.NO_POWER_CARD);
        }
        if (!present.contains(CardKind.CPU)) {
            issues.add(Issue.NO_CPU_CARD);
        }
        return new Assembly(new ArrayList<>(issues), cpu, romBytes, ramBytes, romAccessPs, ramAccessPs,
                present.contains(CardKind.IO));
    }

    /**
     * @return la capacité d'une carte mémoire, en octets ; 0 si ce n'est pas une carte mémoire ou si elle n'a
     *         pas ses quatre puces identiques de la bonne sorte
     */
    public static int memoryBytes(CardContent card) {
        MacroKind expected = switch (card.kind()) {
            case RAM -> MacroKind.RAM;
            case ROM -> MacroKind.ROM;
            case POWER, CPU, IO -> null;
        };
        if (expected == null || card.chips().size() != card.kind().chips()
                || card.chips().stream().distinct().count() != 1
                || card.chips().getFirst().macro().map(MacroSpec::kind).orElse(null) != expected) {
            return 0;
        }
        CardChip chip = card.chips().getFirst();
        return card.chips().size() * chip.macro().orElseThrow().bytes(chip.key().tier());
    }

    private static long accessPs(CardContent card) {
        CardChip chip = card.chips().getFirst();
        return chip.macro().orElseThrow().accessPs(chip.key().tier());
    }
}
