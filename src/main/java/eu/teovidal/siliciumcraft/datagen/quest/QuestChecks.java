package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fautes d'écriture du livre, trouvées avant de produire les fichiers. */
final class QuestChecks {

    /** Au-delà, une quête ne tient plus sur l'écran : la couper en deux. */
    private static final int MAX_TEXT = 900;
    /** Distance minimale entre deux quêtes d'une même carte, en cases. */
    private static final double MIN_GAP = 1.0;

    private QuestChecks() {
        // Classe utilitaire : pas d'instance.
    }

    static void check(List<Chapter> chapters, Set<String> advancements) {
        Map<String, Quest> quests = new HashMap<>();
        Map<String, List<String>> before = new HashMap<>();
        for (Chapter chapter : chapters) {
            for (Quest quest : chapter.quests()) {
                String name = chapter.name() + "." + quest.name;
                require(quests.put(name, quest) == null, name, "nom déjà pris");
                before.put(name, quest.after.stream()
                        .map(other -> QuestBookProvider.fullName(chapter, other)).toList());
                checkText(name, quest);
                require(!quest.tasks.isEmpty(), name, "aucune tâche");
                for (Task task : quest.tasks) {
                    require(!(task instanceof Task.Achieve achieve) || advancements.contains(achieve.advancement()),
                            name, "progrès inconnu : " + task);
                }
                for (Quest other : chapter.quests()) {
                    require(other == quest || Math.hypot(other.x - quest.x, other.y - quest.y) >= MIN_GAP,
                            name, "trop près de " + other.name);
                }
            }
        }
        for (Chapter chapter : chapters) {
            for (Quest quest : chapter.quests()) {
                String name = chapter.name() + "." + quest.name;
                for (String other : before.get(name)) {
                    require(quests.containsKey(other), name, "avant : " + other);
                    require(quest.role == Quest.Role.DETOUR || quests.get(other).role != Quest.Role.DETOUR,
                            name, "le chemin passe par un détour : " + other);
                }
                quest.links.forEach(link -> require(quests.containsKey(QuestBookProvider.fullName(chapter, link)),
                        name, "lien : " + link));
            }
        }
        Set<String> done = new HashSet<>();
        quests.keySet().forEach(name -> visit(name, before, new HashSet<>(), done));
    }

    private static void checkText(String name, Quest quest) {
        for (String text : List.of(quest.title.english(), quest.title.french(), quest.text.english(),
                quest.text.french())) {
            require(!text.isBlank(), name, "texte vide");
            // Ces signes sont des commandes de mise en forme pour FTB Quests.
            require(text.chars().noneMatch(sign -> "&{}[]§".indexOf(sign) >= 0), name, "signe réservé : " + text);
            require(text.length() <= MAX_TEXT, name, "texte trop long : " + text.length());
        }
    }

    /** Parcours en profondeur : retrouver une quête sur son propre chemin est une boucle. */
    private static void visit(String name, Map<String, List<String>> before, Set<String> path, Set<String> done) {
        require(path.add(name), name, "s'attend elle-même");
        if (!done.contains(name)) {
            before.get(name).forEach(other -> visit(other, before, path, done));
            done.add(name);
        }
        path.remove(name);
    }

    private static void require(boolean condition, String quest, String problem) {
        if (!condition) {
            throw new IllegalStateException("Quête " + quest + " : " + problem);
        }
    }
}
