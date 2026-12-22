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

    static final ModConfigSpec SPEC = BUILDER.build();

    private ServerConfig() {
        // Classe utilitaire : pas d'instance.
    }
}
