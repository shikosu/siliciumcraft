package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.FeToGridConverterBlock;
import eu.teovidal.siliciumcraft.item.MultimeterItem;
import eu.teovidal.siliciumcraft.registry.ModCreativeTabs;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * Traductions. Une seule table donne les deux langues côte à côte, donc un texte ne peut pas
 * être ajouté dans l'une et oublié dans l'autre. Le générateur est lancé une fois par langue.
 */
class ModLanguageProvider extends LanguageProvider {

    static final String ENGLISH = "en_us";
    static final String FRENCH = "fr_fr";

    private final boolean french;

    ModLanguageProvider(PackOutput output, String language) {
        super(output, SiliciumCraft.MODID, language);
        this.french = FRENCH.equals(language);
    }

    @Override
    protected void addTranslations() {
        // L'item d'un bloc partage la clé de traduction de son bloc : une ligne suffit pour les deux.
        text(ModItems.HAND_CRANK_DYNAMO.get().getDescriptionId(), "Hand-Crank Dynamo", "Dynamo à manivelle");
        text(ModItems.COPPER_CABLE.get().getDescriptionId(), "Copper Cable", "Câble de cuivre");
        text(ModItems.LAMP.get().getDescriptionId(), "Lamp", "Lampe");
        text(ModItems.FE_TO_GRID_CONVERTER.get().getDescriptionId(),
                "FE to Grid Converter", "Convertisseur FE → réseau");
        text(ModItems.GRID_TO_FE_CONVERTER.get().getDescriptionId(),
                "Grid to FE Converter", "Convertisseur réseau → FE");

        text(ModItems.COPPER_WIRE.get().getDescriptionId(), "Copper Wire", "Fil de cuivre");
        text(ModItems.RESISTOR.get().getDescriptionId(), "Resistor", "Résistance");
        text(ModItems.BATTERY.get().getDescriptionId(), "Battery", "Pile");
        text(ModItems.MULTIMETER.get().getDescriptionId(), "Multimeter", "Multimètre");

        text(ModCreativeTabs.MAIN_TITLE_KEY, "SiliciumCraft", "SiliciumCraft");
        text(MultimeterItem.READING_KEY, "U = %s  |  I = %s  |  P = %s", "U = %s  |  I = %s  |  P = %s");
        text(FeToGridConverterBlock.SETPOINT_KEY, "Voltage setpoint: %s V", "Consigne de tension : %s V");
        text(ServerConfig.CABLE_OVERHEAT_KEY, "Cables melt when overloaded", "Les câbles fondent en surintensité");
    }

    private void text(String key, String englishText, String frenchText) {
        add(key, french ? frenchText : englishText);
    }
}
