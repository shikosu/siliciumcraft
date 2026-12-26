package eu.teovidal.siliciumcraft.sim.audio.example;

import java.util.Locale;
import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Montages d'exemple que l'éditeur propose sur une feuille audio vide, du plus simple au plus long. Ce sont de simples
 * dessins : le joueur doit encore fournir les composants, passer le banc et fabriquer la carte.
 */
public enum ModuleExample {

    RELAXATION(ModuleDrawings::relaxationOscillator),
    VCO(ModuleDrawings::vco),
    VCF(ModuleDrawings::vcf),
    VCF_RESONANT(ModuleDrawings::resonantVcf),
    VCF_JFET(ModuleDrawings::jfetVcf),
    VCA(ModuleDrawings::vca),
    ATTACK_RELEASE(ModuleDrawings::attackRelease),
    ADSR(ModuleDrawings::adsr),
    CONVERTER(ModuleDrawings::converter);

    private final SchematicDesign design;

    ModuleExample(Supplier<SchematicDesign> drawing) {
        this.design = drawing.get();
    }

    /** @return le schéma, sans nom */
    public SchematicDesign design() {
        return design;
    }

    /** @return la fin de ses clés de traduction */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
