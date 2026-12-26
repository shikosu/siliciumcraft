package eu.teovidal.siliciumcraft.sim.cpu.asm;

import java.util.List;
import java.util.Map;

/**
 * Résultat d'un assemblage.
 *
 * @param image   contenu de la ROM à partir de l'adresse 0 ({@code .text} puis {@code .rodata}) ; vide s'il
 *                y a des erreurs
 * @param errors  erreurs triées par ligne puis colonne, {@link Assembler#MAX_ERRORS} au plus
 * @param symbols adresses des étiquettes et valeurs des constantes (hors étiquettes numériques) ; vide s'il
 *                y a des erreurs
 * @param labels  adresses des seules étiquettes, sans les constantes : ce que montre le débogueur
 */
public record AsmResult(byte[] image, List<AsmError> errors, Map<String, Integer> symbols,
                        Map<String, Integer> labels) {

    public AsmResult {
        image = image.clone();
        errors = List.copyOf(errors);
        symbols = Map.copyOf(symbols);
        labels = Map.copyOf(labels);
    }

    /** @return une copie de l'image */
    @Override
    public byte[] image() {
        return image.clone();
    }
}
