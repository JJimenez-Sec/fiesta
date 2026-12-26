package fiestaparty;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Vector;

/**
 * A party, from the invitation until everybody is back: different games on the same board. Nobody is eliminated; whoever
 * falls watches until the next round. Everything runs on the main thread.
 */
final class Party {

    enum Phase { JOINING, INTRO, PLAY, RESULT, PODIUM, CLOSED }

    static final int INTRO_TICKS = 100;
    static final int RESULT_TICKS = 80;
    static final int PODIUM_TICKS = 160;
    private static final int FULL_SECONDS = 5;
    private static final double WATCH_RANGE = 40;
    private static final double[][] FEET = {{0, 0}, {0.3, 0.3}, {0.3, -0.3}, {-0.3, 0.3}, {-0.3, -0.3}};
    private static final Sound OUT = sound("entity.item.break", 1f, 0.8f);
    private static final Sound ROUND = sound("block.note_block.pling", 1f, 1.2f);
    private static final Sound POINTS = sound("entity.player.levelup", 0.7f, 1.4f);
    private static final Sound WIN = sound("ui.toast.challenge_complete", 1f, 1f);

    final Random random = new Random();
    private final FiestaPlugin plugin;
    private final Settings settings;
    private final World world;
    private final List<String> order;
    private final Score<UUID> score = new Score<>();
    /** Joined, and once it has begun, inside. */
    private final Set<UUID> members = new LinkedHashSet<>();
    private final Map<UUID, Sidebar> sidebars = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    /** Still in the round. */
    private final Set<UUID> in = new LinkedHashSet<>();
    /** Those who fell, first to last; those of the same tick, together. */
    private final List<Set<UUID>> outs = new ArrayList<>();
    /** Those who reached the goal, in order. */
    private final List<Set<UUID>> done = new ArrayList<>();
    /** Being moved by the party itself. */
    private final Set<UUID> moving = new HashSet<>();
    private int lastOut = -1;
    private boolean ending;
    private Phase phase = Phase.JOINING;
    private int ticks;
    private int round;
    private Game game;

    Party(FiestaPlugin plugin, Settings settings, World world) {
        this.plugin = plugin;
        this.settings = settings;
        this.world = world;
        List<String> all = new ArrayList<>(settings.games());
        Collections.shuffle(all, random);
        order = List.copyOf(all.subList(0, settings.rounds()));
    }

    private static Sound sound(String key, float volume, float pitch) {
        return Sound.sound(Key.key(key), Sound.Source.MASTER, volume, pitch);
    }

    // ------------------------------------------------------------------ joining

    /** Tells the whole server, with a text that can be clicked. */
    void invite(String host) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("fiesta.play")) {
                p.sendMessage(text(p, "invite", "player", host, "seconds", String.valueOf(Math.max(1, joinLeft())))
                        .clickEvent(ClickEvent.runCommand("/fiesta join")));
            }
        }
    }

    /** Returns the text to show them. */
    String join(Player player) {
        if (phase != Phase.JOINING) {
            return "already-started";
        }
        if (members.contains(player.getUniqueId())) {
            return "already-in";
        }
        if (members.size() >= settings.maxPlayers()) {
            return "full";
        }
        members.add(player.getUniqueId());
        broadcast("joined", "player", player.getName(), "count", String.valueOf(members.size()), "max", String.valueOf(settings.maxPlayers()));
        if (members.size() == settings.maxPlayers()) {
            ticks = Math.max(ticks, (settings.joinSeconds() - FULL_SECONDS) * 20);
        }
        return "joined-you";
    }

    /** Begins without waiting any longer. {@code false}: not enough players, or it had already begun. */
    boolean begin() {
        if (phase != Phase.JOINING || members.size() < settings.minPlayers()) {
            return false;
        }
        for (UUID id : List.copyOf(members)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !enter(p)) {
                members.remove(id);
            }
        }
        hideBars();
        if (members.size() < settings.minPlayers()) {
            broadcast("not-enough", "min", String.valueOf(settings.minPlayers()));
            close();
            return false;
        }
        nextRound();
        return true;
    }

    private boolean enter(Player p) {
        if (p.isDead() || p.isSleeping()) {
            p.sendMessage(text(p, "cannot-enter"));
            return false;
        }
        p.leaveVehicle();
        p.eject();
        p.closeInventory();   // whatever is on the cursor goes back to the inventory
        try {
            plugin.vault().save(p);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save what " + p.getName() + " has, so they do not enter", e);
            p.sendMessage(text(p, "cannot-enter"));
            return false;
        }
        reset(p, GameMode.SURVIVAL);
        if (!move(p, middle().add(0, 1, 0))) {
            plugin.vault().restore(p, false);
            p.sendMessage(text(p, "cannot-enter"));
            return false;
        }
        sidebars.put(p.getUniqueId(), new Sidebar(p, text(p, "title")));
        return true;
    }

    private int joinLeft() {
        return settings.joinSeconds() - ticks / 20;
    }

    private void tickJoining() {
        if (ticks % 20 != 0) {
            return;
        }
        members.removeIf(id -> Bukkit.getPlayer(id) == null);
        int left = joinLeft();
        for (UUID id : members) {
            Player p = Bukkit.getPlayer(id);
            BossBar bar = bars.computeIfAbsent(id, k -> {
                BossBar b = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS);
                p.showBossBar(b);
                return b;
            });
            bar.name(text(p, "bar", "seconds", String.valueOf(Math.max(0, left)), "count", String.valueOf(members.size())));
            bar.progress(Math.clamp((float) left / settings.joinSeconds(), 0f, 1f));
        }
        if (left <= 0) {
            if (members.size() < settings.minPlayers()) {
                broadcast("not-enough", "min", String.valueOf(settings.minPlayers()));
                close();
            } else {
                begin();
            }
        }
    }

    private void hideBars() {
        bars.forEach((id, bar) -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.hideBossBar(bar);
            }
        });
        bars.clear();
    }

    // ------------------------------------------------------------------ rounds

    private void nextRound() {
        game = Games.ALL.get(order.get(round++)).apply(this);
        phase = Phase.INTRO;
        ticks = 0;
        lastOut = -1;
        ending = false;
        in.clear();
        outs.clear();
        done.clear();
        paint(game.board());
        List<Player> players = members();
        List<Board.Spot> spawns = Board.spawns(Math.max(2, players.size()), game.spawnRadius());
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            reset(p, GameMode.SURVIVAL);
            move(p, at(spawns.get(i)));
            in.add(p.getUniqueId());
        }
        Title.Times times = Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(4200), Duration.ofMillis(300));
        for (Player p : players) {
            p.showTitle(Title.title(text(p, "game-" + game.id()), text(p, "game-" + game.id() + "-how"), times));
            p.playSound(ROUND);
            p.sendMessage(plugin.lang().nested(p, "round", Map.of("game", "game-" + game.id(), "how", "game-" + game.id() + "-how"),
                    "round", String.valueOf(round), "total", String.valueOf(order.size())));
        }
    }

    void tick() {
        if (phase == Phase.CLOSED) {
            return;
        }
        ticks++;
        if (phase == Phase.JOINING) {
            tickJoining();
            return;
        }
        for (Player p : members()) {
            keepClose(p);
        }
        if (phase != Phase.PODIUM && members().size() < 2) {
            podium();   // everybody else has left
            return;
        }
        switch (phase) {
            case INTRO -> {
                if (ticks >= INTRO_TICKS) {
                    phase = Phase.PLAY;
                    ticks = 0;
                    game.start();
                    playing().forEach(p -> p.playSound(ROUND));
                }
            }
            case PLAY -> {
                game.tick(ticks);
                boolean decided = ending || (game.goal() ? in.isEmpty() : in.size() <= 1);
                if (decided || ticks >= game.seconds() * 20) {
                    endRound();
                }
            }
            case RESULT -> {
                if (ticks >= RESULT_TICKS) {
                    if (round < order.size()) {
                        nextRound();
                    } else {
                        podium();
                    }
                }
            }
            case PODIUM -> {
                if (ticks >= PODIUM_TICKS) {
                    close();
                    return;
                }
            }
            default -> {
            }
        }
        if (ticks % 10 == 0) {
            members().forEach(p -> sidebars.get(p.getUniqueId()).lines(lines(p)));
        }
    }

    /** Falling is losing the round, or going back to the board if it is not being played. Whoever watches does not go far. */
    private void keepClose(Player p) {
        Location at = p.getLocation();
        if (p.getGameMode() == GameMode.SPECTATOR) {
            if (at.distanceSquared(middle()) > WATCH_RANGE * WATCH_RANGE) {
                move(p, above());
            }
        } else if (at.getY() < Board.VOID_Y) {
            if (phase == Phase.PLAY && isIn(p)) {
                out(p, "out-fell");
            } else if (phase == Phase.INTRO) {
                p.setFallDistance(0);
                move(p, at(Board.spawns(2, game.spawnRadius()).getFirst()));
            } else {
                watch(p);
            }
        }
    }

    /** The game says that the round is over. */
    void closeRound() {
        if (phase == Phase.PLAY) {
            ending = true;
        }
    }

    private void endRound() {
        game.stop();
        List<Set<UUID>> tiers = new ArrayList<>(done);
        List<Set<UUID>> rest = new ArrayList<>();
        rest.add(in);
        rest.addAll(outs.reversed());
        Set<UUID> failed = new HashSet<>();
        if (game.goal()) {
            rest.forEach(failed::addAll);
        } else {
            tiers.addAll(rest);
        }
        tiers.replaceAll(tier -> tier.stream().filter(members::contains).collect(java.util.stream.Collectors.toUnmodifiableSet()));
        tiers.removeIf(Set::isEmpty);
        failed.retainAll(members);
        Map<UUID, Integer> gained = score.round(tiers, failed);
        phase = Phase.RESULT;
        ticks = 0;
        if (tiers.isEmpty()) {
            broadcast("round-nobody");
        } else {
            broadcast("round-end", "players", String.join(", ", tiers.getFirst().stream().map(this::player).filter(Objects::nonNull).map(Player::getName).toList()));
        }
        for (Player p : members()) {
            int points = gained.getOrDefault(p.getUniqueId(), 0);
            p.getInventory().clear();
            p.showTitle(Title.title(text(p, points > 0 ? "gained" : "gained-none", "points", String.valueOf(points)),
                    text(p, "total", "points", String.valueOf(points(p)))));
            if (points > 0) {
                p.playSound(POINTS);
            }
        }
    }

    private void podium() {
        if (phase == Phase.PLAY) {
            game.stop();
        }
        phase = Phase.PODIUM;
        ticks = 0;
        paint(Board.disc("white_concrete", 6));
        List<Player> ranking = ranking();
        for (int i = 0; i < ranking.size(); i++) {
            Player p = ranking.get(i);
            if (i < 3) {
                broadcast("final", "pos", String.valueOf(i + 1), "player", p.getName(), "points", String.valueOf(points(p)));
            }
            reset(p, GameMode.SURVIVAL);
            if (i == 0) {
                move(p, middle().add(0, 1, 0));
            } else {
                move(p, at(Board.spawns(Math.max(2, ranking.size() - 1), 4).get(i - 1)));
            }
        }
        if (ranking.isEmpty()) {
            return;
        }
        String winner = ranking.getFirst().getName();
        for (Player p : ranking) {
            p.showTitle(Title.title(text(p, "winner", "player", winner), text(p, "winner-sub", "points", String.valueOf(points(ranking.getFirst())))));
            p.playSound(WIN);
        }
        world.spawn(middle().add(0, 3, 0), Firework.class, f -> {
            f.setPersistent(false);
            FireworkMeta meta = f.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.FUCHSIA, Color.YELLOW).build());
            f.setFireworkMeta(meta);
        });
    }

    /** Ends it, for whatever reason, and takes everybody back. */
    void close() {
        if (phase == Phase.CLOSED) {
            return;
        }
        boolean inside = phase != Phase.JOINING;
        if (phase == Phase.PLAY) {
            game.stop();
        }
        phase = Phase.CLOSED;
        hideBars();
        for (UUID id : List.copyOf(members)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && inside) {
                back(p, false);
            }
        }
        members.clear();
        world.getEntities().stream().filter(e -> !(e instanceof Player)).forEach(org.bukkit.entity.Entity::remove);
        plugin.closed(this);
    }

    /** One player goes, by choice or because they disconnect ({@code quitting}). */
    void leave(Player player, boolean quitting) {
        UUID id = player.getUniqueId();
        if (!members.contains(id)) {
            return;
        }
        if (phase == Phase.JOINING) {
            members.remove(id);
            BossBar bar = bars.remove(id);
            if (bar != null) {
                player.hideBossBar(bar);
            }
        } else {
            back(player, quitting);
            members.remove(id);
        }
        in.remove(id);
        broadcast("left", "player", player.getName());
    }

    private void back(Player p, boolean quitting) {
        Sidebar sidebar = sidebars.remove(p.getUniqueId());
        if (sidebar != null) {
            sidebar.close();
        }
        reset(p, GameMode.SURVIVAL);
        moving.add(p.getUniqueId());
        try {
            if (!plugin.vault().restore(p, quitting) && !quitting) {
                p.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());   // unreadable: at least, not left in the void
            }
        } finally {
            moving.remove(p.getUniqueId());
        }
    }

    // ------------------------------------------------------------------ players

    Phase phase() {
        return phase;
    }

    /** Inside: their things are put away. */
    boolean inside(Player player) {
        return phase != Phase.JOINING && phase != Phase.CLOSED && members.contains(player.getUniqueId());
    }

    boolean moving(Player player) {
        return moving.contains(player.getUniqueId());
    }

    List<Player> members() {
        return members.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    Player player(UUID id) {
        return members.contains(id) ? Bukkit.getPlayer(id) : null;
    }

    /** Still in the round. */
    List<Player> playing() {
        return in.stream().map(this::player).filter(Objects::nonNull).toList();
    }

    boolean isIn(Player player) {
        return phase == Phase.PLAY && in.contains(player.getUniqueId());
    }

    Game game() {
        return game;
    }

    /** Out of the round: they watch until the next one. */
    void out(Player player, String key) {
        if (phase != Phase.PLAY || !in.remove(player.getUniqueId())) {
            return;
        }
        if (lastOut != ticks) {
            outs.add(new LinkedHashSet<>());
            lastOut = ticks;
        }
        outs.getLast().add(player.getUniqueId());
        broadcast(key, "player", player.getName());
        watch(player);
        player.playSound(OUT);
    }

    /** Has reached the goal: watches until the round ends. */
    void done(Player player, String key) {
        if (phase == Phase.PLAY && in.remove(player.getUniqueId())) {
            done.add(Set.of(player.getUniqueId()));
            broadcast(key, "player", player.getName());
            player.playSound(POINTS);
            watch(player);
        }
    }

    private void watch(Player player) {
        reset(player, GameMode.SPECTATOR);
        move(player, above());
    }

    private static void reset(Player p, GameMode mode) {
        p.closeInventory();
        p.getInventory().clear();
        p.getInventory().setHeldItemSlot(0);
        p.clearActivePotionEffects();
        p.setGlowing(false);
        p.setGameMode(mode);
        if (mode == GameMode.SURVIVAL) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(20);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
    }

    private boolean move(Player p, Location to) {
        moving.add(p.getUniqueId());
        try {
            boolean moved = p.teleport(to);
            p.setVelocity(new Vector());
            return moved;
        } finally {
            moving.remove(p.getUniqueId());
        }
    }

    private List<Player> ranking() {
        return score.ranking(members().stream().map(Player::getUniqueId).toList()).stream().map(this::player).toList();
    }

    private int points(Player player) {
        return score.of(player.getUniqueId());
    }

    private List<Component> lines(Player player) {
        List<Component> lines = new ArrayList<>();
        lines.add(text(player, "sb-round", "round", String.valueOf(round), "total", String.valueOf(order.size())));
        if (phase == Phase.PLAY) {
            lines.add(text(player, "sb-left", "seconds", String.valueOf(Math.max(0, game.seconds() - ticks / 20))));
        }
        lines.add(Component.space());
        List<Player> ranking = ranking();
        for (int i = 0; i < ranking.size(); i++) {
            Player p = ranking.get(i);
            if (i < 3 || p == player) {
                lines.add(text(player, p == player ? "sb-top-you" : "sb-top", "pos", String.valueOf(i + 1), "player", p.getName(),
                        "points", String.valueOf(points(p))));
            }
        }
        return lines;
    }

    // ------------------------------------------------------------------ texts

    Component text(Player to, String key, String... values) {
        return plugin.lang().get(to, key, values);
    }

    void broadcast(String key, String... values) {
        for (Player p : members()) {
            p.sendMessage(text(p, key, values));
        }
    }

    /** A big, short text for those still in. {@code sub} may be null. */
    void shout(String key, String sub, int ticks) {
        Title.Times times = Title.Times.times(Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(100));
        playing().forEach(p -> p.showTitle(Title.title(text(p, key), sub == null ? Component.empty() : text(p, sub), times)));
    }

    ItemStack item(Player to, Material material, String key) {
        ItemStack item = ItemStack.of(material);
        item.editMeta(meta -> meta.displayName(text(to, key).decoration(TextDecoration.ITALIC, false)));
        return item;
    }

    // ------------------------------------------------------------------ board

    World world() {
        return world;
    }

    private Location middle() {
        return new Location(world, Board.CENTER + 0.5, Board.Y, Board.CENTER + 0.5);
    }

    private Location above() {
        return middle().add(0, 9, 0);
    }

    private Location at(Board.Spot s) {
        return new Location(world, s.x(), s.y(), s.z(), s.yaw(), 0f);
    }

    Block block(int x, int z) {
        return world.getBlockAt(Board.world(x), Board.Y, Board.world(z));
    }

    void paint(String[][] board) {
        for (int x = 0; x < Board.SIZE; x++) {
            for (int z = 0; z < Board.SIZE; z++) {
                set(x, z, board[x][z]);
            }
        }
    }

    /** {@code type} null: nothing. */
    void set(int x, int z, String type) {
        Material material = type == null ? Material.AIR : Material.matchMaterial(type);
        Block block = block(x, z);
        if (block.getType() != material) {
            block.setType(material, false);
        }
    }

    /** Cell {@code {x, z}} under their feet right now, or {@code null} if in the air or outside. */
    int[] under(Player player) {
        Location at = player.getLocation();
        double above = at.getY() - (Board.Y + 1);
        if (above < -0.001 || above > 0.1) {
            return null;
        }
        // At the edge of a hole another cell holds them: the first one with floor under their feet.
        for (double[] d : FEET) {
            int x = Board.cell((int) Math.floor(at.getX() + d[0]));
            int z = Board.cell((int) Math.floor(at.getZ() + d[1]));
            if (x >= 0 && z >= 0 && !block(x, z).isEmpty()) {
                return new int[] {x, z};
            }
        }
        return null;
    }
}
