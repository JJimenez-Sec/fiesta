package fiestaparty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextsAndSettingsTest {

    private static final Pattern HOLE = Pattern.compile("<(player|players|points|round|total|game|how|seconds|pos|count|max|min)>");

    private static Set<String> holes(String text) {
        Set<String> found = new TreeSet<>();
        Matcher m = HOLE.matcher(text);
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }

    @Test
    void bothLanguagesHaveTheSameTextsWithTheSameHoles() throws IOException {
        Lang lang = new Lang(null, "auto");
        Map<String, String> en = lang.all("en");
        Map<String, String> es = lang.all("es");
        assertEquals(new TreeSet<>(en.keySet()), new TreeSet<>(es.keySet()));
        en.forEach((k, v) -> assertEquals(holes(v), holes(es.get(k)), k));
    }

    @Test
    void everyTextTheCodeAsksForExists() throws IOException {
        Set<String> keys = new Lang(null, "auto").all("en").keySet();
        for (String game : Games.ALL.keySet()) {
            assertTrue(keys.contains("game-" + game) && keys.contains("game-" + game + "-how"), game);
        }
        Board.COLORS.forEach(c -> assertTrue(keys.contains("color-" + c), c));
        for (Games.Simon.Order o : Games.Simon.Order.values()) {
            assertTrue(keys.contains("simon-" + o.name().toLowerCase(Locale.ROOT)), o.name());
        }
        Pattern used = Pattern.compile("(?:text\\(\\w+, |broadcast\\(|say\\(sender, |party\\.(?:out|done)\\(p, |out\\(p, |get\\([\\w.()]+, |item\\(p(?:layer)?, [\\w.]+, )\"([a-z-]+[a-z])\"");
        Set<String> found = new TreeSet<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            files.filter(f -> f.toString().endsWith(".java")).forEach(f -> {
                try {
                    used.matcher(Files.readString(f)).results().forEach(r -> found.add(r.group(1)));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
        assertTrue(found.size() > 40, found.toString());
        found.forEach(k -> assertTrue(keys.contains(k), "missing " + k));
    }

    @Test
    void anEditedTextWinsAndADeletedOneFallsBack(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("es.properties"), "gained=¡Olé! <points>\n");
        Lang lang = new Lang(folder, "es");
        assertEquals("¡Olé! <points>", lang.all("es").get("gained"));
        assertFalse(lang.all("es").get("total").isEmpty());
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        return y;
    }

    @Test
    void theBundledSettingsAreValidAndUseEveryGame() throws Exception {
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.read(yaml(Files.readString(Path.of("src/main/resources/config.yml"))), warnings);
        assertEquals(List.of(), warnings);
        assertEquals(List.copyOf(Games.ALL.keySet()), s.games());
        assertEquals(5, s.rounds());
        assertEquals(8, s.games().size());
    }

    @Test
    void wrongSettingsAreCorrectedAndReported() throws Exception {
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.read(yaml("{language: fr, min-players: 9, max-players: 4, rounds: 7, join-seconds: 0, games: [sumo, Bomb, chess], allowed-commands: [/MSG]}"), warnings);
        assertEquals("auto", s.language());
        assertEquals(4, s.minPlayers());
        assertEquals(List.of("sumo", "bomb"), s.games());
        assertEquals(2, s.rounds(), "no more rounds than games");
        assertEquals(5, s.joinSeconds());
        assertEquals(Set.of("msg"), s.allowedCommands());
        assertEquals(5, warnings.size(), warnings.toString());
        Settings empty = Settings.read(yaml("{games: []}"), new ArrayList<>());
        assertEquals(Games.ALL.size(), empty.games().size());
    }
}
