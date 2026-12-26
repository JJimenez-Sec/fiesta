package fiestaparty;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Texts (MiniMessage) in each language. Player names always go in as plain text. */
final class Lang {

    static final List<String> LANGUAGES = List.of("en", "es");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Map<String, Map<String, String>> texts = new HashMap<>();
    private final String fixed;

    /** {@code folder}: edited copies, which win over the bundled ones; {@code null} for none. {@code language}: {@code auto} or a fixed one. */
    Lang(Path folder, String language) throws IOException {
        fixed = LANGUAGES.contains(language) ? language : null;
        for (String l : LANGUAGES) {
            Map<String, String> map = new HashMap<>();
            try (InputStream in = Lang.class.getResourceAsStream("/lang/" + l + ".properties")) {
                read(new InputStreamReader(in, StandardCharsets.UTF_8), map);
            }
            Path edited = folder == null ? null : folder.resolve(l + ".properties");
            if (edited != null && Files.exists(edited)) {
                try (Reader in = Files.newBufferedReader(edited)) {
                    read(in, map);
                }
            }
            texts.put(l, map);
        }
    }

    private static void read(Reader in, Map<String, String> into) throws IOException {
        Properties p = new Properties();
        p.load(in);
        p.forEach((k, v) -> into.put((String) k, (String) v));
    }

    Map<String, String> all(String language) {
        return Map.copyOf(texts.get(language));
    }

    private Map<String, String> of(CommandSender to) {
        String l = fixed != null ? fixed : to instanceof Player p ? p.locale().getLanguage().toLowerCase(Locale.ROOT) : "en";
        return texts.getOrDefault(l, texts.get("en"));
    }

    /** Key plus name/value pairs: {@code get(player, "out-bomb", "player", name)}. */
    Component get(CommandSender to, String key, String... values) {
        TagResolver.Builder resolvers = TagResolver.builder();
        for (int i = 0; i + 1 < values.length; i += 2) {
            resolvers.resolver(Placeholder.unparsed(values[i], values[i + 1]));
        }
        return MM.deserialize(of(to).getOrDefault(key, key), resolvers.build());
    }

    /** Like {@link #get}, with other texts inside: {@code <name>} is replaced by the text of {@code key}. */
    Component nested(CommandSender to, String key, Map<String, String> keys, String... values) {
        TagResolver.Builder resolvers = TagResolver.builder();
        keys.forEach((name, inner) -> resolvers.resolver(Placeholder.component(name, get(to, inner))));
        for (int i = 0; i + 1 < values.length; i += 2) {
            resolvers.resolver(Placeholder.unparsed(values[i], values[i + 1]));
        }
        return MM.deserialize(of(to).getOrDefault(key, key), resolvers.build());
    }
}
