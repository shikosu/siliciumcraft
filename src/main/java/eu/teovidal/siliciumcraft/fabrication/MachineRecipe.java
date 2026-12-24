package eu.teovidal.siliciumcraft.fabrication;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.MachineKind;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Une fabrication de machine, telle qu'on la montre au joueur dans un livre de recettes (JEI). Ce n'est pas
 * elle que la machine suit : son vrai procédé reste {@link MachineProcess}, et {@link MachineRecipes} le fait
 * tourner pour remplir cette fiche.
 *
 * @param name    identifiant unique, par exemple {@code coil_winder/relay}
 * @param inputs  un élément par emplacement de la machine, dans le même ordre ; {@link #input} pour les lire
 * @param results ce qui sort, dans l'ordre des emplacements de sortie
 * @param ticks   durée à puissance nominale, en ticks
 * @param atLeast vrai si cette durée est un minimum, qui augmente avec la taille du plan
 * @param note    précision à lire sous la recette
 */
public record MachineRecipe(String name, MachineKind kind, List<Input> inputs, List<ItemStack> results,
                            double ticks, boolean atLeast, Optional<Component> note) {

    /**
     * Contenu d'un emplacement.
     *
     * @param choices piles possibles, au choix, avec la quantité consommée ; vide si rien n'est demandé
     * @param kept    vrai si la machine s'en sert sans le consommer (un plan, un jeu de masques)
     */
    public record Input(List<ItemStack> choices, boolean kept) {

        public static final Input EMPTY = new Input(List.of(), false);

        public Input {
            choices = List.copyOf(choices);
        }

        public boolean isEmpty() {
            return choices.isEmpty();
        }
    }

    public MachineRecipe {
        inputs = List.copyOf(inputs);
        results = List.copyOf(results);
    }

    /** @return ce que demande cet emplacement ; {@link Input#EMPTY} s'il reste vide */
    public Input input(int slot) {
        return slot < inputs.size() ? inputs.get(slot) : Input.EMPTY;
    }

    public MachineRecipe withNote(Component text) {
        return new MachineRecipe(name, kind, inputs, results, ticks, atLeast, Optional.of(text));
    }
}
