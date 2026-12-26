package fiestaparty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** All the games. */
final class Games {

    static final Map<String, Function<Party, Game>> ALL = all();
    private static final Sound TICK = Sound.sound(Key.key("block.note_block.hat"), Sound.Source.MASTER, 1f, 1.4f);

    private Games() {
    }

    private static Map<String, Function<Party, Game>> all() {
        Map<String, Function<Party, Game>> m = new LinkedHashMap<>();
        m.put("colors", Colors::new);
        m.put("bomb", Bomb::new);
        m.put("sumo", Sumo::new);
        m.put("anvils", Anvils::new);
        m.put("crumble", Crumble::new);
        m.put("hidden", Hidden::new);
        m.put("simon", Simon::new);
        m.put("spleef", Spleef::new);
        return Collections.unmodifiableMap(m);
    }

    /** Run to the right colour before everything else disappears. */
    static final class Colors extends Game {
        /** Ticks to get there each time. */
        static final int[] TIMES = {100, 80, 66, 54, 46, 40, 34, 30, 27};
        static final int GONE = 36;
        private String[][] board;
        private String color;
        private int turn = -1;
        private int left;
        private boolean gone;

        Colors(Party party) {
            super(party);
            board = Board.colors(party.random);
        }

        @Override
        String id() {
            return "colors";
        }

        @Override
        String[][] board() {
            return board;
        }

        @Override
        void start() {
            next();
        }

        private void next() {
            turn = Math.min(turn + 1, TIMES.length - 1);
            left = TIMES[turn];
            gone = false;
            color = Board.COLORS.get(party.random.nextInt(Board.COLORS.size()));
            for (Player p : party.playing()) {
                ItemStack item = party.item(p, Material.matchMaterial(color + "_concrete"), "color-" + color);
                for (int slot = 0; slot < 9; slot++) {
                    p.getInventory().setItem(slot, item);
                }
            }
            party.shout("color-" + color, null, left);
        }

        @Override
        void tick(int t) {
            left--;
            if (!gone && left % 10 == 0 && left <= 30) {
                party.playing().forEach(p -> p.playSound(TICK));
            }
            if (left > 0) {
                return;
            }
            if (gone) {
                board = Board.colors(party.random);
                party.paint(board);
                next();
                return;
            }
            gone = true;
            left = GONE;
            for (int x = 0; x < Board.SIZE; x++) {
                for (int z = 0; z < Board.SIZE; z++) {
                    if (!board[x][z].equals(color + "_concrete")) {
                        party.set(x, z, null);
                    }
                }
            }
        }
    }

    /** Tag with dynamite: whoever holds it when it blows up is out. */
    static final class Bomb extends Game {
        private static final int FUSE = 240;
        private static final int NO_TAG_BACK = 15;
        private final Set<UUID> holders = new HashSet<>();
        private final Map<UUID, Integer> immune = new HashMap<>();
        private int fuse;
        private int now;

        Bomb(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "bomb";
        }

        @Override
        String[][] board() {
            return Board.solid("light_gray_concrete");
        }

        @Override
        void start() {
            deal();
        }

        private void deal() {
            holders.forEach(this::clear);
            holders.clear();
            immune.clear();
            fuse = FUSE;
            List<Player> players = new ArrayList<>(party.playing());
            Collections.shuffle(players, party.random);
            players.subList(0, holders(players.size())).forEach(this::give);
            for (Player p : players) {
                if (!holders.contains(p.getUniqueId())) {
                    p.sendActionBar(party.text(p, "bomb-safe"));
                }
            }
        }

        /** One in four, and someone is always left without it. */
        static int holders(int players) {
            return players < 2 ? 0 : Math.max(1, players / 4);
        }

        private void give(Player player) {
            holders.add(player.getUniqueId());
            ItemStack tnt = party.item(player, Material.TNT, "item-bomb");
            player.getInventory().setHelmet(tnt);
            for (int slot = 0; slot < 9; slot++) {
                player.getInventory().setItem(slot, tnt);
            }
            player.setGlowing(true);
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            player.sendActionBar(party.text(player, "bomb-you"));
            player.playSound(Sound.sound(Key.key("entity.tnt.primed"), Sound.Source.MASTER, 1f, 1f));
        }

        private void clear(UUID id) {
            Player p = party.player(id);
            if (p != null) {
                p.getInventory().clear();
                p.setGlowing(false);
                p.removePotionEffect(PotionEffectType.SPEED);
            }
        }

        @Override
        boolean hit(Player attacker, Player victim) {
            if (holders.contains(attacker.getUniqueId()) && !holders.contains(victim.getUniqueId())
                    && immune.getOrDefault(victim.getUniqueId(), 0) <= now) {
                holders.remove(attacker.getUniqueId());
                clear(attacker.getUniqueId());
                immune.put(attacker.getUniqueId(), now + NO_TAG_BACK);
                give(victim);
            }
            return false;
        }

        @Override
        void tick(int t) {
            now = t;
            if (holders.removeIf(id -> party.playing().stream().noneMatch(p -> p.getUniqueId().equals(id))) && holders.isEmpty()) {
                deal();   // they fell or left with it
                return;
            }
            fuse--;
            if (fuse % 20 == 0) {
                for (Player p : party.playing()) {
                    p.sendActionBar(party.text(p, "bomb-fuse", "seconds", String.valueOf(fuse / 20)));
                    if (fuse <= 100) {
                        p.playSound(TICK);
                    }
                }
            }
            if (fuse > 0) {
                return;
            }
            for (UUID id : List.copyOf(holders)) {
                Player p = party.player(id);
                if (p != null) {
                    Location at = p.getLocation();
                    at.getWorld().spawnParticle(Particle.EXPLOSION, at.add(0, 1, 0), 3, 0.5, 0.5, 0.5);
                    at.getWorld().playSound(at, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
                    party.out(p, "out-bomb");
                }
            }
            holders.clear();
            deal();
        }

        @Override
        void stop() {
            holders.forEach(this::clear);
        }
    }

    /** Push the others off a circle that shrinks. */
    static final class Sumo extends Game {
        private static final int FIRST = 9;
        private static final int LAST = 3;
        private static final int EVERY = 120;
        private int radius = FIRST;

        Sumo(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "sumo";
        }

        @Override
        String[][] board() {
            return Board.disc("orange_terracotta", FIRST);
        }

        @Override
        int spawnRadius() {
            return FIRST - 3;
        }

        @Override
        void start() {
            for (Player p : party.playing()) {
                ItemStack stick = party.item(p, Material.STICK, "item-stick");
                stick.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
                p.getInventory().setItem(0, stick);
            }
        }

        @Override
        boolean hit(Player attacker, Player victim) {
            return true;
        }

        @Override
        void tick(int t) {
            if (radius > LAST && t % EVERY == EVERY - 30) {
                ring("red_terracotta");
            } else if (radius > LAST && t % EVERY == 0 && t > 0) {
                ring(null);
                radius--;
            }
        }

        /** The outermost ring. */
        private void ring(String type) {
            for (int x = 0; x < Board.SIZE; x++) {
                for (int z = 0; z < Board.SIZE; z++) {
                    if (Board.inside(x, z, radius) && !Board.inside(x, z, radius - 1)) {
                        party.set(x, z, type);
                    }
                }
            }
        }
    }

    /** It rains anvils: dodge them while the floor fills with holes. */
    static final class Anvils extends Game {
        private static final double HEIGHT = 16;
        private static final double REACH = 0.8;
        private final Set<FallingBlock> falling = new HashSet<>();

        Anvils(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "anvils";
        }

        @Override
        String[][] board() {
            return Board.solid("cyan_terracotta");
        }

        /** Anvils per second: from 5 to 20. */
        static int rate(int t) {
            return Math.min(20, 5 + t / 50);
        }

        @Override
        void tick(int t) {
            falling.removeIf(f -> !f.isValid());
            if (t % 5 != 0) {
                return;
            }
            List<Player> players = party.playing();
            int now = rate(t) / 4 + (party.random.nextInt(4) < rate(t) % 4 ? 1 : 0);
            for (int i = 0; i < now; i++) {
                int x = party.random.nextInt(Board.SIZE);
                int z = party.random.nextInt(Board.SIZE);
                if (!players.isEmpty() && party.random.nextInt(3) == 0) {   // one in three goes for somebody
                    int[] at = party.under(players.get(party.random.nextInt(players.size())));
                    if (at != null) {
                        x = at[0];
                        z = at[1];
                    }
                }
                drop(x, z);
            }
        }

        private void drop(int x, int z) {
            Location at = party.block(x, z).getLocation().add(0.5, HEIGHT, 0.5);
            falling.add(at.getWorld().spawn(at, FallingBlock.class, f -> {
                f.setBlockData(Material.ANVIL.createBlockData());
                f.setDropItem(false);
                f.setHurtEntities(false);
                f.setPersistent(false);
            }));
            at.getWorld().spawnParticle(Particle.CRIT, at.subtract(0, HEIGHT - 1.1, 0), 6, 0.3, 0.05, 0.3, 0);
        }

        @Override
        void landed(int x, int z) {
            Location at = party.block(x, z).getLocation().add(0.5, 1, 0.5);
            at.getWorld().playSound(at, org.bukkit.Sound.BLOCK_ANVIL_LAND, 0.3f, 1.2f);
            for (Player p : party.playing()) {
                Location l = p.getLocation();
                if (Math.abs(l.getX() - at.getX()) < REACH && Math.abs(l.getZ() - at.getZ()) < REACH && l.getY() < at.getY() + 2 && l.getY() > at.getY() - 1) {
                    party.out(p, "out-anvil");
                }
            }
            party.set(x, z, null);
        }

        @Override
        void stop() {
            falling.forEach(FallingBlock::remove);
        }
    }

    /** The floor falls behind you. */
    static final class Crumble extends Game {
        private static final int GRACE = 20;
        private static final int FALL = 9;
        private final Map<Integer, Integer> falls = new HashMap<>();

        Crumble(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "crumble";
        }

        @Override
        String[][] board() {
            return Board.solid("smooth_red_sandstone");
        }

        @Override
        void tick(int t) {
            if (t < GRACE) {
                return;
            }
            for (Player p : party.playing()) {
                int[] at = party.under(p);
                if (at == null) {
                    continue;
                }
                int cell = at[0] * Board.SIZE + at[1];
                if (falls.putIfAbsent(cell, t + FALL) == null) {
                    party.set(at[0], at[1], "red_concrete");
                }
            }
            falls.forEach((cell, when) -> {
                if (when == t) {
                    party.set(cell / Board.SIZE, cell % Board.SIZE, null);
                }
            });
        }
    }

    /** Find a block that does not fit and step on it before the others. */
    static final class Hidden extends Game {
        private final int spots;
        private int found;

        Hidden(Party party) {
            super(party);
            spots = spots(party.members().size());
        }

        /** Fewer cells than players, and no more than places with points. */
        static int spots(int players) {
            return Math.clamp(players - 1, 1, 3);
        }

        @Override
        String id() {
            return "hidden";
        }

        @Override
        String[][] board() {
            return Board.solid("gray_concrete");   // the real one is shown when it starts
        }

        @Override
        int seconds() {
            return 30;
        }

        @Override
        boolean goal() {
            return true;
        }

        @Override
        void start() {
            party.paint(Board.lookalike(party.random, spots, spawnRadius()));
        }

        @Override
        void tick(int t) {
            for (Player p : party.playing()) {
                int[] at = party.under(p);
                if (at != null && found < spots && Board.special(party.block(at[0], at[1]).getType().getKey().getKey())) {
                    party.set(at[0], at[1], "emerald_block");
                    found++;
                    party.done(p, "found");
                }
            }
            if (found >= spots) {
                party.closeRound();
            }
        }
    }

    /** Do what Simon says, and only if Simon says it. */
    static final class Simon extends Game {
        enum Order { SNEAK, JUMP, STILL, UP, DOWN }

        private static final int PAUSE = 24;
        /** Time to read it: moving before that does not count. */
        private static final int READ = 14;
        private Order order;
        private boolean said;
        private int turn;
        private int left;
        private boolean asking;
        private final Set<UUID> did = new HashSet<>();
        private final Map<UUID, Location> spot = new HashMap<>();

        Simon(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "simon";
        }

        @Override
        String[][] board() {
            return Board.solid("light_blue_terracotta");
        }

        /** Ticks to obey: from 3 s to 1.5 s. */
        static int window(int turn) {
            return Math.max(30, 60 - turn * 4);
        }

        @Override
        void start() {
            ask();
        }

        private void ask() {
            order = Order.values()[party.random.nextInt(Order.values().length)];
            // "Freeze" without Simon cannot be punished: moving is normal.
            said = order == Order.STILL || turn == 0 || party.random.nextInt(3) != 0;
            left = window(turn++);
            asking = true;
            did.clear();
            spot.clear();
            party.shout("simon-" + order.name().toLowerCase(Locale.ROOT), said ? "simon-said" : "simon-not", left);
            party.playing().forEach(p -> p.playSound(TICK));
        }

        @Override
        void jump(Player player) {
            if (asking && order == Order.JUMP) {
                did.add(player.getUniqueId());
            }
        }

        private boolean doing(Player p) {
            return switch (order) {
                case SNEAK -> p.isSneaking();
                case UP -> p.getPitch() < -50;
                case DOWN -> p.getPitch() > 50;
                case JUMP, STILL -> false;
            };
        }

        @Override
        void tick(int t) {
            left--;
            if (!asking) {
                if (left <= 0) {
                    ask();
                }
                return;
            }
            boolean reading = left > window(turn - 1) - READ;
            for (Player p : party.playing()) {
                UUID id = p.getUniqueId();
                if (order == Order.STILL) {
                    Location first = spot.get(id);
                    if (reading || first == null) {
                        spot.put(id, p.getLocation());
                    } else if (first.distanceSquared(p.getLocation()) > 0.05) {
                        did.add(id);
                    }
                } else if (doing(p) && (said || !reading)) {   // whoever was already looking there has time to correct
                    did.add(id);
                }
            }
            if (left > 0) {
                return;
            }
            asking = false;
            left = PAUSE;
            for (Player p : party.playing()) {
                boolean obeyed = did.contains(p.getUniqueId()) != (order == Order.STILL);
                if (obeyed != said) {
                    party.out(p, said ? "out-simon" : "out-simon-not");
                }
            }
        }
    }

    /** Dig the snow from under the others, or throw it. */
    static final class Spleef extends Game {
        private static final int MAX_BALLS = 16;

        Spleef(Party party) {
            super(party);
        }

        @Override
        String id() {
            return "spleef";
        }

        @Override
        String[][] board() {
            return Board.solid("snow_block");
        }

        @Override
        void start() {
            for (Player p : party.playing()) {
                ItemStack shovel = party.item(p, Material.DIAMOND_SHOVEL, "item-shovel");
                shovel.editMeta(meta -> meta.setUnbreakable(true));
                shovel.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);   // snow goes in one hit, also in mid-air
                p.getInventory().setItem(0, shovel);
            }
        }

        @Override
        boolean dig(Player player, int x, int z) {
            ItemStack ball = ItemStack.of(Material.SNOWBALL);
            if (!player.getInventory().containsAtLeast(ball, MAX_BALLS)) {
                player.getInventory().addItem(ball);
            }
            return true;
        }

        @Override
        void shot(int x, int z) {
            party.set(x, z, null);
        }
    }
}
