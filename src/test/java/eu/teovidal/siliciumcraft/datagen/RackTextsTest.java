package eu.teovidal.siliciumcraft.datagen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class RackTextsTest {

    private static JsonObject language(String code) throws IOException {
        return JsonParser.parseString(Files.readString(
                Path.of("src/generated/resources/assets/siliciumcraft/lang", code + ".json"))).getAsJsonObject();
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        List<ScreenTexts.Text> texts = new ArrayList<>();
        RackTexts.addAll(texts::add);
        JsonObject english = language("en_us");
        JsonObject french = language("fr_fr");
        var seen = new HashSet<String>();
        for (ScreenTexts.Text text : texts) {
            assertTrue(seen.add(text.key()), "clé en double : " + text.key());
            assertFalse(text.english().isBlank() || text.french().isBlank(), text.key());
            assertEquals(text.english(), english.get(text.key()).getAsString(), "runData à relancer : " + text.key());
            assertEquals(text.french(), french.get(text.key()).getAsString(), "runData à relancer : " + text.key());
        }
    }
}
