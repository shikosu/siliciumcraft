package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Met un texte au format de FTB Quests : une chaîne par paragraphe, où {@code &a} passe au vert ; une chaîne entre
 * crochets est un texte JSON de Minecraft, qui sait afficher une touche ou porter un lien.
 */
final class QuestText {

    /** Dans un texte, remplacé par la touche que le joueur a réglée pour ouvrir un tutoriel. */
    static final String TUTORIAL_KEY = "<tutorial>";

    /** Un lien vers une autre quête du livre. */
    record Link(String title, String id) {
    }

    private static final String TIP = "&a";
    private static final String DANGER = "&c";
    private static final String NEXT = "&6";
    private static final String SOCKET = "&b";
    /** Clé de la touche, déclarée par Ponder. */
    private static final String TUTORIAL_BINDING = "key.ponder.ponder";

    private QuestText() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param socket prise de la machine, écrite après le premier paragraphe ; vide s'il n'y en a pas */
    static List<String> lines(String text, String socket, List<Link> links) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.strip().split("\\n\\s*\\n")) {
            if (!lines.isEmpty()) {
                lines.add("");
            }
            lines.add(paragraph(paragraph.strip().replaceAll("\\s*\\n\\s*", " ")));
            if (lines.size() == 1 && !socket.isEmpty()) {
                lines.add("");
                lines.add(SOCKET + socket);
            }
        }
        if (!links.isEmpty()) {
            lines.add("");
            links.forEach(link -> lines.add(link(link)));
        }
        return lines;
    }

    private static String paragraph(String text) {
        int key = text.indexOf(TUTORIAL_KEY);
        if (key >= 0) {
            JsonObject binding = new JsonObject();
            binding.addProperty("keybind", TUTORIAL_BINDING);
            binding.addProperty("color", "gold");
            JsonArray parts = new JsonArray();
            parts.add(text.substring(0, key));
            parts.add(binding);
            parts.add(text.substring(key + TUTORIAL_KEY.length()));
            return json(parts);
        }
        return switch (text.charAt(0)) {
            case '+' -> TIP + text.substring(1).strip();
            case '!' -> DANGER + text.substring(1).strip();
            case '>' -> NEXT + text.substring(1).strip();
            default -> text;
        };
    }

    private static String link(Link link) {
        JsonObject click = new JsonObject();
        click.addProperty("action", "change_page"); // FTB Quests ouvre alors la quête de cet identifiant
        click.addProperty("value", link.id());
        JsonObject part = new JsonObject();
        part.addProperty("text", "» " + link.title());
        part.addProperty("color", "gold");
        part.addProperty("underlined", true);
        part.add("clickEvent", click);
        JsonArray parts = new JsonArray();
        parts.add("");
        parts.add(part);
        return json(parts);
    }

    /**
     * Une ligne JSON contient des guillemets : Minecraft l'écrit donc entre apostrophes, et note {@code \'} celles du
     * texte. FTB Library ne connaît pas cette forme et les perd. L'écriture JSON d'une apostrophe évite le problème.
     */
    private static String json(JsonArray parts) {
        return parts.toString().replace("'", "\\u0027");
    }
}
