package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes de l'industrie : convoyeurs, bras robotisé et boîtier d'apprentissage. */
final class IndustryTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    private static final String BLOCK = "block.siliciumcraft.";
    private static final String MESSAGE = "message.siliciumcraft.";
    private static final String ARM = "screen.siliciumcraft.robotic_arm.";
    private static final String PENDANT = "item.siliciumcraft.teach_pendant";

    static final List<Text> ALL = List.of(
            new Text(BLOCK + "conveyor", "Conveyor", "Convoyeur"),
            new Text(BLOCK + "conveyor_motor", "Conveyor Motor", "Moteur de convoyeur"),
            new Text(BLOCK + "conveyor_sorter", "Conveyor Sorter", "Aiguillage"),
            new Text(BLOCK + "optical_sensor", "Optical Sensor", "Capteur optique"),
            new Text(BLOCK + "robotic_arm", "Robotic Arm", "Bras robotisé"),
            new Text(PENDANT, "Teach Pendant", "Boîtier d'apprentissage"),

            new Text(MESSAGE + "filter.set", "Filter: %s", "Filtre : %s"),
            new Text(MESSAGE + "filter.cleared", "Filter removed", "Filtre retiré"),
            new Text(MESSAGE + "conveyor_motor.running", "Running: %s segments, %s W", "En marche : %s segments, %s W"),
            new Text(MESSAGE + "conveyor_motor.stopped", "Stopped by its signal cable (%s segments)",
                    "Arrêté par son câble de signal (%s segments)"),
            new Text(MESSAGE + "conveyor_motor.no_power", "No power: needs 24 V, %s W",
                    "Pas de courant : il faut 24 V, %s W"),
            new Text(MESSAGE + "conveyor_motor.no_belt", "No conveyor in front of the motor",
                    "Pas de convoyeur devant le moteur"),

            new Text(ARM + "manual", "Manual", "Manuel"),
            new Text(ARM + "remote", "Remote", "Distance"),
            new Text(ARM + "cycle", "Cycle", "Cycle"),
            new Text(ARM + "filter", "Filter: click with an item to pick only that item",
                    "Filtre : cliquez avec un objet pour ne prendre que lui"),
            new Text(ARM + "forget", "Forget this move", "Oublier ce mouvement"),
            new Text(ARM + "how_to_teach",
                    "Use a teach pendant on this arm, then on the block to pick from, then on the block to place into.",
                    "Cliquez sur ce bras avec un boîtier d'apprentissage, puis sur le bloc où prendre, puis sur "
                            + "celui où déposer."),
            new Text(ARM + "status.no_moves", "No move learned", "Aucun mouvement appris"),
            new Text(ARM + "status.ready", "Ready", "Prêt"),
            new Text(ARM + "status.waiting", "Nothing to move", "Rien à déplacer"),
            new Text(ARM + "status.working", "Working", "En mouvement"),
            new Text(ARM + "status.blocked", "No room to place the item", "Plus de place où déposer"),
            new Text(ARM + "status.no_power", "No power: needs 24 V, 60 W", "Pas de courant : il faut 24 V, 60 W"),

            new Text(PENDANT + ".tooltip", "Teaches moves to a robotic arm",
                    "Apprend des mouvements à un bras robotisé"),
            new Text(PENDANT + ".linked", "Arm linked. Now show where to pick.",
                    "Bras relié. Montrez maintenant où prendre."),
            new Text(PENDANT + ".pick", "Pick position learned. Now show where to place.",
                    "Prise apprise. Montrez maintenant où déposer."),
            new Text(PENDANT + ".place", "Move %s learned.", "Mouvement %s appris."),
            new Text(PENDANT + ".no_arm", "First, click on a robotic arm.", "Cliquez d'abord sur un bras robotisé."),
            new Text(PENDANT + ".no_inventory", "The arm cannot use this block: it holds no items.",
                    "Le bras ne peut rien faire de ce bloc : il ne contient pas d'objets."),
            new Text(PENDANT + ".too_far", "Out of reach.", "Hors de portée du bras."),
            new Text(PENDANT + ".same", "Pick and place must be two different blocks.",
                    "La prise et la dépose doivent être deux blocs différents."),
            new Text(PENDANT + ".full", "The arm already knows %s moves: forget one first.",
                    "Le bras connaît déjà %s mouvements : oubliez-en un d'abord."));

    private IndustryTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
