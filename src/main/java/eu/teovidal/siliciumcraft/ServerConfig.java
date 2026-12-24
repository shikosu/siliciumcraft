package eu.teovidal.siliciumcraft;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Options réglées par l'administrateur du serveur (ou par le joueur, en solo).
 *
 * <p>Une configuration de type {@code SERVER} est chargée avec le monde, depuis
 * {@code config/siliciumcraft-server.toml} (un fichier du même nom dans le dossier
 * {@code serverconfig} du monde est prioritaire). Elle n'est donc lisible que lorsqu'un
 * monde est ouvert.
 */
public final class ServerConfig {

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Clé de traduction du libellé de l'option. */
    public static final String CABLE_OVERHEAT_KEY = "siliciumcraft.configuration.cableOverheat";

    /** Décision D22 : destruction des câbles par surintensité, activée par défaut. */
    public static final ModConfigSpec.BooleanValue CABLE_OVERHEAT = BUILDER
            .comment("Un câble parcouru par un courant supérieur à son maximum chauffe, puis fond.",
                    "false : aucun câble n'est jamais détruit.")
            .translation(CABLE_OVERHEAT_KEY)
            .define("cableOverheat", true);

    public static final String BOARD_EVENTS_KEY = "siliciumcraft.configuration.boardEventsPerTick";

    /**
     * Une unité est un événement du simulateur, ou une évaluation de porte en surnombre (voir
     * {@code EventSimulator}, « Budget » : un front d'horloge évalue toutes les bascules). Mesures sur un PC de
     * développement (Java 21) : de 0,013 à 0,2 µs par unité, soit 0,3 à 4 ms pour 20 000, sur les 50 ms d'un
     * tick.
     */
    public static final ModConfigSpec.IntValue BOARD_EVENTS_PER_TICK = BUILDER
            .comment("Calcul partagé par toutes les cartes logiques à chaque tick, en événements et",
                    "évaluations de portes.",
                    "Au-delà, les cartes ralentissent au lieu de ralentir le serveur.")
            .translation(BOARD_EVENTS_KEY)
            .defineInRange("boardEventsPerTick", 20_000, 1_000, 1_000_000);

    public static final String COMPUTER_INSTRUCTIONS_KEY = "siliciumcraft.configuration.computerInstructionsPerTick";

    /**
     * Une instruction émulée coûte de 6 à 7 ns (mesuré) : 4 millions font environ 27 ms par tick, sur un fil
     * à part. C'est 80 millions d'instructions par seconde pour tout le serveur.
     */
    public static final ModConfigSpec.IntValue COMPUTER_INSTRUCTIONS_PER_TICK = BUILDER
            .comment("Calcul partagé par tous les ordinateurs à chaque tick, en instructions.",
                    "Au-delà, les programmes ralentissent au lieu de ralentir le serveur.")
            .translation(COMPUTER_INSTRUCTIONS_KEY)
            .defineInRange("computerInstructionsPerTick", 4_000_000, 10_000, 8_000_000);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ServerConfig() {
        // Classe utilitaire : pas d'instance.
    }
}
