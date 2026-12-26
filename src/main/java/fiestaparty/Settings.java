package fiestaparty;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

/** config.yml, already checked: a wrong value is replaced by the closest valid one and reported. */
record Settings(String language, int minPlayers, int maxPlayers, int joinSeconds, int rounds, List<String> games, Set<String> allowedCommands) {

    static Settings read(ConfigurationSection c, List<String> warnings) {
        int max = clamp(c, "max-players", 12, 2, Board.MAX_PLAYERS, warnings);
        int min = clamp(c, "min-players", 2, 2, max, warnings);
        int join = clamp(c, "join-seconds", 30, 5, 600, warnings);
        Set<String> games = new LinkedHashSet<>();
        for (String raw : c.getStringList("games")) {
            String id = raw.toLowerCase(Locale.ROOT);
            if (Games.ALL.containsKey(id)) {
                games.add(id);
            } else {
                warnings.add("games: there is no '" + raw + "'. Available: " + String.join(", ", Games.ALL.keySet()));
            }
        }
        if (games.isEmpty()) {
            warnings.add("games: none is valid, so all of them are used");
            games.addAll(Games.ALL.keySet());
        }
        int rounds = clamp(c, "rounds", 5, 1, games.size(), warnings);
        Set<String> allowed = new LinkedHashSet<>();
        c.getStringList("allowed-commands").forEach(s -> allowed.add(s.toLowerCase(Locale.ROOT).replaceFirst("^/", "")));
        String language = c.getString("language", "auto").toLowerCase(Locale.ROOT);
        if (!language.equals("auto") && !Lang.LANGUAGES.contains(language)) {
            warnings.add("language: '" + language + "' is not available, so 'auto' is used");
            language = "auto";
        }
        return new Settings(language, min, max, join, rounds, List.copyOf(new ArrayList<>(games)), Set.copyOf(allowed));
    }

    private static int clamp(ConfigurationSection c, String key, int def, int min, int max, List<String> warnings) {
        int value = c.getInt(key, def);
        int ok = Math.clamp(value, min, max);
        if (ok != value) {
            warnings.add(key + ": " + value + " is out of range (" + min + "-" + max + "), so " + ok + " is used");
        }
        return ok;
    }
}
