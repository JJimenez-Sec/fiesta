package fiestaparty;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** {@code /fiesta start|join|leave|begin|stop|reload} */
final class FiestaCommand implements TabExecutor {

    private final FiestaPlugin plugin;

    FiestaCommand(FiestaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String what = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        String permission = switch (what) {
            case "start", "begin" -> "fiesta.start";
            case "stop", "reload" -> "fiesta.admin";
            case "join" -> "fiesta.play";
            default -> null;
        };
        if (permission != null && !sender.hasPermission(permission)) {
            say(sender, "no-permission");
            return true;
        }
        Party party = plugin.party();
        switch (what) {
            case "start" -> {
                if (party != null) {
                    say(sender, "already-open");
                    return true;
                }
                party = plugin.open();
                party.invite(sender.getName());
                if (sender instanceof Player p && p.hasPermission("fiesta.play")) {
                    say(sender, party.join(p));
                } else {
                    say(sender, "opened");
                }
            }
            case "join" -> {
                if (!(sender instanceof Player p)) {
                    say(sender, "only-players");
                } else {
                    say(sender, party == null ? "none-open" : party.join(p));
                }
            }
            case "leave" -> {
                if (sender instanceof Player p && party != null && party.members().contains(p)) {
                    party.leave(p, false);
                    say(sender, "left-you");
                } else {
                    say(sender, "not-in");
                }
            }
            case "begin" -> {
                if (party == null) {
                    say(sender, "none-open");
                } else if (party.phase() != Party.Phase.JOINING) {
                    say(sender, "already-started");
                } else if (party.members().size() < plugin.settings().minPlayers()) {
                    say(sender, "not-enough", "min", String.valueOf(plugin.settings().minPlayers()));
                } else {
                    party.begin();
                }
            }
            case "stop" -> {
                if (party == null) {
                    say(sender, "none-open");
                } else {
                    party.broadcast("stopped");
                    party.close();
                    say(sender, "stopped");
                }
            }
            case "reload" -> {
                try {
                    plugin.load();
                    say(sender, "reloaded");
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Could not reload", e);
                    say(sender, "reload-failed");
                }
            }
            default -> {
                say(sender, "help");
                if (sender.hasPermission("fiesta.start")) {
                    say(sender, "help-start");
                }
                if (sender.hasPermission("fiesta.admin")) {
                    say(sender, "help-admin");
                }
            }
        }
        return true;
    }

    private void say(CommandSender to, String key, String... values) {
        to.sendMessage(plugin.lang().get(to, key, values));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        Stream<String> all = Stream.of("join", "leave");
        if (sender.hasPermission("fiesta.start")) {
            all = Stream.concat(all, Stream.of("start", "begin"));
        }
        if (sender.hasPermission("fiesta.admin")) {
            all = Stream.concat(all, Stream.of("stop", "reload"));
        }
        return all.filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).sorted().toList();
    }
}
